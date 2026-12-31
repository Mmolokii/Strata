package io.github.mmolokii.strata.render;

import static io.github.mmolokii.strata.render.VulkanSupport.check;
import static io.github.mmolokii.strata.render.VulkanSupport.createSemaphore;
import static io.github.mmolokii.strata.render.VulkanSupport.runAll;
import static org.lwjgl.system.MemoryStack.stackPush;
import static org.lwjgl.vulkan.KHRSurface.vkDestroySurfaceKHR;
import static org.lwjgl.vulkan.KHRSwapchain.*;
import static org.lwjgl.vulkan.VK10.*;
import static org.lwjgl.vulkan.VK13.*;

import java.nio.IntBuffer;
import java.nio.LongBuffer;
import java.util.ArrayDeque;
import java.util.Deque;
import org.jspecify.annotations.Nullable;
import org.lwjgl.PointerBuffer;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.vulkan.*;

/**
 * Draws to a window through Vulkan (ADR 0002, ADR 0007). For now a frame is a single colour.
 *
 * <p>Use it from one thread. It follows the window's size by itself.
 */
public final class WindowRenderer implements AutoCloseable {

    /** Frames the CPU may prepare while the GPU is still drawing earlier ones. */
    private static final int FRAMES_IN_FLIGHT = 2;

    private final Deque<Runnable> cleanup = new ArrayDeque<>();
    private final PresentationTarget target;
    private final VulkanInstance instance;
    private final long surface;
    private final VulkanDevice device;
    private final Frame[] frames = new Frame[FRAMES_IN_FLIGHT];

    private @Nullable Swapchain swapchain;
    private int frameIndex;
    private long framesDrawn;
    private int swapchainsCreated;

    /**
     * Starts Vulkan on {@code target}.
     *
     * @param validation check every Vulkan call with the Khronos validation layer, if installed
     */
    public WindowRenderer(PresentationTarget target, boolean validation) {
        this.target = target;
        boolean started = false;
        try {
            instance = new VulkanInstance(target.requiredInstanceExtensions(), validation);
            cleanup.push(instance::close);
            surface = target.createSurface(instance.handle());
            cleanup.push(() -> vkDestroySurfaceKHR(instance.handle(), surface, null));
            device = new VulkanDevice(instance.handle(), surface);
            cleanup.push(device::close);
            for (int i = 0; i < FRAMES_IN_FLIGHT; i++) {
                frames[i] = createFrame();
            }
            started = true;
        } finally {
            if (!started) {
                runAll(cleanup);
            }
        }
    }

    /** Device and driver name, for logs. */
    public String deviceDescription() {
        return device.description();
    }

    /** Whether the validation layer is on. */
    public boolean validating() {
        return instance.validating();
    }

    /**
     * Validation errors and warnings so far. Read it after {@link #close} for the full count, which
     * includes anything leaked.
     */
    public int validationProblems() {
        return instance.validationProblems();
    }

    public long framesDrawn() {
        return framesDrawn;
    }

    /** How many swapchains there have been: 1, plus one per resize. */
    public int swapchainsCreated() {
        return swapchainsCreated;
    }

    /**
     * Fills the window with one linear RGB colour and presents it, waiting for vsync.
     *
     * @return false if nothing was drawn, because the window has no area or just changed size
     */
    public boolean drawFrame(float red, float green, float blue) {
        Swapchain current = currentSwapchain();
        if (current == null) {
            return false;
        }
        Frame frame = frames[frameIndex];
        try (MemoryStack stack = stackPush()) {
            check(
                    vkWaitForFences(device.handle(), frame.inFlight(), true, Long.MAX_VALUE),
                    "vkWaitForFences");
            IntBuffer imageIndex = stack.mallocInt(1);
            int acquired =
                    vkAcquireNextImageKHR(
                            device.handle(),
                            current.handle(),
                            Long.MAX_VALUE,
                            frame.imageAvailable(),
                            VK_NULL_HANDLE,
                            imageIndex);
            if (acquired == VK_ERROR_OUT_OF_DATE_KHR) {
                dropSwapchain();
                return false;
            }
            if (acquired != VK_SUBOPTIMAL_KHR) {
                check(acquired, "vkAcquireNextImageKHR");
            }
            int image = imageIndex.get(0);

            // Reset only once a submit is certain, or the next wait would never end.
            check(vkResetFences(device.handle(), frame.inFlight()), "vkResetFences");
            record(stack, frame, current, image, red, green, blue);
            submit(stack, frame, current.renderFinished(image));
            int presented = present(stack, current, image);
            framesDrawn++;
            frameIndex = (frameIndex + 1) % FRAMES_IN_FLIGHT;
            if (presented == VK_ERROR_OUT_OF_DATE_KHR || presented == VK_SUBOPTIMAL_KHR) {
                dropSwapchain();
            } else {
                check(presented, "vkQueuePresentKHR");
            }
            return true;
        }
    }

