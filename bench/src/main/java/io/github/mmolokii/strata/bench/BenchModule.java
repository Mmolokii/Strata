package io.github.mmolokii.strata.bench;

import java.util.List;

import io.github.mmolokii.strata.core.CoreModule;
import io.github.mmolokii.strata.geology.GeologyModule;
import io.github.mmolokii.strata.world.WorldModule;
import io.github.mmolokii.strata.server.ServerModule;
import io.github.mmolokii.strata.protocol.ProtocolModule;

/**
 * Placeholder from the module restructure (#3): names this module and the modules it builds on.
 * Delete it once the module has real code.
 */
public final class BenchModule {

    /** The Gradle project name of this module. */
    public static final String NAME = "bench";

    private BenchModule() {}

    /** The Strata modules this one depends on directly. */
    public static List<String> upstream() {
        return List.of(CoreModule.NAME, GeologyModule.NAME, WorldModule.NAME, ServerModule.NAME, ProtocolModule.NAME);
    }
}
