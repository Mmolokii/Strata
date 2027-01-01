package io.github.mmolokii.strata.core.noise;

/**
 * Noise read at a shifted position, where other noise sets the shift. It bends straight or round
 * shapes into folded, flowing ones. Also called domain warping.
 *
 * @param base the noise to bend
 * @param shiftX moves positions along x
 * @param shiftY moves positions along y, in 3D only
 * @param shiftZ moves positions along z
 * @param distance the furthest a position can move along each axis, in blocks
 */
public record WarpedNoise(Noise base, Noise shiftX, Noise shiftY, Noise shiftZ, double distance)
        implements Noise {

    @Override
    public double at(double x, double z) {
        return base.at(x + distance * shiftX.at(x, z), z + distance * shiftZ.at(x, z));
    }

    @Override
    public double at(double x, double y, double z) {
        return base.at(
                x + distance * shiftX.at(x, y, z),
                y + distance * shiftY.at(x, y, z),
                z + distance * shiftZ.at(x, y, z));
    }
}
