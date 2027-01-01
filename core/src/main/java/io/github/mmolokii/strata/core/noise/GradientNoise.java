package io.github.mmolokii.strata.core.noise;

import io.github.mmolokii.strata.core.random.Rng;

/**
 * Gradient noise with bumps about one unit across (ADR 0016).
 *
 * <p>Points of a regular lattice each get a random direction. Near a lattice point the value slopes
 * along its direction, and its influence fades smoothly to nothing at a distance of √½. In 2D the
 * lattice is made of equal triangles; in 3D it's two cubic grids, one in the middle of the other.
 * Both hide the grid better than squares and cubes do.
 *
 * <p>Changing anything here changes every world, so it needs a new {@code generatorVersion}.
 */
public final class GradientNoise implements Noise {

    /** Squared distance at which a lattice point's influence ends. */
    private static final double REACH = 0.5;

    /** One over the largest sum possible, rounded down, so results stay from -1 to 1. */
    private static final double SCALE_2D = 99.204;

    private static final double SCALE_3D = 76.88;

    /** These turn a grid of squares into one of equal triangles, and back. */
    private static final double SKEW = (StrictMath.sqrt(3) - 1) / 2;

    private static final double UNSKEW = (3 - StrictMath.sqrt(3)) / 6;

    private static final double THIRD_ROOT = StrictMath.sqrt(1.0 / 3);

    private static final int DIRECTIONS_2D = 24;

    private static final int DIRECTIONS_3D = 12;

    private static final double[] DIRECTION_X = new double[DIRECTIONS_2D];
    private static final double[] DIRECTION_Z = new double[DIRECTIONS_2D];

    static {
        for (int i = 0; i < DIRECTIONS_2D; i++) {
            // Half a step round, so that no direction lines up with the lattice.
            double angle = (i + 0.5) * 2 * StrictMath.PI / DIRECTIONS_2D;
            DIRECTION_X[i] = StrictMath.cos(angle);
            DIRECTION_Z[i] = StrictMath.sin(angle);
        }
    }

    private final long salt;

    /**
     * Moves the lattice, which is always 0 at its own points, so layers don't share those points.
     */
    private final double offsetX;

    private final double offsetY;
    private final double offsetZ;

    /**
     * The noise for a key.
     *
     * @param seed the world seed
     * @param stage what the noise is for, as in {@link Rng#of}
     * @param coordinates which one of them
     */
    public GradientNoise(long seed, String stage, long... coordinates) {
        Rng rng = Rng.of(seed, stage, coordinates);
        salt = rng.nextLong();
        offsetX = rng.nextDouble();
        offsetY = rng.nextDouble();
        offsetZ = rng.nextDouble();
    }

    @Override
    public double at(double x, double z) {
        double px = x + offsetX;
        double pz = z + offsetZ;
        // The cell of the triangle grid, as a square in skewed space.
        double skew = (px + pz) * SKEW;
        long i = floor(px + skew);
        long j = floor(pz + skew);
        double unskew = (i + j) * UNSKEW;
        double dx = px - (i - unskew);
        double dz = pz - (j - unskew);

        double sum = corner(i, j, dx, dz);
        // The square is two triangles: this is the corner only one of them has.
        if (dx > dz) {
            sum += corner(i + 1, j, dx - 1 + UNSKEW, dz + UNSKEW);
        } else {
            sum += corner(i, j + 1, dx + UNSKEW, dz - 1 + UNSKEW);
        }
        sum += corner(i + 1, j + 1, dx - 1 + 2 * UNSKEW, dz - 1 + 2 * UNSKEW);
        return sum * SCALE_2D;
    }

    @Override
    public double at(double x, double y, double z) {
        double px = x + offsetX;
        double py = y + offsetY;
        double pz = z + offsetZ;
        // Turn the lattice so that level slices, which players see most, don't line up with it.
        double level = (px + pz) * -UNSKEW;
        double up = py * THIRD_ROOT;
        double rx = px + level + up;
        double ry = py * THIRD_ROOT - (px + pz) * THIRD_ROOT;
        double rz = pz + level + up;
        return (grid(rx, ry, rz, 0) + grid(rx - 0.5, ry - 0.5, rz - 0.5, 1)) * SCALE_3D;
    }

    /** One of the two cubic grids. Only its nearest two points can be within reach. */
    private double grid(double x, double y, double z, int which) {
        long i = floor(x + 0.5);
        long j = floor(y + 0.5);
        long k = floor(z + 0.5);
        double dx = x - i;
        double dy = y - j;
        double dz = z - k;
        double sum = corner(i, j, k, which, dx, dy, dz);

        double ax = Math.abs(dx);
        double ay = Math.abs(dy);
        double az = Math.abs(dz);
        if (ax >= ay && ax >= az) {
            int step = dx < 0 ? -1 : 1;
            return sum + corner(i + step, j, k, which, dx - step, dy, dz);
        }
        if (ay >= az) {
            int step = dy < 0 ? -1 : 1;
            return sum + corner(i, j + step, k, which, dx, dy - step, dz);
        }
        int step = dz < 0 ? -1 : 1;
        return sum + corner(i, j, k + step, which, dx, dy, dz - step);
    }

    private double corner(long i, long j, double dx, double dz) {
        double fade = REACH - dx * dx - dz * dz;
        if (fade <= 0) {
            return 0;
        }
        int direction = pick(salt, i, j, 0, DIRECTIONS_2D);
        fade *= fade;
        return fade * fade * (DIRECTION_X[direction] * dx + DIRECTION_Z[direction] * dz);
    }

    private double corner(long i, long j, long k, int which, double dx, double dy, double dz) {
        double fade = REACH - dx * dx - dy * dy - dz * dz;
        if (fade <= 0) {
            return 0;
        }
        // Twelve directions, to the middle of each edge of a cube: two axes, each with a sign.
        int direction = pick(salt + which, i, j, k, DIRECTIONS_3D);
        double first = direction < 8 ? dx : dy;
        double second = direction < 4 ? dy : dz;
        double slope =
                ((direction & 1) == 0 ? first : -first) + ((direction & 2) == 0 ? second : -second);
        fade *= fade;
        return fade * fade * slope;
    }

    /** A random whole number below {@code bound} for a lattice point. */
    static int pick(long salt, long i, long j, long k, int bound) {
        long hash =
                salt + i * 0x9E3779B97F4A7C15L + j * 0xC2B2AE3D27D4EB4FL + k * 0x165667B19E3779F9L;
        hash = (hash ^ hash >>> 32) * 0xD6E8FEB86659FD93L;
        hash = (hash ^ hash >>> 32) * 0xD6E8FEB86659FD93L;
        return (int) (((hash >>> 32) * bound) >>> 32);
    }

    private static long floor(double value) {
        long truncated = (long) value;
        return value < truncated ? truncated - 1 : truncated;
    }
}