    /** Waits for the GPU, then destroys everything, including the surface. */
    @Override
    public void close() {
        if (cleanup.isEmpty()) {
            return;
        }
        dropSwapchain();
        runAll(cleanup);
    }

    // ---- swapchain

    /** The swapchain for the window's current size, or null while there's nothing to draw into. */
    private @Nullable Swapchain currentSwapchain() {
        int width = target.framebufferWidth();
        int height = target.framebufferHeight();
        if (width == 0 || height == 0) {
            return null;
        }
        if (swapchain != null && (swapchain.width() != width || swapchain.height() != height)) {
            dropSwapchain();
        }
        if (swapchain == null) {
            swapchain = Swapchain.create(device, surface, width, height);
            if (swapchain != null) {
                swapchainsCreated++;
            }
        }
        return swapchain;
    }

    private void dropSwapchain() {
        vkDeviceWaitIdle(device.handle());
        if (swapchain != null) {
            swapchain.close();
            swapchain = null;
        }
    }

    // ---- frames

    /** What one frame in flight owns. */
    private record Frame(
            long commandPool, VkCommandBuffer commands, long imageAvailable, long inFlight) {}

    private Frame createFrame() {
        VkDevice vk = device.handle();
        try (MemoryStack stack = stackPush()) {
            LongBuffer pointer = stack.mallocLong(1);
            VkCommandPoolCreateInfo poolInfo =
                    VkCommandPoolCreateInfo.calloc(stack)
                            .sType$Default()
                            .flags(VK_COMMAND_POOL_CREATE_TRANSIENT_BIT)
                            .queueFamilyIndex(device.queueFamily());
            check(vkCreateCommandPool(vk, poolInfo, null, pointer), "vkCreateCommandPool");
            long pool = pointer.get(0);
            cleanup.push(() -> vkDestroyCommandPool(vk, pool, null));

            VkCommandBufferAllocateInfo allocate =
                    VkCommandBufferAllocateInfo.calloc(stack)
                            .sType$Default()
                            .commandPool(pool)
                            .level(VK_COMMAND_BUFFER_LEVEL_PRIMARY)
                            .commandBufferCount(1);
            PointerBuffer commands = stack.mallocPointer(1);
            check(vkAllocateCommandBuffers(vk, allocate, commands), "vkAllocateCommandBuffers");

            long imageAvailable = createSemaphore(stack, vk);
            cleanup.push(() -> vkDestroySemaphore(vk, imageAvailable, null));

            VkFenceCreateInfo fenceInfo =
                    VkFenceCreateInfo.calloc(stack)
                            .sType$Default()
                            .flags(VK_FENCE_CREATE_SIGNALED_BIT);
            check(vkCreateFence(vk, fenceInfo, null, pointer), "vkCreateFence");
            long inFlight = pointer.get(0);
            cleanup.push(() -> vkDestroyFence(vk, inFlight, null));
            return new Frame(
                    pool, new VkCommandBuffer(commands.get(0), vk), imageAvailable, inFlight);
        }
    }

