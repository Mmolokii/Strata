package io.github.mmolokii.strata.app;

import io.github.mmolokii.strata.core.StrataVersion;
import java.io.PrintStream;

/**
 * Launcher. For now it only reports the version: the Vulkan window arrives in #14, and the
 * integrated server and client in M2.
 */
public final class StrataMain {

    private StrataMain() {}

    public static void main(String[] args) {
        System.exit(run(args, System.out));
    }

    static int run(String[] args, PrintStream out) {
        out.println(StrataVersion.describe());
        if (args.length == 1 && args[0].equals("--version")) {
            return 0;
        }
        out.println("Nothing to show yet: the Vulkan window lands in M0 (#14).");
        return 0;
    }
}
