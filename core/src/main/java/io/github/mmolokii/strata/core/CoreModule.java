package io.github.mmolokii.strata.core;

import java.util.List;

/**
 * Placeholder from the module restructure (#3): names this module and the modules it builds on.
 * Delete it once the module has real code.
 */
public final class CoreModule {

    /** The Gradle project name of this module. */
    public static final String NAME = "core";

    private CoreModule() {}

    /** The Strata modules this one depends on directly. */
    public static List<String> upstream() {
        return List.of();
    }
}
