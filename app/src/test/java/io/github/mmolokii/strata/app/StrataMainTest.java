package io.github.mmolokii.strata.app;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.mmolokii.strata.core.StrataVersion;
import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

class StrataMainTest {

    private static final String VERSION_LINE = StrataVersion.describe() + System.lineSeparator();

    private final ByteArrayOutputStream out = new ByteArrayOutputStream();
    private final ByteArrayOutputStream err = new ByteArrayOutputStream();

    /** The {@code smokeTest} argument of each time the client was started. */
    private final List<Boolean> starts = new ArrayList<>();

    @Test
    void versionFlagPrintsOnlyTheVersionAndOpensNoWindow() {
        assertEquals(0, run("--version"));
        assertEquals(VERSION_LINE, out.toString(StandardCharsets.UTF_8));
        assertEquals(List.of(), starts);
    }

    @Test
    void versionNamesTheBuildAndTheGenerator() {
        assertTrue(
                StrataVersion.describe()
                        .matches(
                                "Strata \\S+ \\(generator "
                                        + StrataVersion.GENERATOR_VERSION
                                        + "\\)"),
                StrataVersion.describe());
    }

    @Test
    void noArgumentsOpenTheWindowAndPassOnItsStatus() {
        assertEquals(7, run());
        assertEquals(List.of(false), starts);
        assertEquals(VERSION_LINE, out.toString(StandardCharsets.UTF_8));
    }

    @Test
    void smokeTestFlagStartsTheSmokeTest() {
        assertEquals(7, run("--smoke-test"));
        assertEquals(List.of(true), starts);
    }

    @Test
    void anythingElsePrintsUsageAndOpensNoWindow() {
        assertEquals(2, run("--nope"));
        assertEquals(2, run("--version", "--smoke-test"));
        assertEquals(2, run(""));
        assertEquals(List.of(), starts);
        assertTrue(err.toString(StandardCharsets.UTF_8).startsWith("Usage: strata"));
    }

    private int run(String... args) {
        return StrataMain.run(
                args,
                new PrintStream(out, true, StandardCharsets.UTF_8),
                new PrintStream(err, true, StandardCharsets.UTF_8),
                smokeTest -> {
                    starts.add(smokeTest);
                    return 7;
                });
    }
}
