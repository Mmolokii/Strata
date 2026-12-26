package io.github.mmolokii.strata.render.spike;

import static org.lwjgl.system.MemoryStack.stackPush;
import static org.lwjgl.vulkan.EXTDebugUtils.*;
import static org.lwjgl.vulkan.KHRPortabilityEnumeration.VK_INSTANCE_CREATE_ENUMERATE_PORTABILITY_BIT_KHR;
import static org.lwjgl.vulkan.KHRPortabilityEnumeration.VK_KHR_PORTABILITY_ENUMERATION_EXTENSION_NAME;
import static org.lwjgl.vulkan.KHRPortabilitySubset.VK_KHR_PORTABILITY_SUBSET_EXTENSION_NAME;
import static org.lwjgl.vulkan.VK10.*;
import static org.lwjgl.vulkan.VK11.vkGetPhysicalDeviceProperties2;
import static org.lwjgl.vulkan.VK13.*;

import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.ByteBuffer;
import java.nio.IntBuffer;
import java.nio.LongBuffer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import javax.imageio.ImageIO;
import org.jspecify.annotations.Nullable;
import org.lwjgl.PointerBuffer;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.system.MemoryUtil;
import org.lwjgl.vulkan.*;

/**
 * Spike for #12: render a frame with no window and no GPU (lavapipe in CI), read it back, and
 * compare it with an approved image.
 *
 * <p>Usage: {@code OffscreenTriangleSpike --out <dir> --golden <png> [--update]}. Writes {@code
 * actual.png}, and on a mismatch {@code expected.png} and {@code diff.png}, to {@code --out}. Exit
 * codes: 0 match, 1 mismatch or validation problem, 2 no golden image (run with {@code --update} to
 * create one, then look at it before committing).
 *
 * <p>Throwaway by design: #13 turns what survives into the golden-image harness, then this class
 * goes.
 */
public final class OffscreenTriangleSpike {

    static final int SIZE = 256;

    /** Largest per-channel difference that still counts as the same pixel. */
    static final int CHANNEL_TOLERANCE = 2;

    private static final String VALIDATION_LAYER = "VK_LAYER_KHRONOS_validation";
    private static final int FORMAT =
            VK_FORMAT_R8G8B8A8_UNORM; // linear, so pixel values are exactly what the shader wrote

    private final List<String> validationMessages = new ArrayList<>();

    // Set in stages while rendering starts up; only cleanup() can see them unset, and it checks.
    @SuppressWarnings("NullAway.Init")
    private VkDebugUtilsMessengerCallbackEXT debugCallback;

    @SuppressWarnings("NullAway.Init")
    private VkInstance instance;

    private long debugMessenger = VK_NULL_HANDLE;

    @SuppressWarnings("NullAway.Init")
    private VkPhysicalDevice physicalDevice;

    @SuppressWarnings("NullAway.Init")
    private VkDevice device;

    @SuppressWarnings("NullAway.Init")
    private VkQueue queue;

    private int queueFamily = -1;

    private OffscreenTriangleSpike() {}

    public static void main(String[] args) throws IOException {
        Path out = Path.of(option(args, "--out", "build/spike-render"));
        Path golden = Path.of(option(args, "--golden", "testdata/golden/spike/triangle.png"));
        boolean update = List.of(args).contains("--update");
        Files.createDirectories(out);

        long start = System.nanoTime();
        OffscreenTriangleSpike spike = new OffscreenTriangleSpike();
        BufferedImage actual;
        try {
            actual = spike.render();
        } finally {
            spike.cleanup();
        }
        long renderMs = (System.nanoTime() - start) / 1_000_000;
        ImageIO.write(actual, "png", out.resolve("actual.png").toFile());
        System.out.printf("rendered %dx%d in %d ms (instance to readback)%n", SIZE, SIZE, renderMs);

        int status = spike.validationMessages.isEmpty() ? 0 : 1;
        if (status != 0) {
            System.out.println("validation errors+warnings: " + spike.validationMessages.size());
            spike.validationMessages.stream().limit(20).forEach(m -> System.out.println("  " + m));
        }

        if (update) {
            Files.createDirectories(golden.toAbsolutePath().getParent());
            ImageIO.write(actual, "png", golden.toFile());
            System.out.println("wrote golden image " + golden + " (look at it before committing)");
            System.exit(status);
        }
        if (!Files.exists(golden)) {
            System.out.println(
                    "no golden image at " + golden + "; run with --update to create one");
            System.exit(2);
        }
        BufferedImage expected = ImageIO.read(golden.toFile());
        Comparison result = compare(expected, actual);
        System.out.println(result);
        if (!result.matches()) {
            ImageIO.write(expected, "png", out.resolve("expected.png").toFile());
            BufferedImage diff = result.diff();
            if (diff != null) { // null when the sizes differ, so there is nothing to overlay
                ImageIO.write(diff, "png", out.resolve("diff.png").toFile());
            }
            System.out.println("mismatch: images are in " + out);
            status = 1;
        }
        System.exit(status);
    }

