package io.github.mmolokii.strata.core.material;

import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Looks up materials by id or key. Immutable. */
public final class MaterialRegistry {

    private final List<Material> byId;
    private final Map<String, Material> byKey;

    /**
     * Registers {@code materials}, which must be in id order: 0, 1, 2 and so on.
     *
     * @throws IllegalArgumentException if an id is out of order or repeated, or a key is repeated
     */
    public MaterialRegistry(Collection<Material> materials) {
        byId = List.copyOf(materials);
        byKey = HashMap.newHashMap(byId.size());
        for (int i = 0; i < byId.size(); i++) {
            Material material = byId.get(i);
            if (material.id() != i) {
                throw new IllegalArgumentException(
                        material.key() + " has id " + material.id() + ", but the next id is " + i);
            }
            if (byKey.put(material.key(), material) != null) {
                throw new IllegalArgumentException(material.key() + " is registered twice");
            }
        }
    }

    /**
     * The material with this id.
     *
     * @throws IllegalArgumentException if there is none
     */
    public Material byId(int id) {
        if (id < 0 || id >= byId.size()) {
            throw new IllegalArgumentException("No material has id " + id);
        }
        return byId.get(id);
    }

    /**
     * The material with this key, such as {@code strata:sandstone}.
     *
     * @throws IllegalArgumentException if there is none
     */
    public Material byKey(String key) {
        Material material = byKey.get(key);
        if (material == null) {
            throw new IllegalArgumentException("No material has key " + key);
        }
        return material;
    }

    /** Every material, in id order. */
    public List<Material> all() {
        return byId;
    }
}
