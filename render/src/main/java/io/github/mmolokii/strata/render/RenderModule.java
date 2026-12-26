package io.github.mmolokii.strata.render;

import io.github.mmolokii.strata.core.CoreModule;
import java.util.List;

/**
 * Placeholder from the module restructure (#3): names this module and the modules it builds on.
 * Delete it once the module has real code.
 */
public final class RenderModule {

    /** The Gradle project name of this module. */
    public static final String NAME = "render";

    private RenderModule() {}

    /** The Strata modules this one depends on directly. */
    public static List<String> upstream() {
        return List.of(CoreModule.NAME);
    }
}
