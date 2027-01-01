package io.github.mmolokii.strata.core.noise;

/** A smooth random value, from -1 to 1, at every point. Immutable, so threads can share it. */
public interface Noise {

    /** The value at a point on the map. */
    double at(double x, double z);

    /**
     * The value at a point in space, with y up. Not a continuation of {@link #at(double, double)}.
     */
    double at(double x, double y, double z);
}
