package io.github.mmolokii.strata.client;

import static org.lwjgl.glfw.GLFW.*;
import static org.lwjgl.glfw.GLFWVulkan.glfwCreateWindowSurface;
import static org.lwjgl.glfw.GLFWVulkan.glfwGetRequiredInstanceExtensions;
import static org.lwjgl.glfw.GLFWVulkan.glfwInitVulkanLoader;
import static org.lwjgl.system.MemoryStack.stackPush;
import static org.lwjgl.system.MemoryUtil.NULL;

import io.github.mmolokii.strata.render.PresentationTarget;
import java.nio.IntBuffer;
import java.nio.LongBuffer;
import org.lwjgl.PointerBuffer;
import org.lwjgl.glfw.Callbacks;
import org.lwjgl.glfw.GLFWErrorCallback;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.vulkan.VK;
import org.lwjgl.vulkan.VkInstance;

/**
 * The game's GLFW window. Escape or the close button asks it to close.
 *
 * <p>There can be one at a time, and every call must come from the process's main thread (on macOS,
 * {@code -XstartOnFirstThread}).
 */
final class GameWindow implements PresentationTarget, AutoCloseable {

    private long handle = NULL;
    private int framebufferWidth;
    private int framebufferHeight;

    GameWindow(int width, int height, String title) {
        GLFWErrorCallback.createPrint(System.err).set();
        boolean started = false;
        try {
            useLwjglVulkanLoader();
            if (!glfwInit()) {
                throw new IllegalStateException("GLFW couldn't start");
            }
            glfwWindowHint(GLFW_CLIENT_API, GLFW_NO_API);
            handle = glfwCreateWindow(width, height, title, NULL, NULL);
            if (handle == NULL) {
                throw new IllegalStateException("GLFW couldn't open a window");
            }
            readFramebufferSize();
            glfwSetFramebufferSizeCallback(
                    handle,
                    (window, w, h) -> {
                        framebufferWidth = w;
                        framebufferHeight = h;
                    });
            glfwSetKeyCallback(handle, (window, key, scancode, action, mods) -> onKey(key, action));
            started = true;
        } finally {
            if (!started) {
                close();
            }
        }
    }

    /** Handles pending input and window events. */
    void pollEvents() {
        glfwPollEvents();
    }

    /** Handles events, sleeping until one arrives or {@code seconds} pass. */
    void waitEvents(double seconds) {
        glfwWaitEventsTimeout(seconds);
    }

    boolean closeRequested() {
        return glfwWindowShouldClose(handle);
    }

    /** Responds to a GLFW key event. */
    void onKey(int key, int action) {
        if (key == GLFW_KEY_ESCAPE && action == GLFW_PRESS) {
            glfwSetWindowShouldClose(handle, true);
        }
    }

    /** macOS keeps the framebuffer size while minimised, so size alone doesn't tell (ADR 0007). */
    boolean minimised() {
        return glfwGetWindowAttrib(handle, GLFW_ICONIFIED) == GLFW_TRUE;
    }

    void minimise() {
        glfwIconifyWindow(handle);
    }

    void restore() {
        glfwRestoreWindow(handle);
    }

    void resize(int width, int height) {
        glfwSetWindowSize(handle, width, height);
    }

    @Override
    public PointerBuffer requiredInstanceExtensions() {
        PointerBuffer extensions = glfwGetRequiredInstanceExtensions();
        if (extensions == null) {
            throw new IllegalStateException("Vulkan can't draw to a window on this machine");
        }
        return extensions;
    }

    @Override
    public long createSurface(VkInstance instance) {
        try (MemoryStack stack = stackPush()) {
            LongBuffer surface = stack.mallocLong(1);
            int result = glfwCreateWindowSurface(instance, handle, null, surface);
            if (result != 0) {
                throw new IllegalStateException(
                        "glfwCreateWindowSurface failed: VkResult " + result);
            }
            return surface.get(0);
        }
    }

    @Override
    public int framebufferWidth() {
        return framebufferWidth;
    }

    @Override
    public int framebufferHeight() {
        return framebufferHeight;
    }

    @Override
    public void close() {
        if (handle != NULL) {
            Callbacks.glfwFreeCallbacks(handle);
            glfwDestroyWindow(handle);
            handle = NULL;
        }
        glfwTerminate();
        GLFWErrorCallback errors = glfwSetErrorCallback(null);
        if (errors != null) {
            errors.free();
        }
    }

    /**
     * GLFW must use the loader LWJGL found, or its surfaces won't match the instance (ADR 0007).
     */
    private static void useLwjglVulkanLoader() {
        try {
            glfwInitVulkanLoader(
                    VK.getFunctionProvider().getFunctionAddress("vkGetInstanceProcAddr"));
        } catch (UnsatisfiedLinkError e) {
            throw new IllegalStateException(
                    "No Vulkan loader found. AGENTS.md lists what to install.", e);
        }
    }

    private void readFramebufferSize() {
        try (MemoryStack stack = stackPush()) {
            IntBuffer width = stack.mallocInt(1);
            IntBuffer height = stack.mallocInt(1);
            glfwGetFramebufferSize(handle, width, height);
            framebufferWidth = width.get(0);
            framebufferHeight = height.get(0);
        }
    }
}
