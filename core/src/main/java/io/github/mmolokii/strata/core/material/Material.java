package io.github.mmolokii.strata.core.material;

import java.util.regex.Pattern;

/**
 * One thing a block can be made of. {@code docs/materials.md} explains the numbers.
 *
 * @param id permanent number, saved in worlds
 * @param key permanent name, such as {@code strata:sandstone}
 * @param hardness approximate Mohs hardness, 0 for fluids and loose materials
 * @param density kg/m³, with any pores full of water
 * @param porosity pore space, in percent of the volume
 * @param color display colour, {@code 0xRRGGBB}
 */
public record Material(
        int id,
        String key,
        MaterialCategory category,
        double hardness,
        int density,
        int porosity,
        int color) {

    private static final Pattern KEY = Pattern.compile("[a-z]+:[a-z]+(_[a-z]+)*");

    /**
     * Checks every value.
     *
     * @throws IllegalArgumentException if a value can't be right
     */
    public Material {
        require(id >= 0, key, "id", id);
        require(KEY.matcher(key).matches(), key, "key", key);
        require(hardness >= 0 && hardness <= 10, key, "hardness", hardness);
        require(density > 0, key, "density", density);
        require(porosity >= 0 && porosity < 100, key, "porosity", porosity);
        require(color >= 0 && color <= 0xFFFFFF, key, "color", color);
    }

    private static void require(boolean valid, String key, String property, Object value) {
        if (!valid) {
            throw new IllegalArgumentException(
                    "Material " + key + " has an invalid " + property + ": " + value);
        }
    }
}
