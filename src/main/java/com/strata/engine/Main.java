package com.strata.engine;

import org.lwjgl.Version;
import org.lwjgl.glfw.GLFWErrorCallback;
import org.lwjgl.opengl.GL;

import static org.lwjgl.glfw.Callbacks.glfwFreeCallbacks;
import static org.lwjgl.glfw.GLFW.*;
import static org.lwjgl.opengl.GL11.*;
import static org.lwjgl.system.MemoryUtil.NULL;

/**
 * Engine entry point. For now this just proves the LWJGL/GLFW/OpenGL pipeline
 * works end to end: open a window, get a GL context, clear the screen every
 * frame, and shut down without leaking native resources.
 */
public final class Main {

    // Starting window size. Not fixed forever - just a sane default for dev.
    private static final int WINDOW_WIDTH = 800;
    private static final int WINDOW_HEIGHT = 600;
    private static final String WINDOW_TITLE = "Strata";

    // The GLFW window is a native (C-side) handle, not a Java object.
    // LWJGL represents it as a raw "long" memory address. NULL means "no window".
    private long window = NULL;

    public static void main(String[] args) {
        System.out.println("Booting Strata engine — LWJGL " + Version.getVersion());
        new Main().run();
    }

    private void run() {
        init();
        loop();

        // Free the window and its callbacks now that we're done with them.
        // GLFW is a native library — Java's garbage collector doesn't know
        // about the memory/handles it owns, so we must free them ourselves.
        glfwFreeCallbacks(window);
        glfwDestroyWindow(window);

        // Terminate GLFW itself and release the error callback we set below.
        glfwTerminate();
        var callback = glfwSetErrorCallback(null);
        if (callback != null) {
            callback.free();
        }
    }

    private void init() {
        // GLFW reports errors via a callback rather than exceptions/return codes.
        // Printing them to stderr means native-side failures (e.g. a bad window
        // hint) are visible instead of silently failing.
        GLFWErrorCallback.createPrint(System.err).set();

        // Every other GLFW call requires the library to be initialized first.
        if (!glfwInit()) {
            throw new IllegalStateException("Unable to initialize GLFW");
        }

        // Window "hints" configure the window/context GLFW is about to create.
        // They must be set before glfwCreateWindow() — GLFW has no "resize
        // after creation" API for most of these.
        glfwDefaultWindowHints();
        glfwWindowHint(GLFW_VISIBLE, GLFW_FALSE);   // stay hidden until we're centered/ready
        glfwWindowHint(GLFW_RESIZABLE, GLFW_TRUE);

        // macOS only ships modern OpenGL through "Core Profile" forward-compatible
        // contexts. Without these three hints, macOS silently hands back a legacy
        // OpenGL 2.1 context instead of failing loudly, which is worse.
        glfwWindowHint(GLFW_CONTEXT_VERSION_MAJOR, 3);
        glfwWindowHint(GLFW_CONTEXT_VERSION_MINOR, 3);
        glfwWindowHint(GLFW_OPENGL_PROFILE, GLFW_OPENGL_CORE_PROFILE);
        glfwWindowHint(GLFW_OPENGL_FORWARD_COMPAT, GLFW_TRUE);

        window = glfwCreateWindow(WINDOW_WIDTH, WINDOW_HEIGHT, WINDOW_TITLE, NULL, NULL);
        if (window == NULL) {
            throw new RuntimeException("Failed to create the GLFW window");
        }

        // Close the window when the user presses Escape, as a quick dev-time exit.
        // This just sets a flag GLFW checks internally (glfwWindowShouldClose) —
        // it doesn't close anything immediately.
        glfwSetKeyCallback(window, (win, key, scancode, action, mods) -> {
            if (key == GLFW_KEY_ESCAPE && action == GLFW_RELEASE) {
                glfwSetWindowShouldClose(win, true);
            }
        });

        // Center the window on the primary monitor before showing it, so it
        // doesn't spawn in a corner.
        var vidmode = glfwGetVideoMode(glfwGetPrimaryMonitor());
        if (vidmode != null) {
            glfwSetWindowPos(
                    window,
                    (vidmode.width() - WINDOW_WIDTH) / 2,
                    (vidmode.height() - WINDOW_HEIGHT) / 2
            );
        }

        // Make this window's OpenGL context "current" on this thread. All
        // subsequent GL calls apply to this context until another is made
        // current. A thread can only have one current context at a time.
        glfwMakeContextCurrent(window);

        // Enable vsync (1 = sync to monitor refresh) so we're not burning
        // CPU/GPU rendering thousands of frames per second doing nothing.
        glfwSwapInterval(1);

        glfwShowWindow(window);

        // LWJGL needs this to bind OpenGL functions to the context that is
        // current on this thread. Without it, every GL11.* call below would
        // fail — there'd be no function pointers to call.
        GL.createCapabilities();

        // The color the screen clears to every frame, in normalized RGBA
        // (0.0-1.0 per channel). A dark slate blue — just enough to prove
        // rendering is happening, distinct from a crashed black window.
        glClearColor(0.1f, 0.12f, 0.18f, 1.0f);
    }

    private void loop() {
        // The render loop: keep drawing frames until the OS or the user
        // (via our Escape-key callback above) asks the window to close.
        while (!glfwWindowShouldClose(window)) {
            // Clear the color buffer to the color set in init(). Without this,
            // each frame would draw on top of the previous one's leftover pixels.
            glClear(GL_COLOR_BUFFER_BIT);

            // We render to a back buffer that isn't shown yet; swapping
            // buffers presents it on screen. This avoids flickering that
            // would happen if we drew directly to the visible framebuffer.
            glfwSwapBuffers(window);

            // Process pending window events (input, resize, close button).
            // Without this, the window would appear frozen/unresponsive.
            glfwPollEvents();
        }
    }
}
