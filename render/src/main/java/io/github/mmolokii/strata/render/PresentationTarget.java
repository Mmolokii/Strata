package io.github.mmolokii.strata.render;

import org.lwjgl.PointerBuffer;
import org.lwjgl.vulkan.VkInstance;

/** What the renderer draws into: a window, seen only through what Vulkan needs from it. */
public interface PresentationTarget {

    /** Names of the instance extensions {@link #createSurface} needs. */
    PointerBuffer requiredInstanceExtensions();

    /** Creates a {@code VkSurfaceKHR}. The renderer owns and destroys it. */
    long createSurface(VkInstance instance);

    /** Current width in pixels, 0 when there is nothing to draw into. */
    int framebufferWidth();

    /** Current height in pixels, 0 when there is nothing to draw into. */
    int framebufferHeight();
}
