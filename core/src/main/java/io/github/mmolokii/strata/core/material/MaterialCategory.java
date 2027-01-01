package io.github.mmolokii.strata.core.material;

/** How a material forms or behaves, in the broadest terms. */
public enum MaterialCategory {
    /** Flows and fills space: air, water and lava. */
    FLUID,
    /** Sediment and soil that hasn't turned to rock. */
    LOOSE,
    /** Rock made from sediment, remains of living things, or evaporated water. */
    SEDIMENTARY,
    /** Rock that cooled from magma, or settled as volcanic ash. */
    IGNEOUS,
    /** Rock changed by heat and pressure without melting. */
    METAMORPHIC,
    /** Rock or sediment rich in a useful mineral. */
    ORE
}