    /**
     * Per-pixel comparison: a pixel differs if any channel is more than {@link #CHANNEL_TOLERANCE}
     * apart.
     */
    static Comparison compare(BufferedImage expected, BufferedImage actual) {
        if (expected.getWidth() != actual.getWidth()
                || expected.getHeight() != actual.getHeight()) {
            return new Comparison(false, -1, -1, null);
        }
        BufferedImage diff =
                new BufferedImage(
                        expected.getWidth(), expected.getHeight(), BufferedImage.TYPE_INT_RGB);
        int differing = 0;
        int maxDelta = 0;
        for (int y = 0; y < expected.getHeight(); y++) {
            for (int x = 0; x < expected.getWidth(); x++) {
                int a = expected.getRGB(x, y);
                int b = actual.getRGB(x, y);
                int delta = 0;
                for (int shift = 0; shift <= 24; shift += 8) {
                    delta =
                            Math.max(
                                    delta,
                                    Math.abs(((a >>> shift) & 0xFF) - ((b >>> shift) & 0xFF)));
                }
                maxDelta = Math.max(maxDelta, delta);
                if (delta > CHANNEL_TOLERANCE) {
                    differing++;
                    diff.setRGB(x, y, 0xFF00FF); // magenta marks a differing pixel
                } else {
                    int grey =
                            ((a >>> 16 & 0xFF) + (a >>> 8 & 0xFF) + (a & 0xFF))
                                    / 12; // dimmed copy for context
                    diff.setRGB(x, y, grey << 16 | grey << 8 | grey);
                }
            }
        }
        return new Comparison(differing == 0, differing, maxDelta, diff);
    }

    record Comparison(
            boolean matches,
            int differingPixels,
            int maxChannelDelta,
            @Nullable BufferedImage diff) {
        @Override
        public String toString() {
            if (differingPixels < 0) {
                return "size mismatch";
            }
            return String.format(
                    "%s: %d pixels differ by more than %d; largest channel difference %d",
                    matches ? "match" : "MISMATCH",
                    differingPixels,
                    CHANNEL_TOLERANCE,
                    maxChannelDelta);
        }
    }

    // ---------------------------------------------------------------- rendering

