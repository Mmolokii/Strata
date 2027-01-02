package io.github.mmolokii.strata.world.gen;

/**
 * What a player can choose about a new world, besides its seed.
 *
 * @param relief the most a hill can rise above sea level, or the seabed drop below it, in blocks;
 *     most of the land is much closer
 */
public record WorldParameters(int relief) {

    /** Highest relief allowed. */
    public static final int MAX_RELIEF = 1024;

    public static final WorldParameters DEFAULT = new WorldParameters(96);

    /**
     * @throws IllegalArgumentException if {@code relief} isn't 0 to {@link #MAX_RELIEF}
     */
    public WorldParameters {
        if (relief < 0 || relief > MAX_RELIEF) {
            throw new IllegalArgumentException(
                    "Relief must be 0 to " + MAX_RELIEF + " blocks: " + relief);
        }
    }
}
