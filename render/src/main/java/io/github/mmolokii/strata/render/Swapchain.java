package io.github.mmolokii.strata.render;

import static io.github.mmolokii.strata.render.VulkanSupport.check;
import static io.github.mmolokii.strata.render.VulkanSupport.createSemaphore;
import static io.github.mmolokii.strata.render.VulkanSupport.runAll;
import static org.lwjgl.system.MemoryStack.stackPush;
import static org.lwjgl.vulkan.KHRSurface.*;
import static org.lwjgl.vulkan.KHRSwapchain.*;
import static org.lwjgl.vulkan.VK10.*;

import java.nio.IntBuffer;
import java.nio.LongBuffer;
import java.util.ArrayDeque;
import java.util.Deque;
import org.jspecify.annotations.Nullable;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.vulkan.*;

/** The images a window shows, at one size. A resize needs a new one. */
final class Swapchain implements AutoCloseable {

    /** Surface extent meaning "the swapchain decides", compared as an unsigned 32-bit value. */
    static final int ANY_EXTENT = 0xFFFFFFFF;

    private final Deque<Runnable> cleanup = new ArrayDeque<>();
    private final VkDevice device;
    private final int width;
    private final int height;
    private final long handle;
    private final long[] images;
    private final long[] views;
    private final long[] renderFinished;

    /** A swapchain for the surface's current size, or null while it has no area to draw into. */
    static @Nullable Swapchain create(VulkanDevice device, long surface, int width, int height) {
        try (MemoryStack stack = stackPush()) {
            VkSurfaceCapabilitiesKHR capabilities = VkSurfaceCapabilitiesKHR.malloc(stack);
            check(
                    vkGetPhysicalDeviceSurfaceCapabilitiesKHR(
                            device.physical(), surface, capabilities),
                    "vkGetPhysicalDeviceSurfaceCapabilitiesKHR");
            int w =
                    extent(
                            capabilities.currentExtent().width(),
                            width,
                            capabilities.minImageExtent().width(),
                            capabilities.maxImageExtent().width());
            int h =
                    extent(
                            capabilities.currentExtent().height(),
                            height,
                            capabilities.minImageExtent().height(),
                            capabilities.maxImageExtent().height());
            return w == 0 || h == 0 ? null : new Swapchain(device, surface, capabilities, w, h);
        }
    }

    private Swapchain(
            VulkanDevice vulkan,
            long surface,
            VkSurfaceCapabilitiesKHR capabilities,
            int width,
            int height) {
        device = vulkan.handle();
        this.width = width;
        this.height = height;
        boolean started = false;
        try (MemoryStack stack = stackPush()) {
            VkSurfaceFormatKHR format = chooseFormat(stack, vulkan.physical(), surface);
            handle = createHandle(stack, surface, capabilities, format);
            IntBuffer count = stack.mallocInt(1);
            check(vkGetSwapchainImagesKHR(device, handle, count, null), "vkGetSwapchainImagesKHR");
            images = new long[count.get(0)];
            views = new long[images.length];
            renderFinished = new long[images.length];
            LongBuffer handles = stack.mallocLong(images.length);
            check(
                    vkGetSwapchainImagesKHR(device, handle, count, handles),
                    "vkGetSwapchainImagesKHR");
            handles.get(images);
            for (int i = 0; i < images.length; i++) {
                views[i] = createView(stack, images[i], format.format());
                long semaphore = createSemaphore(stack, device);
                cleanup.push(() -> vkDestroySemaphore(device, semaphore, null));
                renderFinished[i] = semaphore;
            }
            started = true;
        } finally {
            if (!started) {
                runAll(cleanup);
            }
        }
    }

    long handle() {
        return handle;
    }

    int width() {
        return width;
    }

    int height() {
        return height;
    }

    long image(int index) {
        return images[index];
    }

    long view(int index) {
        return views[index];
    }

