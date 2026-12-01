package io.github.mmolokii.strata.client;

import java.util.List;

import io.github.mmolokii.strata.core.CoreModule;
import io.github.mmolokii.strata.protocol.ProtocolModule;
import io.github.mmolokii.strata.render.RenderModule;

/**
 * Placeholder from the module restructure (#3): names this module and the modules it builds on.
 * Delete it once the module has real code.
 */
public final class ClientModule {

    /** The Gradle project name of this module. */
    public static final String NAME = "client";

    private ClientModule() {}

    /** The Strata modules this one depends on directly. */
    public static List<String> upstream() {
        return List.of(CoreModule.NAME, ProtocolModule.NAME, RenderModule.NAME);
    }
}
