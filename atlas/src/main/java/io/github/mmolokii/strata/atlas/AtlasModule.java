package io.github.mmolokii.strata.atlas;

import java.util.List;

import io.github.mmolokii.strata.core.CoreModule;
import io.github.mmolokii.strata.geology.GeologyModule;
import io.github.mmolokii.strata.world.WorldModule;

/**
 * Placeholder from the module restructure (#3): names this module and the modules it builds on.
 * Delete it once the module has real code.
 */
public final class AtlasModule {

    /** The Gradle project name of this module. */
    public static final String NAME = "atlas";

    private AtlasModule() {}

    /** The Strata modules this one depends on directly. */
    public static List<String> upstream() {
        return List.of(CoreModule.NAME, GeologyModule.NAME, WorldModule.NAME);
    }
}
