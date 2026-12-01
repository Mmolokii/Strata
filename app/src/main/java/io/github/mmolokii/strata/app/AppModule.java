package io.github.mmolokii.strata.app;

import java.util.List;

import io.github.mmolokii.strata.core.CoreModule;
import io.github.mmolokii.strata.client.ClientModule;
import io.github.mmolokii.strata.server.ServerModule;
import io.github.mmolokii.strata.protocol.ProtocolModule;

/**
 * Placeholder from the module restructure (#3): names this module and the modules it builds on.
 * Delete it once the module has real code.
 */
public final class AppModule {

    /** The Gradle project name of this module. */
    public static final String NAME = "app";

    private AppModule() {}

    /** The Strata modules this one depends on directly. */
    public static List<String> upstream() {
        return List.of(CoreModule.NAME, ClientModule.NAME, ServerModule.NAME, ProtocolModule.NAME);
    }
}