    private BufferedImage render() {
        createInstance();
        pickDevice();
        createDevice();
        try (MemoryStack stack = stackPush()) {
            LongBuffer handle = stack.mallocLong(1);

            // Colour target, and a host-visible buffer to read it back into.
            VkImageCreateInfo imageInfo =
                    VkImageCreateInfo.calloc(stack)
                            .sType$Default()
                            .imageType(VK_IMAGE_TYPE_2D)
                            .format(FORMAT)
                            .extent(e -> e.set(SIZE, SIZE, 1))
                            .mipLevels(1)
                            .arrayLayers(1)
                            .samples(VK_SAMPLE_COUNT_1_BIT)
                            .tiling(VK_IMAGE_TILING_OPTIMAL)
                            .usage(
                                    VK_IMAGE_USAGE_COLOR_ATTACHMENT_BIT
                                            | VK_IMAGE_USAGE_TRANSFER_SRC_BIT)
                            .initialLayout(VK_IMAGE_LAYOUT_UNDEFINED);
            check(vkCreateImage(device, imageInfo, null, handle), "vkCreateImage");
            long image = handle.get(0);
            VkMemoryRequirements imageReq = VkMemoryRequirements.malloc(stack);
            vkGetImageMemoryRequirements(device, image, imageReq);
            long imageMemory = allocate(stack, imageReq, VK_MEMORY_PROPERTY_DEVICE_LOCAL_BIT);
            check(vkBindImageMemory(device, image, imageMemory, 0), "vkBindImageMemory");

            VkImageViewCreateInfo viewInfo =
                    VkImageViewCreateInfo.calloc(stack)
                            .sType$Default()
                            .image(image)
                            .viewType(VK_IMAGE_VIEW_TYPE_2D)
                            .format(FORMAT)
                            .subresourceRange(r ->
                                    r.aspectMask(VK_IMAGE_ASPECT_COLOR_BIT)
                                            .levelCount(1)
                                            .layerCount(1));
            check(vkCreateImageView(device, viewInfo, null, handle), "vkCreateImageView");
            long view = handle.get(0);

            long bufferSize = (long) SIZE * SIZE * 4;
            VkBufferCreateInfo bufferInfo =
                    VkBufferCreateInfo.calloc(stack)
                            .sType$Default()
                            .size(bufferSize)
                            .usage(VK_BUFFER_USAGE_TRANSFER_DST_BIT)
                            .sharingMode(VK_SHARING_MODE_EXCLUSIVE);
            check(vkCreateBuffer(device, bufferInfo, null, handle), "vkCreateBuffer");
            long buffer = handle.get(0);
            VkMemoryRequirements bufferReq = VkMemoryRequirements.malloc(stack);
            vkGetBufferMemoryRequirements(device, buffer, bufferReq);
            long bufferMemory =
                    allocate(
                            stack,
                            bufferReq,
                            VK_MEMORY_PROPERTY_HOST_VISIBLE_BIT
                                    | VK_MEMORY_PROPERTY_HOST_COHERENT_BIT);
            check(vkBindBufferMemory(device, buffer, bufferMemory, 0), "vkBindBufferMemory");

            // Pipeline: no vertex input, dynamic rendering into FORMAT.
            long vert = shaderModule(stack, "/shaders/spike/triangle.vert.spv");
            long frag = shaderModule(stack, "/shaders/spike/triangle.frag.spv");
            check(
                    vkCreatePipelineLayout(
                            device,
                            VkPipelineLayoutCreateInfo.calloc(stack).sType$Default(),
                            null,
                            handle),
                    "vkCreatePipelineLayout");
            long layout = handle.get(0);
            long pipeline = createPipeline(stack, layout, vert, frag);

            // Record: clear, draw, then copy to the buffer.
            VkCommandPoolCreateInfo poolInfo =
                    VkCommandPoolCreateInfo.calloc(stack)
                            .sType$Default()
                            .queueFamilyIndex(queueFamily);
            check(vkCreateCommandPool(device, poolInfo, null, handle), "vkCreateCommandPool");
            long pool = handle.get(0);
            PointerBuffer cb = stack.mallocPointer(1);
            check(
                    vkAllocateCommandBuffers(
                            device,
                            VkCommandBufferAllocateInfo.calloc(stack)
                                    .sType$Default()
                                    .commandPool(pool)
                                    .level(VK_COMMAND_BUFFER_LEVEL_PRIMARY)
                                    .commandBufferCount(1),
                            cb),
                    "vkAllocateCommandBuffers");
            VkCommandBuffer cmd = new VkCommandBuffer(cb.get(0), device);
            check(
                    vkBeginCommandBuffer(
                            cmd,
                            VkCommandBufferBeginInfo.calloc(stack)
                                    .sType$Default()
                                    .flags(VK_COMMAND_BUFFER_USAGE_ONE_TIME_SUBMIT_BIT)),
                    "vkBeginCommandBuffer");

            imageBarrier(
                    stack,
                    cmd,
                    image,
                    VK_PIPELINE_STAGE_2_NONE,
                    0,
                    VK_PIPELINE_STAGE_2_COLOR_ATTACHMENT_OUTPUT_BIT,
                    VK_ACCESS_2_COLOR_ATTACHMENT_WRITE_BIT,
                    VK_IMAGE_LAYOUT_UNDEFINED,
                    VK_IMAGE_LAYOUT_COLOR_ATTACHMENT_OPTIMAL);
            VkClearValue clear = VkClearValue.calloc(stack);
            clear.color().float32(0, 0.0f).float32(1, 0.0f).float32(2, 0.0f).float32(3, 1.0f);
            VkRenderingAttachmentInfo.Buffer color = VkRenderingAttachmentInfo.calloc(1, stack);
            color.get(0)
                    .sType$Default()
                    .imageView(view)
                    .imageLayout(VK_IMAGE_LAYOUT_COLOR_ATTACHMENT_OPTIMAL)
                    .loadOp(VK_ATTACHMENT_LOAD_OP_CLEAR)
                    .storeOp(VK_ATTACHMENT_STORE_OP_STORE)
                    .clearValue(clear);
            vkCmdBeginRendering(
                    cmd,
                    VkRenderingInfo.calloc(stack)
                            .sType$Default()
                            .renderArea(a -> a.extent().set(SIZE, SIZE))
                            .layerCount(1)
                            .pColorAttachments(color));
            vkCmdBindPipeline(cmd, VK_PIPELINE_BIND_POINT_GRAPHICS, pipeline);
            vkCmdDraw(cmd, 3, 1, 0, 0);
            vkCmdEndRendering(cmd);

            imageBarrier(
                    stack,
                    cmd,
                    image,
                    VK_PIPELINE_STAGE_2_COLOR_ATTACHMENT_OUTPUT_BIT,
                    VK_ACCESS_2_COLOR_ATTACHMENT_WRITE_BIT,
                    VK_PIPELINE_STAGE_2_COPY_BIT,
                    VK_ACCESS_2_TRANSFER_READ_BIT,
                    VK_IMAGE_LAYOUT_COLOR_ATTACHMENT_OPTIMAL,
                    VK_IMAGE_LAYOUT_TRANSFER_SRC_OPTIMAL);
            VkBufferImageCopy.Buffer region = VkBufferImageCopy.calloc(1, stack);
            region.get(0)
                    .imageSubresource(s -> s.aspectMask(VK_IMAGE_ASPECT_COLOR_BIT).layerCount(1))
                    .imageExtent(e -> e.set(SIZE, SIZE, 1));
            vkCmdCopyImageToBuffer(
                    cmd, image, VK_IMAGE_LAYOUT_TRANSFER_SRC_OPTIMAL, buffer, region);
            VkBufferMemoryBarrier2.Buffer toHost = VkBufferMemoryBarrier2.calloc(1, stack);
            toHost.get(0)
                    .sType$Default()
                    .srcStageMask(VK_PIPELINE_STAGE_2_COPY_BIT)
                    .srcAccessMask(VK_ACCESS_2_TRANSFER_WRITE_BIT)
                    .dstStageMask(VK_PIPELINE_STAGE_2_HOST_BIT)
                    .dstAccessMask(VK_ACCESS_2_HOST_READ_BIT)
                    .srcQueueFamilyIndex(VK_QUEUE_FAMILY_IGNORED)
                    .dstQueueFamilyIndex(VK_QUEUE_FAMILY_IGNORED)
                    .buffer(buffer)
                    .size(VK_WHOLE_SIZE);
            vkCmdPipelineBarrier2(
                    cmd,
                    VkDependencyInfo.calloc(stack).sType$Default().pBufferMemoryBarriers(toHost));
            check(vkEndCommandBuffer(cmd), "vkEndCommandBuffer");

            check(
                    vkCreateFence(
                            device, VkFenceCreateInfo.calloc(stack).sType$Default(), null, handle),
                    "vkCreateFence");
            long fence = handle.get(0);
            VkCommandBufferSubmitInfo.Buffer cmds = VkCommandBufferSubmitInfo.calloc(1, stack);
            cmds.get(0).sType$Default().commandBuffer(cmd);
            VkSubmitInfo2.Buffer submit = VkSubmitInfo2.calloc(1, stack);
            submit.get(0).sType$Default().pCommandBufferInfos(cmds);
            check(vkQueueSubmit2(queue, submit, fence), "vkQueueSubmit2");
            check(vkWaitForFences(device, fence, true, Long.MAX_VALUE), "vkWaitForFences");

            PointerBuffer mapped = stack.mallocPointer(1);
            check(vkMapMemory(device, bufferMemory, 0, bufferSize, 0, mapped), "vkMapMemory");
            ByteBuffer pixels = MemoryUtil.memByteBuffer(mapped.get(0), (int) bufferSize);
            BufferedImage result = new BufferedImage(SIZE, SIZE, BufferedImage.TYPE_INT_ARGB);
            for (int y = 0; y < SIZE; y++) {
                for (int x = 0; x < SIZE; x++) {
                    int i = (y * SIZE + x) * 4;
                    int r = pixels.get(i) & 0xFF;
                    int g = pixels.get(i + 1) & 0xFF;
                    int b = pixels.get(i + 2) & 0xFF;
                    int a = pixels.get(i + 3) & 0xFF;
                    result.setRGB(x, y, a << 24 | r << 16 | g << 8 | b);
                }
            }
            vkUnmapMemory(device, bufferMemory);

            vkDestroyFence(device, fence, null);
            vkDestroyCommandPool(device, pool, null);
            vkDestroyPipeline(device, pipeline, null);
            vkDestroyPipelineLayout(device, layout, null);
            vkDestroyShaderModule(device, vert, null);
            vkDestroyShaderModule(device, frag, null);
            vkDestroyBuffer(device, buffer, null);
            vkFreeMemory(device, bufferMemory, null);
            vkDestroyImageView(device, view, null);
            vkDestroyImage(device, image, null);
            vkFreeMemory(device, imageMemory, null);
            return result;
        }
    }

