package io.github.mmolokii.strata.atlas;

import io.github.mmolokii.strata.core.StrataVersion;

/** Atlas command-line entry point. Maps arrive in M2 (#25). */
public final class AtlasMain {

    private AtlasMain() {}

    public static void main(String[] args) {
        System.out.println("Strata Atlas, " + StrataVersion.describe());
        System.out.println("No maps yet: the first one lands in M2 (#25).");
    }
}
