package io.github.mmolokii.strata.core.material;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;

class MaterialsTest {

    /** Worlds store these ids. Add new lines at the end; never change one that's here. */
    private static final String PERMANENT_IDS =
            """
            0 strata:air
            1 strata:water
            2 strata:lava
            3 strata:gravel
            4 strata:sand
            5 strata:silt
            6 strata:clay
            7 strata:loam
            8 strata:peat
            9 strata:conglomerate
            10 strata:sandstone
            11 strata:siltstone
            12 strata:shale
            13 strata:limestone
            14 strata:dolostone
            15 strata:chalk
            16 strata:chert
            17 strata:rock_salt
            18 strata:gypsum
            19 strata:coal
            20 strata:granite
            21 strata:diorite
            22 strata:gabbro
            23 strata:peridotite
            24 strata:basalt
            25 strata:andesite
            26 strata:rhyolite
            27 strata:obsidian
            28 strata:tuff
            29 strata:slate
            30 strata:schist
            31 strata:gneiss
            32 strata:marble
            33 strata:quartzite
            34 strata:serpentinite
            35 strata:vein_quartz
            36 strata:banded_iron
            37 strata:magnetite_ore
            38 strata:chalcopyrite_ore
            39 strata:galena_ore
            40 strata:sphalerite_ore
            41 strata:cassiterite_ore
            42 strata:native_copper_ore
            43 strata:gold_quartz
            44 strata:placer_gold
            """;

    private static final List<Material> ALL = Materials.REGISTRY.all();

    @Test
    void idsAndKeysNeverChange() {
        String actual =
                ALL.stream().map(m -> m.id() + " " + m.key() + "\n").collect(Collectors.joining());
        assertEquals(PERMANENT_IDS, actual);
    }

    /** Fresh chunks are zero-filled arrays, so zero must mean empty. */
    @Test
    void airIsZero() {
        assertEquals(0, Materials.AIR.id());
    }

    @Test
    void everyColourIsDifferent() {
        assertEquals(ALL.size(), ALL.stream().map(Material::color).distinct().count());
    }

    @Test
    void onlyFluidsAndLooseMaterialsHaveNoHardness() {
        for (Material m : ALL) {
            boolean soft =
                    m.category() == MaterialCategory.FLUID
                            || m.category() == MaterialCategory.LOOSE
                            || m.equals(Materials.PLACER_GOLD);
            assertEquals(soft, m.hardness() == 0, m.key());
        }
    }

    /** Catches a density and a porosity that can't both be right. */
    @Test
    void solidPartOfEveryMaterialHasAPlausibleDensity() {
        for (Material m : ALL) {
            if (m.category() == MaterialCategory.FLUID) {
                continue;
            }
            double pores = m.porosity() / 100.0;
            double solid = (m.density() - pores * Materials.WATER.density()) / (1 - pores);
            // From plant matter and coal to the richest metal ore here.
            assertTrue(solid > 1300 && solid < 4700, m.key() + " solid density " + solid);
        }
    }

    @Test
    void documentationListsTheSameMaterials() throws IOException {
        Path page = Path.of(System.getProperty("strata.materials.page", ""));
        List<String> documented =
                Files.readAllLines(page).stream()
                        .filter(line -> line.matches("\\| \\d+ \\|.*"))
                        .toList();
        assertEquals(ALL.size(), documented.size());
        for (Material m : ALL) {
            String expected =
                    String.format(
                            Locale.ROOT,
                            "| %d | `%s` | %s | %.1f | %d | %d | `#%06X` |",
                            m.id(),
                            m.key(),
                            m.category().name().toLowerCase(Locale.ROOT),
                            m.hardness(),
                            m.density(),
                            m.porosity(),
                            m.color());
            String line = documented.get(m.id());
            assertTrue(line.startsWith(expected), () -> "docs/materials.md: " + line);
        }
    }
}