    private long createPipeline(MemoryStack stack, long layout, long vert, long frag) {
        VkPipelineShaderStageCreateInfo.Buffer stages =
                VkPipelineShaderStageCreateInfo.calloc(2, stack);
        stages.get(0)
                .sType$Default()
                .stage(VK_SHADER_STAGE_VERTEX_BIT)
                .module(vert)
                .pName(stack.UTF8("main"));
        stages.get(1)
                .sType$Default()
                .stage(VK_SHADER_STAGE_FRAGMENT_BIT)
                .module(frag)
                .pName(stack.UTF8("main"));

        VkViewport.Buffer viewport = VkViewport.calloc(1, stack);
        viewport.get(0).width(SIZE).height(SIZE).maxDepth(1.0f);
        VkRect2D.Buffer scissor = VkRect2D.calloc(1, stack);
        scissor.get(0).extent().set(SIZE, SIZE);
        VkPipelineColorBlendAttachmentState.Buffer blend =
                VkPipelineColorBlendAttachmentState.calloc(1, stack);
        blend.get(0)
                .colorWriteMask(
                        VK_COLOR_COMPONENT_R_BIT
                                | VK_COLOR_COMPONENT_G_BIT
                                | VK_COLOR_COMPONENT_B_BIT
                                | VK_COLOR_COMPONENT_A_BIT);

        VkPipelineRenderingCreateInfo rendering =
                VkPipelineRenderingCreateInfo.calloc(stack)
                        .sType$Default()
                        .colorAttachmentCount(1)
                        .pColorAttachmentFormats(stack.ints(FORMAT));

        VkGraphicsPipelineCreateInfo.Buffer info = VkGraphicsPipelineCreateInfo.calloc(1, stack);
        info.get(0)
                .sType$Default()
                .pNext(rendering.address())
                .pStages(stages)
                .pVertexInputState(
                        VkPipelineVertexInputStateCreateInfo.calloc(stack).sType$Default())
                .pInputAssemblyState(
                        VkPipelineInputAssemblyStateCreateInfo.calloc(stack)
                                .sType$Default()
                                .topology(VK_PRIMITIVE_TOPOLOGY_TRIANGLE_LIST))
                .pViewportState(
                        VkPipelineViewportStateCreateInfo.calloc(stack)
                                .sType$Default()
                                .viewportCount(1)
                                .pViewports(viewport)
                                .scissorCount(1)
                                .pScissors(scissor))
                .pRasterizationState(
                        VkPipelineRasterizationStateCreateInfo.calloc(stack)
                                .sType$Default()
                                .polygonMode(VK_POLYGON_MODE_FILL)
                                .cullMode(VK_CULL_MODE_NONE)
                                .frontFace(VK_FRONT_FACE_CLOCKWISE)
                                .lineWidth(1.0f))
                .pMultisampleState(
                        VkPipelineMultisampleStateCreateInfo.calloc(stack)
                                .sType$Default()
                                .rasterizationSamples(VK_SAMPLE_COUNT_1_BIT))
                .pColorBlendState(
                        VkPipelineColorBlendStateCreateInfo.calloc(stack)
                                .sType$Default()
                                .pAttachments(blend))
                .layout(layout);
        LongBuffer handle = stack.mallocLong(1);
        check(
                vkCreateGraphicsPipelines(device, VK_NULL_HANDLE, info, null, handle),
                "vkCreateGraphicsPipelines");
        return handle.get(0);
    }