    private void record(
            MemoryStack stack,
            Frame frame,
            Swapchain current,
            int image,
            float red,
            float green,
            float blue) {
        VkCommandBuffer cmd = frame.commands();
        check(vkResetCommandPool(device.handle(), frame.commandPool(), 0), "vkResetCommandPool");
        VkCommandBufferBeginInfo begin =
                VkCommandBufferBeginInfo.calloc(stack)
                        .sType$Default()
                        .flags(VK_COMMAND_BUFFER_USAGE_ONE_TIME_SUBMIT_BIT);
        check(vkBeginCommandBuffer(cmd, begin), "vkBeginCommandBuffer");
        barrier(
                stack,
                cmd,
                current.image(image),
                0,
                VK_PIPELINE_STAGE_2_COLOR_ATTACHMENT_OUTPUT_BIT,
                VK_ACCESS_2_COLOR_ATTACHMENT_WRITE_BIT,
                VK_IMAGE_LAYOUT_UNDEFINED,
                VK_IMAGE_LAYOUT_COLOR_ATTACHMENT_OPTIMAL);

        VkRenderingAttachmentInfo.Buffer color = VkRenderingAttachmentInfo.calloc(1, stack);
        color.sType$Default()
                .imageView(current.view(image))
                .imageLayout(VK_IMAGE_LAYOUT_COLOR_ATTACHMENT_OPTIMAL)
                .loadOp(VK_ATTACHMENT_LOAD_OP_CLEAR)
                .storeOp(VK_ATTACHMENT_STORE_OP_STORE);
        color.clearValue().color().float32(0, red).float32(1, green).float32(2, blue).float32(3, 1);
        VkRenderingInfo rendering =
                VkRenderingInfo.calloc(stack)
                        .sType$Default()
                        .layerCount(1)
                        .pColorAttachments(color);
        rendering.renderArea().extent().set(current.width(), current.height());
        vkCmdBeginRendering(cmd, rendering);
        vkCmdEndRendering(cmd);

        barrier(
                stack,
                cmd,
                current.image(image),
                VK_ACCESS_2_COLOR_ATTACHMENT_WRITE_BIT,
                VK_PIPELINE_STAGE_2_NONE,
                0,
                VK_IMAGE_LAYOUT_COLOR_ATTACHMENT_OPTIMAL,
                VK_IMAGE_LAYOUT_PRESENT_SRC_KHR);
        check(vkEndCommandBuffer(cmd), "vkEndCommandBuffer");
    }

    /** Changes an image's layout, after earlier colour output has finished. */
    private static void barrier(
            MemoryStack stack,
            VkCommandBuffer cmd,
            long image,
            long srcAccess,
            long dstStage,
            long dstAccess,
            int oldLayout,
            int newLayout) {
        VkImageMemoryBarrier2.Buffer barrier = VkImageMemoryBarrier2.calloc(1, stack);
        barrier.sType$Default()
                .srcStageMask(VK_PIPELINE_STAGE_2_COLOR_ATTACHMENT_OUTPUT_BIT)
                .srcAccessMask(srcAccess)
                .dstStageMask(dstStage)
                .dstAccessMask(dstAccess)
                .oldLayout(oldLayout)
                .newLayout(newLayout)
                .srcQueueFamilyIndex(VK_QUEUE_FAMILY_IGNORED)
                .dstQueueFamilyIndex(VK_QUEUE_FAMILY_IGNORED)
                .image(image);
        barrier.subresourceRange()
                .aspectMask(VK_IMAGE_ASPECT_COLOR_BIT)
                .levelCount(1)
                .layerCount(1);
        vkCmdPipelineBarrier2(
                cmd, VkDependencyInfo.calloc(stack).sType$Default().pImageMemoryBarriers(barrier));
    }

    private void submit(MemoryStack stack, Frame frame, long renderFinished) {
        VkSemaphoreSubmitInfo.Buffer wait = VkSemaphoreSubmitInfo.calloc(1, stack);
        wait.sType$Default()
                .semaphore(frame.imageAvailable())
                .stageMask(VK_PIPELINE_STAGE_2_COLOR_ATTACHMENT_OUTPUT_BIT);
        VkSemaphoreSubmitInfo.Buffer signal = VkSemaphoreSubmitInfo.calloc(1, stack);
        signal.sType$Default()
                .semaphore(renderFinished)
                .stageMask(VK_PIPELINE_STAGE_2_COLOR_ATTACHMENT_OUTPUT_BIT);
        VkCommandBufferSubmitInfo.Buffer commands = VkCommandBufferSubmitInfo.calloc(1, stack);
        commands.sType$Default().commandBuffer(frame.commands());
        VkSubmitInfo2.Buffer submit = VkSubmitInfo2.calloc(1, stack);
        submit.sType$Default()
                .pWaitSemaphoreInfos(wait)
                .pCommandBufferInfos(commands)
                .pSignalSemaphoreInfos(signal);
        check(vkQueueSubmit2(device.queue(), submit, frame.inFlight()), "vkQueueSubmit2");
    }

    private int present(MemoryStack stack, Swapchain current, int image) {
        VkPresentInfoKHR info =
                VkPresentInfoKHR.calloc(stack)
                        .sType$Default()
                        .pWaitSemaphores(stack.longs(current.renderFinished(image)))
                        .swapchainCount(1)
                        .pSwapchains(stack.longs(current.handle()))
                        .pImageIndices(stack.ints(image));
        return vkQueuePresentKHR(device.queue(), info);
    }
}
