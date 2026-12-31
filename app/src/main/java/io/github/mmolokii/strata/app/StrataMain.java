package io.github.mmolokii.strata.app;

import io.github.mmolokii.strata.client.StrataClient;
import io.github.mmolokii.strata.core.StrataVersion;
import java.io.PrintStream;

/** Launcher. For now it opens the client's window; the integrated server joins it in M2. */
public final class StrataMain {

    private static final String USAGE =
            """
            Usage: strata [--version | --smoke-test]
              (no option)    open the game window; Escape closes it
              --version      print the version and generator version
              --smoke-test   check that Vulkan works here: resize, minimise and close by itself\
            """;

    /** Opens the window and returns the exit status when it closes. */
    interface Client {
        int run(boolean smokeTest);
    }

    private StrataMain() {}

    public static void main(String[] args) {
        Client client = smokeTest -> StrataClient.run("Strata", smokeTest);
        System.exit(run(args, System.out, System.err, client));
    }

    static int run(String[] args, PrintStream out, PrintStream err, Client client) {
        if (args.length == 0) {
            return start(false, out, client);
        }
        if (args.length == 1 && args[0].equals("--smoke-test")) {
            return start(true, out, client);
        }
        if (args.length == 1 && args[0].equals("--version")) {
            out.println(StrataVersion.describe());
            return 0;
        }
        err.println(USAGE);
        return 2;
    }

    private static int start(boolean smokeTest, PrintStream out, Client client) {
        out.println(StrataVersion.describe());
        return client.run(smokeTest);
    }
}