    private long shaderModule(MemoryStack stack, String resource) {
        byte[] code;
        try (InputStream in = OffscreenTriangleSpike.class.getResourceAsStream(resource)) {
            if (in == null) {
                throw new IllegalStateException(
                        resource + " is missing: shaders are compiled by :render:compileShaders");
            }
            code = in.readAllBytes();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        ByteBuffer spirv = stack.malloc(code.length).put(code).flip();
        LongBuffer handle = stack.mallocLong(1);
        check(
                vkCreateShaderModule(
                        device,
                        VkShaderModuleCreateInfo.calloc(stack).sType$Default().pCode(spirv),
                        null,
                        handle),
                "vkCreateShaderModule " + resource);
        return handle.get(0);
    }

    private long allocate(MemoryStack stack, VkMemoryRequirements req, int properties) {
        VkPhysicalDeviceMemoryProperties memory = VkPhysicalDeviceMemoryProperties.malloc(stack);
        vkGetPhysicalDeviceMemoryProperties(physicalDevice, memory);
        for (int i = 0; i < memory.memoryTypeCount(); i++) {
            if ((req.memoryTypeBits() & (1 << i)) != 0
                    && (memory.memoryTypes(i).propertyFlags() & properties) == properties) {
                LongBuffer handle = stack.mallocLong(1);
                check(
                        vkAllocateMemory(
                                device,
                                VkMemoryAllocateInfo.calloc(stack)
                                        .sType$Default()
                                        .allocationSize(req.size())
                                        .memoryTypeIndex(i),
                                null,
                                handle),
                        "vkAllocateMemory");
                return handle.get(0);
            }
        }
        throw new IllegalStateException("No memory type with properties " + properties);
    }

    private static void imageBarrier(
            MemoryStack stack,
            VkCommandBuffer cmd,
            long image,
            long srcStage,
            long srcAccess,
            long dstStage,
            long dstAccess,
            int oldLayout,
            int newLayout) {
        VkImageMemoryBarrier2.Buffer b = VkImageMemoryBarrier2.calloc(1, stack);
        b.get(0)
                .sType$Default()
                .srcStageMask(srcStage)
                .srcAccessMask(srcAccess)
                .dstStageMask(dstStage)
                .dstAccessMask(dstAccess)
                .oldLayout(oldLayout)
                .newLayout(newLayout)
                .srcQueueFamilyIndex(VK_QUEUE_FAMILY_IGNORED)
                .dstQueueFamilyIndex(VK_QUEUE_FAMILY_IGNORED)
                .image(image)
                .subresourceRange(
                        r -> r.aspectMask(VK_IMAGE_ASPECT_COLOR_BIT).levelCount(1).layerCount(1));
        vkCmdPipelineBarrier2(
                cmd, VkDependencyInfo.calloc(stack).sType$Default().pImageMemoryBarriers(b));
    }

    // ---------------------------------------------------------------- instance and device (no
    // surface)

    private void createInstance() {
        try (MemoryStack stack = stackPush()) {
            List<String> layers = new ArrayList<>();
            if (names(stack, true).contains(VALIDATION_LAYER)) {
                layers.add(VALIDATION_LAYER);
            } else {
                validationMessages.add(
                        VALIDATION_LAYER
                                + " is not installed: refusing to approve an unvalidated frame");
            }
            List<String> extensions = new ArrayList<>(List.of(VK_EXT_DEBUG_UTILS_EXTENSION_NAME));
            int flags = 0;
            if (names(stack, false).contains(VK_KHR_PORTABILITY_ENUMERATION_EXTENSION_NAME)) {
                extensions.add(VK_KHR_PORTABILITY_ENUMERATION_EXTENSION_NAME);
                flags |= VK_INSTANCE_CREATE_ENUMERATE_PORTABILITY_BIT_KHR;
            }
            debugCallback =
                    VkDebugUtilsMessengerCallbackEXT.create((severity, types, data, user) -> {
                        if ((severity
                                        & (VK_DEBUG_UTILS_MESSAGE_SEVERITY_ERROR_BIT_EXT
                                                | VK_DEBUG_UTILS_MESSAGE_SEVERITY_WARNING_BIT_EXT))
                                != 0) {
                            String text =
                                    VkDebugUtilsMessengerCallbackDataEXT.create(data)
                                            .pMessageString();
                            validationMessages.add(text);
                            System.err.println("[validation] " + text);
                        }
                        return VK_FALSE;
                    });
            VkDebugUtilsMessengerCreateInfoEXT debugInfo =
                    VkDebugUtilsMessengerCreateInfoEXT.calloc(stack)
                            .sType$Default()
                            .messageSeverity(
                                    VK_DEBUG_UTILS_MESSAGE_SEVERITY_WARNING_BIT_EXT
                                            | VK_DEBUG_UTILS_MESSAGE_SEVERITY_ERROR_BIT_EXT)
                            .messageType(
                                    VK_DEBUG_UTILS_MESSAGE_TYPE_GENERAL_BIT_EXT
                                            | VK_DEBUG_UTILS_MESSAGE_TYPE_VALIDATION_BIT_EXT
                                            | VK_DEBUG_UTILS_MESSAGE_TYPE_PERFORMANCE_BIT_EXT)
                            .pfnUserCallback(debugCallback);
            VkInstanceCreateInfo info =
                    VkInstanceCreateInfo.calloc(stack)
                            .sType$Default()
                            .pNext(debugInfo.address())
                            .flags(flags)
                            .pApplicationInfo(
                                    VkApplicationInfo.calloc(stack)
                                            .sType$Default()
                                            .pApplicationName(stack.UTF8("Strata offscreen spike"))
                                            .apiVersion(VK_API_VERSION_1_3))
                            .ppEnabledLayerNames(strings(stack, layers))
                            .ppEnabledExtensionNames(strings(stack, extensions));
            PointerBuffer handle = stack.mallocPointer(1);
            check(vkCreateInstance(info, null, handle), "vkCreateInstance");
            instance = new VkInstance(handle.get(0), info);
            LongBuffer messenger = stack.mallocLong(1);
            check(
                    vkCreateDebugUtilsMessengerEXT(instance, debugInfo, null, messenger),
                    "debug messenger");
            debugMessenger = messenger.get(0);
        }
    }

    private void pickDevice() {
        try (MemoryStack stack = stackPush()) {
            IntBuffer count = stack.mallocInt(1);
            check(vkEnumeratePhysicalDevices(instance, count, null), "enumerate devices");
            if (count.get(0) == 0) {
                throw new IllegalStateException(
                        "No Vulkan device. In CI, is mesa-vulkan-drivers (lavapipe) installed?");
            }
            PointerBuffer devices = stack.mallocPointer(count.get(0));
            check(vkEnumeratePhysicalDevices(instance, count, devices), "enumerate devices");
            physicalDevice = new VkPhysicalDevice(devices.get(0), instance);

            IntBuffer families = stack.mallocInt(1);
            vkGetPhysicalDeviceQueueFamilyProperties(physicalDevice, families, null);
            VkQueueFamilyProperties.Buffer props =
                    VkQueueFamilyProperties.malloc(families.get(0), stack);
            vkGetPhysicalDeviceQueueFamilyProperties(physicalDevice, families, props);
            for (int i = 0; i < props.capacity(); i++) {
                if ((props.get(i).queueFlags() & VK_QUEUE_GRAPHICS_BIT) != 0) {
                    queueFamily = i;
                    break;
                }
            }
            VkPhysicalDeviceDriverProperties driver =
                    VkPhysicalDeviceDriverProperties.calloc(stack).sType$Default();
            VkPhysicalDeviceProperties2 props2 =
                    VkPhysicalDeviceProperties2.calloc(stack)
                            .sType$Default()
                            .pNext(driver.address());
            vkGetPhysicalDeviceProperties2(physicalDevice, props2);
            System.out.printf(
                    "device: %s, driver: %s %s%n",
                    props2.properties().deviceNameString(),
                    driver.driverNameString(),
                    driver.driverInfoString());
        }
    }

    private void createDevice() {
        try (MemoryStack stack = stackPush()) {
            List<String> extensions = new ArrayList<>();
            IntBuffer count = stack.mallocInt(1);
            vkEnumerateDeviceExtensionProperties(physicalDevice, (String) null, count, null);
            VkExtensionProperties.Buffer exts = VkExtensionProperties.malloc(count.get(0), stack);
            vkEnumerateDeviceExtensionProperties(physicalDevice, (String) null, count, exts);
            Set<String> available = new TreeSet<>();
            exts.forEach(e -> available.add(e.extensionNameString()));
            if (available.contains(VK_KHR_PORTABILITY_SUBSET_EXTENSION_NAME)) {
                extensions.add(VK_KHR_PORTABILITY_SUBSET_EXTENSION_NAME);
            }
            VkDeviceQueueCreateInfo.Buffer queues = VkDeviceQueueCreateInfo.calloc(1, stack);
            queues.get(0)
                    .sType$Default()
                    .queueFamilyIndex(queueFamily)
                    .pQueuePriorities(stack.floats(1.0f));
            VkPhysicalDeviceVulkan13Features v13 =
                    VkPhysicalDeviceVulkan13Features.calloc(stack)
                            .sType$Default()
                            .dynamicRendering(true)
                            .synchronization2(true);
            VkPhysicalDeviceFeatures2 features =
                    VkPhysicalDeviceFeatures2.calloc(stack).sType$Default().pNext(v13.address());
            VkDeviceCreateInfo info =
                    VkDeviceCreateInfo.calloc(stack)
                            .sType$Default()
                            .pNext(features.address())
                            .pQueueCreateInfos(queues)
                            .ppEnabledExtensionNames(strings(stack, extensions));
            PointerBuffer handle = stack.mallocPointer(1);
            check(vkCreateDevice(physicalDevice, info, null, handle), "vkCreateDevice");
            device = new VkDevice(handle.get(0), physicalDevice, info, VK_API_VERSION_1_3);
            PointerBuffer q = stack.mallocPointer(1);
            vkGetDeviceQueue(device, queueFamily, 0, q);
            queue = new VkQueue(q.get(0), device);
        }
    }

    private static Set<String> names(MemoryStack stack, boolean layers) {
        IntBuffer count = stack.mallocInt(1);
        Set<String> names = new TreeSet<>();
        if (layers) {
            vkEnumerateInstanceLayerProperties(count, null);
            VkLayerProperties.Buffer props = VkLayerProperties.malloc(count.get(0), stack);
            vkEnumerateInstanceLayerProperties(count, props);
            props.forEach(p -> names.add(p.layerNameString()));
        } else {
            vkEnumerateInstanceExtensionProperties((String) null, count, null);
            VkExtensionProperties.Buffer props = VkExtensionProperties.malloc(count.get(0), stack);
            vkEnumerateInstanceExtensionProperties((String) null, count, props);
            props.forEach(p -> names.add(p.extensionNameString()));
        }
        return names;
    }

    private static PointerBuffer strings(MemoryStack stack, List<String> values) {
        PointerBuffer buffer = stack.mallocPointer(values.size());
        values.forEach(v -> buffer.put(stack.UTF8(v)));
        return buffer.flip();
    }

    private static String option(String[] args, String name, String fallback) {
        for (int i = 0; i < args.length - 1; i++) {
            if (args[i].equals(name)) {
                return args[i + 1];
            }
        }
        return fallback;
    }

    private static void check(int result, String what) {
        if (result != VK_SUCCESS) {
            throw new IllegalStateException(what + " failed: VkResult " + result);
        }
    }

    private void cleanup() {
        if (device != null) {
            vkDestroyDevice(device, null);
        }
        if (instance != null) {
            if (debugMessenger != VK_NULL_HANDLE) {
                vkDestroyDebugUtilsMessengerEXT(instance, debugMessenger, null);
            }
            vkDestroyInstance(instance, null);
        }
        if (debugCallback != null) {
            debugCallback.free();
        }
    }
}
