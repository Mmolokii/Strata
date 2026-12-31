package io.github.mmolokii.strata.core.material;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.List;
import org.junit.jupiter.api.Test;

class MaterialRegistryTest {

    private static final Material A = material(0, "strata:a");
    private static final Material B = material(1, "strata:b");

    @Test
    void findsMaterialsByIdAndKey() {
        MaterialRegistry registry = new MaterialRegistry(List.of(A, B));
        assertSame(A, registry.byId(0));
        assertSame(B, registry.byId(1));
        assertSame(B, registry.byKey("strata:b"));
        assertEquals(List.of(A, B), registry.all());
    }

    @Test
    void refusesUnknownIdsAndKeys() {
        MaterialRegistry registry = new MaterialRegistry(List.of(A, B));
        assertThrows(IllegalArgumentException.class, () -> registry.byId(-1));
        assertThrows(IllegalArgumentException.class, () -> registry.byId(2));
        assertThrows(IllegalArgumentException.class, () -> registry.byKey("strata:c"));
    }

    @Test
    void refusesRepeatedSkippedOrReorderedIds() {
        refuses(A, material(0, "strata:b"));
        refuses(A, material(2, "strata:b"));
        refuses(B, A);
    }

    @Test
    void refusesRepeatedKeys() {
        refuses(A, material(1, "strata:a"));
    }

    private static void refuses(Material... materials) {
        List<Material> list = List.of(materials);
        assertThrows(IllegalArgumentException.class, () -> new MaterialRegistry(list));
    }

    private static Material material(int id, String key) {
        return new Material(id, key, MaterialCategory.IGNEOUS, 6, 2700, 1, id);
    }
}
