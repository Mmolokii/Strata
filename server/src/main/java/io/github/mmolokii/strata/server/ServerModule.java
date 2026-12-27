package io.github.mmolokii.strata.server;

import io.github.mmolokii.strata.core.CoreModule;
import io.github.mmolokii.strata.protocol.ProtocolModule;
import io.github.mmolokii.strata.world.WorldModule;
import java.util.List;

/**
 * Placeholder from the module restructure (#3): names this module and the modules it builds on.
 * Delete it once the module has real code.
 */
public final class ServerModule {

    /** The Gradle project name of this module. */
    public static final String NAME = "server";

    private ServerModule() {}

    /** The Strata modules this one depends on directly. */
    public static List<String> upstream() {
        return List.of(CoreModule.NAME, WorldModule.NAME, ProtocolModule.NAME);
    }
}
