package io.github.mmolokii.strata.core.material;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

class MaterialTest {

    @Test
    void acceptsTheLimitsOfEveryRange() {
        assertDoesNotThrow(() -> material(0, "strata:x", 0, 1, 0, 0));
        assertDoesNotThrow(() -> material(9, "strata:a_b", 10, 9999, 99, 0xFFFFFF));
    }

    @ParameterizedTest
    @CsvSource({
        "-1, 5, 2000, 10, 0, id",
        "0, -0.5, 2000, 10, 0, hardness",
        "0, 10.5, 2000, 10, 0, hardness",
        "0, NaN, 2000, 10, 0, hardness",
        "0, 5, 0, 10, 0, density",
        "0, 5, 2000, -1, 0, porosity",
        "0, 5, 2000, 100, 0, porosity",
        "0, 5, 2000, 10, -1, color",
        "0, 5, 2000, 10, 16777216, color"
    })
    void refusesImpossibleValuesAndNamesThem(
            int id, double hardness, int density, int porosity, int color, String property) {
        IllegalArgumentException e =
                assertThrows(
                        IllegalArgumentException.class,
                        () -> material(id, "strata:x", hardness, density, porosity, color));
        assertTrue(String.valueOf(e.getMessage()).contains("invalid " + property), e::toString);
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "sandstone", "strata:", "strata:Sand", "strata:a__b", "strata:a_"})
    void refusesMalformedKeys(String key) {
        assertThrows(IllegalArgumentException.class, () -> material(0, key, 5, 2000, 10, 0));
    }

    private static Material material(
            int id, String key, double hardness, int density, int porosity, int color) {
        return new Material(
                id, key, MaterialCategory.SEDIMENTARY, hardness, density, porosity, color);
    }
}
