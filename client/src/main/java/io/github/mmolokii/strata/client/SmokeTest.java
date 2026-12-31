package io.github.mmolokii.strata.client;

import static org.lwjgl.glfw.GLFW.GLFW_KEY_ESCAPE;
import static org.lwjgl.glfw.GLFW.GLFW_PRESS;

/**
 * Drives the window by itself: resizes it, minimises and restores it, resizes it again and presses
 * Escape. Answers "does Vulkan work on this machine?" the same way every time.
 */
final class SmokeTest {

    /** When each step runs, in seconds. The gaps leave time for the system's animations. */
    private static final double[] STEP_TIMES = {1.0, 2.0, 3.0, 4.0, 5.0, 6.5};

    private final GameWindow window;
    private int step;
    private boolean sawMinimised;

    SmokeTest(GameWindow window) {
        this.window = window;
    }

    /** Runs the next step if its time has come. */
    void update(double seconds) {
        sawMinimised |= window.minimised();
        if (step == STEP_TIMES.length || seconds < STEP_TIMES[step]) {
            return;
        }
        switch (step) {
            case 0 -> window.resize(1024, 768);
            case 1 -> window.resize(640, 360);
            case 2 -> window.minimise();
            case 3 -> window.restore();
            case 4 -> window.resize(800, 600);
            default -> window.onKey(GLFW_KEY_ESCAPE, GLFW_PRESS);
        }
        step++;
    }

    /** Whether every step ran and had its effect: 3 resizes make at least 4 swapchains. */
    boolean passed(int swapchainsCreated) {
        return step == STEP_TIMES.length && sawMinimised && swapchainsCreated >= 4;
    }
}
