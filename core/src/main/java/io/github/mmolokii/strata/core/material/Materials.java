package io.github.mmolokii.strata.core.material;

import static io.github.mmolokii.strata.core.material.MaterialCategory.*;

import java.util.ArrayList;
import java.util.List;

/**
 * Everything the world is made of. Sources for the numbers are in {@code docs/materials.md}, and a
 * test keeps that page and this class the same.
 *
 * <p>Ids are saved in worlds, so they are permanent: add new materials at the end, and never reuse,
 * reorder or remove one.
 */
public final class Materials {

    /** Filled by the constants below, so it must stay above them. */
    private static final List<Material> ALL = new ArrayList<>();

    // Fluids
    public static final Material AIR = add(0, "air", FLUID, 0.0, 1, 0, 0xBFD9EA);
    public static final Material WATER = add(1, "water", FLUID, 0.0, 1000, 0, 0x2F6690);
    public static final Material LAVA = add(2, "lava", FLUID, 0.0, 2700, 0, 0xE4572E);
    // Loose sediment and soil
    public static final Material GRAVEL = add(3, "gravel", LOOSE, 0.0, 2000, 30, 0x8C8579);
    public static final Material SAND = add(4, "sand", LOOSE, 0.0, 1905, 38, 0xDCC48E);
    public static final Material SILT = add(5, "silt", LOOSE, 0.0, 1960, 42, 0xB39B78);
    public static final Material CLAY = add(6, "clay", LOOSE, 0.0, 1760, 50, 0xA9705A);
    public static final Material LOAM = add(7, "loam", LOOSE, 0.0, 1810, 51, 0x5B4330);
    public static final Material PEAT = add(8, "peat", LOOSE, 0.0, 1080, 80, 0x33271F);
    // Sedimentary rock
    public static final Material CONGLOMERATE =
            add(9, "conglomerate", SEDIMENTARY, 6.0, 2400, 15, 0x9C7B62);
    public static final Material SANDSTONE =
            add(10, "sandstone", SEDIMENTARY, 6.0, 2350, 18, 0xC98F55);
    public static final Material SILTSTONE =
            add(11, "siltstone", SEDIMENTARY, 5.0, 2240, 25, 0x96806A);
    public static final Material SHALE = add(12, "shale", SEDIMENTARY, 3.0, 2400, 8, 0x565B63);
    public static final Material LIMESTONE =
            add(13, "limestone", SEDIMENTARY, 3.0, 2600, 6, 0xCFC7AE);
    public static final Material DOLOSTONE =
            add(14, "dolostone", SEDIMENTARY, 3.5, 2750, 5, 0xBFA98F);
    public static final Material CHALK = add(15, "chalk", SEDIMENTARY, 2.0, 2030, 40, 0xF0EEE2);
    public static final Material CHERT = add(16, "chert", SEDIMENTARY, 7.0, 2620, 2, 0x7A4B3A);
    public static final Material ROCK_SALT =
            add(17, "rock_salt", SEDIMENTARY, 2.5, 2200, 1, 0xE8CFC9);
    public static final Material GYPSUM = add(18, "gypsum", SEDIMENTARY, 2.0, 2300, 1, 0xE2DDD0);
    public static final Material COAL = add(19, "coal", SEDIMENTARY, 2.5, 1350, 5, 0x1E1E22);
    // Igneous rock
    public static final Material GRANITE = add(20, "granite", IGNEOUS, 6.5, 2670, 1, 0xC79A8B);
    public static final Material DIORITE = add(21, "diorite", IGNEOUS, 6.0, 2810, 1, 0x8F9394);
    public static final Material GABBRO = add(22, "gabbro", IGNEOUS, 6.0, 2980, 1, 0x4A5150);
    public static final Material PERIDOTITE =
            add(23, "peridotite", IGNEOUS, 6.5, 3230, 1, 0x6B7A45);
    public static final Material BASALT = add(24, "basalt", IGNEOUS, 6.0, 2900, 5, 0x35383D);
    public static final Material ANDESITE = add(25, "andesite", IGNEOUS, 6.0, 2700, 5, 0x77706F);
    public static final Material RHYOLITE = add(26, "rhyolite", IGNEOUS, 6.5, 2520, 5, 0xD3A59A);
    public static final Material OBSIDIAN = add(27, "obsidian", IGNEOUS, 5.5, 2400, 0, 0x14101A);
    public static final Material TUFF = add(28, "tuff", IGNEOUS, 3.0, 1980, 30, 0xB8AD94);
    // Metamorphic rock
    public static final Material SLATE = add(29, "slate", METAMORPHIC, 3.0, 2750, 1, 0x46546B);
    public static final Material SCHIST = add(30, "schist", METAMORPHIC, 4.0, 2720, 2, 0x7D8573);
    public static final Material GNEISS = add(31, "gneiss", METAMORPHIC, 6.5, 2700, 1, 0xA79C96);
    public static final Material MARBLE = add(32, "marble", METAMORPHIC, 3.0, 2690, 1, 0xEDE6E3);
    public static final Material QUARTZITE =
            add(33, "quartzite", METAMORPHIC, 7.0, 2650, 1, 0xD9B8A6);
    public static final Material SERPENTINITE =
            add(34, "serpentinite", METAMORPHIC, 3.5, 2600, 2, 0x4F7355);
    // Ores and vein minerals
    public static final Material VEIN_QUARTZ = add(35, "vein_quartz", ORE, 7.0, 2630, 1, 0xF4F1EC);
    public static final Material BANDED_IRON = add(36, "banded_iron", ORE, 6.5, 3420, 1, 0x7E2F27);
    public static final Material MAGNETITE_ORE =
            add(37, "magnetite_ore", ORE, 6.0, 3380, 1, 0x2B2B33);
    public static final Material CHALCOPYRITE_ORE =
            add(38, "chalcopyrite_ore", ORE, 3.5, 3090, 1, 0xB8963E);
    public static final Material GALENA_ORE = add(39, "galena_ore", ORE, 2.5, 4040, 1, 0x6E7787);
    public static final Material SPHALERITE_ORE =
            add(40, "sphalerite_ore", ORE, 4.0, 3050, 1, 0x8A5A2B);
    public static final Material CASSITERITE_ORE =
            add(41, "cassiterite_ore", ORE, 6.5, 3900, 1, 0x4B3621);
    public static final Material NATIVE_COPPER_ORE =
            add(42, "native_copper_ore", ORE, 3.0, 4500, 1, 0xB8602F);
    public static final Material GOLD_QUARTZ = add(43, "gold_quartz", ORE, 3.0, 2630, 1, 0xE6CF7A);
    public static final Material PLACER_GOLD = add(44, "placer_gold", ORE, 0.0, 2000, 30, 0xA8935A);

    public static final MaterialRegistry REGISTRY = new MaterialRegistry(ALL);

    private Materials() {}

    private static Material add(
            int id,
            String name,
            MaterialCategory category,
            double hardness,
            int density,
            int porosity,
            int color) {
        Material material =
                new Material(id, "strata:" + name, category, hardness, density, porosity, color);
        ALL.add(material);
        return material;
    }
}
