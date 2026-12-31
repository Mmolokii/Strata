package io.github.mmolokii.strata.client;

import io.github.mmolokii.strata.render.WindowRenderer;
import org.jspecify.annotations.Nullable;

/** The game client: opens the window and draws until it's closed. */
public final class StrataClient {

    /** System property that turns on Vulkan validation; {@code ./gradlew :app:run} sets it. */
    public static final String VALIDATION_PROPERTY = "strata.vulkan.validation";

    private static final double MINIMISED_POLL_SECONDS = 0.05;

    private StrataClient() {}

    /**
     * Runs until the window closes. Call it from the process's main thread.
     *
     * @param smokeTest let {@link SmokeTest} drive the window instead of a person
     * @return the process exit status: 1 if Vulkan validation reported anything, or the smoke test
     *     failed
     */
    public static int run(String title, boolean smokeTest) {
        try (GameWindow window = new GameWindow(1280, 720, title)) {
            WindowRenderer renderer =
                    new WindowRenderer(window, Boolean.getBoolean(VALIDATION_PROPERTY));
            SmokeTest script = smokeTest ? new SmokeTest(window) : null;
            // Closed before the summary, because destroying the device is when leaks are reported.
            try (renderer) {
                System.out.println("Drawing on " + renderer.deviceDescription());
                loop(window, renderer, script);
            }
            return report(renderer, script);
        }
    }

    private static void loop(
            GameWindow window, WindowRenderer renderer, @Nullable SmokeTest script) {
        long start = System.nanoTime();
        while (!window.closeRequested()) {
            if (window.minimised()) {
                window.waitEvents(MINIMISED_POLL_SECONDS);
            } else {
                window.pollEvents();
            }
            double seconds = (System.nanoTime() - start) / 1e9;
            if (script != null) {
                script.update(seconds);
            }
            if (!window.minimised() && !window.closeRequested()) {
                // A slowly shifting slate, so a frozen window is easy to tell from a live one.
                renderer.drawFrame(
                        wave(0.05, seconds), wave(0.07, seconds + 2), wave(0.11, seconds + 4));
            }
        }
    }

    private static float wave(double middle, double seconds) {
        return (float) (middle + 0.03 * Math.sin(seconds));
    }

    private static int report(WindowRenderer renderer, @Nullable SmokeTest script) {
        System.out.printf(
                "Closed after %d frames and %d swapchains. Vulkan validation: %s%n",
                renderer.framesDrawn(),
                renderer.swapchainsCreated(),
                renderer.validating()
                        ? renderer.validationProblems() + " errors or warnings"
                        : "off");
        boolean clean = renderer.validationProblems() == 0;
        if (script == null) {
            return clean ? 0 : 1;
        }
        boolean passed = clean && script.passed(renderer.swapchainsCreated());
        System.out.println("Smoke test " + (passed ? "passed" : "FAILED"));
        return passed ? 0 : 1;
    }
}