    /**
     * Signalled when drawing to an image is done. There is one per image, not per frame, because a
     * present may still be waiting on it (VUID-vkQueueSubmit-pSignalSemaphores).
     */
    long renderFinished(int index) {
        return renderFinished[index];
    }

    /** The device must be idle. */
    @Override
    public void close() {
        runAll(cleanup);
    }

    /** The size to use: the surface's own, or the window's when the surface leaves it open. */
    static int extent(int current, int wanted, int min, int max) {
        return current != ANY_EXTENT ? current : Math.max(min, Math.min(max, wanted));
    }

    /** One more than the minimum, so drawing rarely waits; {@code max} 0 means no limit. */
    static int imageCount(int min, int max) {
        return max == 0 ? min + 1 : Math.min(min + 1, max);
    }

    private static VkSurfaceFormatKHR chooseFormat(
            MemoryStack stack, VkPhysicalDevice physical, long surface) {
        IntBuffer count = stack.mallocInt(1);
        check(
                vkGetPhysicalDeviceSurfaceFormatsKHR(physical, surface, count, null),
                "vkGetPhysicalDeviceSurfaceFormatsKHR");
        VkSurfaceFormatKHR.Buffer formats = VkSurfaceFormatKHR.malloc(count.get(0), stack);
        check(
                vkGetPhysicalDeviceSurfaceFormatsKHR(physical, surface, count, formats),
                "vkGetPhysicalDeviceSurfaceFormatsKHR");
        for (int i = 0; i < formats.capacity(); i++) {
            VkSurfaceFormatKHR format = formats.get(i);
            if (format.format() == VK_FORMAT_B8G8R8A8_SRGB
                    && format.colorSpace() == VK_COLOR_SPACE_SRGB_NONLINEAR_KHR) {
                return format;
            }
        }
        return formats.get(0);
    }

    private long createHandle(
            MemoryStack stack,
            long surface,
            VkSurfaceCapabilitiesKHR capabilities,
            VkSurfaceFormatKHR format) {
        VkSwapchainCreateInfoKHR info =
                VkSwapchainCreateInfoKHR.calloc(stack)
                        .sType$Default()
                        .surface(surface)
                        .minImageCount(
                                imageCount(
                                        capabilities.minImageCount(), capabilities.maxImageCount()))
                        .imageFormat(format.format())
                        .imageColorSpace(format.colorSpace())
                        .imageExtent(e -> e.set(width, height))
                        .imageArrayLayers(1)
                        .imageUsage(VK_IMAGE_USAGE_COLOR_ATTACHMENT_BIT)
                        .imageSharingMode(VK_SHARING_MODE_EXCLUSIVE)
                        .preTransform(capabilities.currentTransform())
                        .compositeAlpha(VK_COMPOSITE_ALPHA_OPAQUE_BIT_KHR)
                        .presentMode(VK_PRESENT_MODE_FIFO_KHR) // vsync; every driver has it
                        .clipped(true);
        LongBuffer pointer = stack.mallocLong(1);
        check(vkCreateSwapchainKHR(device, info, null, pointer), "vkCreateSwapchainKHR");
        long swapchain = pointer.get(0);
        cleanup.push(() -> vkDestroySwapchainKHR(device, swapchain, null));
        return swapchain;
    }

    private long createView(MemoryStack stack, long image, int format) {
        VkImageViewCreateInfo info =
                VkImageViewCreateInfo.calloc(stack)
                        .sType$Default()
                        .image(image)
                        .viewType(VK_IMAGE_VIEW_TYPE_2D)
                        .format(format)
                        .subresourceRange(r ->
                                r.aspectMask(VK_IMAGE_ASPECT_COLOR_BIT)
                                        .levelCount(1)
                                        .layerCount(1));
        LongBuffer pointer = stack.mallocLong(1);
        check(vkCreateImageView(device, info, null, pointer), "vkCreateImageView");
        long view = pointer.get(0);
        cleanup.push(() -> vkDestroyImageView(device, view, null));
        return view;
    }
}
