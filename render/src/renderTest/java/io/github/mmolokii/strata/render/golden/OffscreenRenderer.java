package io.github.mmolokii.strata.render.golden;

import static org.lwjgl.system.MemoryStack.stackPush;
import static org.lwjgl.vulkan.EXTDebugUtils.*;
import static org.lwjgl.vulkan.KHRPortabilityEnumeration.VK_INSTANCE_CREATE_ENUMERATE_PORTABILITY_BIT_KHR;
import static org.lwjgl.vulkan.KHRPortabilityEnumeration.VK_KHR_PORTABILITY_ENUMERATION_EXTENSION_NAME;
import static org.lwjgl.vulkan.KHRPortabilitySubset.VK_KHR_PORTABILITY_SUBSET_EXTENSION_NAME;
import static org.lwjgl.vulkan.VK10.*;
import static org.lwjgl.vulkan.VK11.vkGetPhysicalDeviceProperties2;
import static org.lwjgl.vulkan.VK12.VK_DRIVER_ID_MESA_LLVMPIPE;
import static org.lwjgl.vulkan.VK13.*;

import java.awt.image.BufferedImage;
import java.nio.ByteBuffer;
import java.nio.IntBuffer;
import java.nio.LongBuffer;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import org.lwjgl.PointerBuffer;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.system.MemoryUtil;
import org.lwjgl.vulkan.*;

/**
 * Renders scenes with no window or surface and reads the pixels back. One instance serves many
 * scenes.
 *
 * <p>The Khronos validation layer is always on, and its errors and warnings are returned with each
 * frame. Refuses to start without it.
 */
final class OffscreenRenderer implements AutoCloseable {

    /** Linear, so the pixels read back are exactly what the shader wrote (ADR 0015). */
    private static final int FORMAT = VK_FORMAT_R8G8B8A8_UNORM;

    private static final String VALIDATION_LAYER = "VK_LAYER_KHRONOS_validation";
    private static final long FRAME_TIMEOUT_NANOS = 60_000_000_000L;

    private final List<String> validationMessages = new ArrayList<>();

    /** Destroys the instance and device, last created first. */
    private final Deque<Runnable> cleanup = new ArrayDeque<>();

    private final VkInstance instance;
    private final VkPhysicalDevice physicalDevice;
    private final Frame.Driver driver;
    private final int queueFamily;
    private final VkDevice device;
    private final VkQueue queue;

    OffscreenRenderer() {
        boolean started = false;
        try {
            instance = createInstance();
            physicalDevice = firstDevice();
            driver = describeDriver();
            queueFamily = graphicsQueueFamily();
            device = createDevice();
            queue = graphicsQueue();
            started = true;
        } finally {
            if (!started) {
                runAll(cleanup);
            }
        }
    }

    Frame.Driver driver() {
        return driver;
    }

    /** Renders one frame. Its validation messages include any from creating the scene. */
    Frame render(Scene scene) {
        validationMessages.clear();
        Deque<Runnable> frameCleanup = new ArrayDeque<>();
        BufferedImage image;
        try {
            image = render(scene, frameCleanup);
        } finally {
            runAll(frameCleanup);
        }
        return new Frame(image, driver, List.copyOf(validationMessages));
    }

    /**
     * Destroys the device and returns what validation says about it, such as objects a scene
     * leaked.
     */
    List<String> shutDown() {
        validationMessages.clear();
        runAll(cleanup);
        return List.copyOf(validationMessages);
    }

    @Override
    public void close() {
        runAll(cleanup);
    }

    private BufferedImage render(Scene scene, Deque<Runnable> frameCleanup) {
        int width = scene.width();
        int height = scene.height();
        try (MemoryStack stack = stackPush()) {
            long image = createImage(stack, width, height, frameCleanup);
            long view = createView(stack, image, frameCleanup);
            int bufferSize = Math.multiplyExact(Math.multiplyExact(width, height), 4);
            ReadbackBuffer readback = createReadbackBuffer(stack, bufferSize, frameCleanup);
            Scene.Drawing drawing = scene.create(device, FORMAT);
            frameCleanup.push(drawing::close);

            VkCommandBuffer cmd = beginCommands(stack, frameCleanup);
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
            beginRendering(stack, cmd, view, width, height);
            drawing.record(cmd);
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
            copyToHost(stack, cmd, image, readback.buffer(), width, height);
            check(vkEndCommandBuffer(cmd), "vkEndCommandBuffer");
            submitAndWait(stack, cmd, frameCleanup);
            return read(stack, readback.memory(), bufferSize, width, height);
        }
    }

    // ---- per-frame objects

    private long createImage(
            MemoryStack stack, int width, int height, Deque<Runnable> frameCleanup) {
        VkImageCreateInfo info =
                VkImageCreateInfo.calloc(stack)
                        .sType$Default()
                        .imageType(VK_IMAGE_TYPE_2D)
                        .format(FORMAT)
                        .extent(e -> e.set(width, height, 1))
                        .mipLevels(1)
                        .arrayLayers(1)
                        .samples(VK_SAMPLE_COUNT_1_BIT)
                        .tiling(VK_IMAGE_TILING_OPTIMAL)
                        .usage(
                                VK_IMAGE_USAGE_COLOR_ATTACHMENT_BIT
                                        | VK_IMAGE_USAGE_TRANSFER_SRC_BIT)
                        .initialLayout(VK_IMAGE_LAYOUT_UNDEFINED);
        LongBuffer handle = stack.mallocLong(1);
        check(vkCreateImage(device, info, null, handle), "vkCreateImage");
        long image = handle.get(0);
        frameCleanup.push(() -> vkDestroyImage(device, image, null));
        VkMemoryRequirements requirements = VkMemoryRequirements.malloc(stack);
        vkGetImageMemoryRequirements(device, image, requirements);
        long memory =
                allocate(stack, requirements, VK_MEMORY_PROPERTY_DEVICE_LOCAL_BIT, frameCleanup);
        check(vkBindImageMemory(device, image, memory, 0), "vkBindImageMemory");
        return image;
    }

    private long createView(MemoryStack stack, long image, Deque<Runnable> frameCleanup) {
        VkImageViewCreateInfo info =
                VkImageViewCreateInfo.calloc(stack)
                        .sType$Default()
                        .image(image)
                        .viewType(VK_IMAGE_VIEW_TYPE_2D)
                        .format(FORMAT)
                        .subresourceRange(r ->
                                r.aspectMask(VK_IMAGE_ASPECT_COLOR_BIT)
                                        .levelCount(1)
                                        .layerCount(1));
        LongBuffer handle = stack.mallocLong(1);
        check(vkCreateImageView(device, info, null, handle), "vkCreateImageView");
        long view = handle.get(0);
        frameCleanup.push(() -> vkDestroyImageView(device, view, null));
        return view;
    }

    private record ReadbackBuffer(long buffer, long memory) {}

    private ReadbackBuffer createReadbackBuffer(
            MemoryStack stack, int size, Deque<Runnable> frameCleanup) {
        VkBufferCreateInfo info =
                VkBufferCreateInfo.calloc(stack)
                        .sType$Default()
                        .size(size)
                        .usage(VK_BUFFER_USAGE_TRANSFER_DST_BIT)
                        .sharingMode(VK_SHARING_MODE_EXCLUSIVE);
        LongBuffer handle = stack.mallocLong(1);
        check(vkCreateBuffer(device, info, null, handle), "vkCreateBuffer");
        long buffer = handle.get(0);
        frameCleanup.push(() -> vkDestroyBuffer(device, buffer, null));
        VkMemoryRequirements requirements = VkMemoryRequirements.malloc(stack);
        vkGetBufferMemoryRequirements(device, buffer, requirements);
        long memory =
                allocate(
                        stack,
                        requirements,
                        VK_MEMORY_PROPERTY_HOST_VISIBLE_BIT | VK_MEMORY_PROPERTY_HOST_COHERENT_BIT,
                        frameCleanup);
        check(vkBindBufferMemory(device, buffer, memory, 0), "vkBindBufferMemory");
        return new ReadbackBuffer(buffer, memory);
    }

    private long allocate(
            MemoryStack stack,
            VkMemoryRequirements requirements,
            int properties,
            Deque<Runnable> frameCleanup) {
        VkPhysicalDeviceMemoryProperties available = VkPhysicalDeviceMemoryProperties.malloc(stack);
        vkGetPhysicalDeviceMemoryProperties(physicalDevice, available);
        for (int i = 0; i < available.memoryTypeCount(); i++) {
            if ((requirements.memoryTypeBits() & (1 << i)) != 0
                    && (available.memoryTypes(i).propertyFlags() & properties) == properties) {
                VkMemoryAllocateInfo info =
                        VkMemoryAllocateInfo.calloc(stack)
                                .sType$Default()
                                .allocationSize(requirements.size())
                                .memoryTypeIndex(i);
                LongBuffer handle = stack.mallocLong(1);
                check(vkAllocateMemory(device, info, null, handle), "vkAllocateMemory");
                long memory = handle.get(0);
                frameCleanup.push(() -> vkFreeMemory(device, memory, null));
                return memory;
            }
        }
        throw new IllegalStateException("No memory type with properties " + properties);
    }

    // ---- commands

    private VkCommandBuffer beginCommands(MemoryStack stack, Deque<Runnable> frameCleanup) {
        VkCommandPoolCreateInfo poolInfo =
                VkCommandPoolCreateInfo.calloc(stack).sType$Default().queueFamilyIndex(queueFamily);
        LongBuffer handle = stack.mallocLong(1);
        check(vkCreateCommandPool(device, poolInfo, null, handle), "vkCreateCommandPool");
        long pool = handle.get(0);
        frameCleanup.push(() -> vkDestroyCommandPool(device, pool, null));
        VkCommandBufferAllocateInfo info =
                VkCommandBufferAllocateInfo.calloc(stack)
                        .sType$Default()
                        .commandPool(pool)
                        .level(VK_COMMAND_BUFFER_LEVEL_PRIMARY)
                        .commandBufferCount(1);
        PointerBuffer pointer = stack.mallocPointer(1);
        check(vkAllocateCommandBuffers(device, info, pointer), "vkAllocateCommandBuffers");
        VkCommandBuffer cmd = new VkCommandBuffer(pointer.get(0), device);
        VkCommandBufferBeginInfo begin =
                VkCommandBufferBeginInfo.calloc(stack)
                        .sType$Default()
                        .flags(VK_COMMAND_BUFFER_USAGE_ONE_TIME_SUBMIT_BIT);
        check(vkBeginCommandBuffer(cmd, begin), "vkBeginCommandBuffer");
        return cmd;
    }

    private static void beginRendering(
            MemoryStack stack, VkCommandBuffer cmd, long view, int width, int height) {
        VkClearValue black = VkClearValue.calloc(stack);
        black.color().float32(3, 1.0f);
        VkRenderingAttachmentInfo.Buffer color = VkRenderingAttachmentInfo.calloc(1, stack);
        color.get(0)
                .sType$Default()
                .imageView(view)
                .imageLayout(VK_IMAGE_LAYOUT_COLOR_ATTACHMENT_OPTIMAL)
                .loadOp(VK_ATTACHMENT_LOAD_OP_CLEAR)
                .storeOp(VK_ATTACHMENT_STORE_OP_STORE)
                .clearValue(black);
        vkCmdBeginRendering(
                cmd,
                VkRenderingInfo.calloc(stack)
                        .sType$Default()
                        .renderArea(a -> a.extent().set(width, height))
                        .layerCount(1)
                        .pColorAttachments(color));
        VkViewport.Buffer viewport = VkViewport.calloc(1, stack);
        viewport.get(0).width(width).height(height).maxDepth(1.0f);
        vkCmdSetViewport(cmd, 0, viewport);
        VkRect2D.Buffer scissor = VkRect2D.calloc(1, stack);
        scissor.get(0).extent().set(width, height);
        vkCmdSetScissor(cmd, 0, scissor);
    }

    private static void copyToHost(
            MemoryStack stack,
            VkCommandBuffer cmd,
            long image,
            long buffer,
            int width,
            int height) {
        VkBufferImageCopy.Buffer region = VkBufferImageCopy.calloc(1, stack);
        region.get(0)
                .imageSubresource(s -> s.aspectMask(VK_IMAGE_ASPECT_COLOR_BIT).layerCount(1))
                .imageExtent(e -> e.set(width, height, 1));
        vkCmdCopyImageToBuffer(cmd, image, VK_IMAGE_LAYOUT_TRANSFER_SRC_OPTIMAL, buffer, region);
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
                cmd, VkDependencyInfo.calloc(stack).sType$Default().pBufferMemoryBarriers(toHost));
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

    private void submitAndWait(
            MemoryStack stack, VkCommandBuffer cmd, Deque<Runnable> frameCleanup) {
        LongBuffer handle = stack.mallocLong(1);
        VkFenceCreateInfo info = VkFenceCreateInfo.calloc(stack).sType$Default();
        check(vkCreateFence(device, info, null, handle), "vkCreateFence");
        long fence = handle.get(0);
        frameCleanup.push(() -> vkDestroyFence(device, fence, null));
        VkCommandBufferSubmitInfo.Buffer commands = VkCommandBufferSubmitInfo.calloc(1, stack);
        commands.get(0).sType$Default().commandBuffer(cmd);
        VkSubmitInfo2.Buffer submit = VkSubmitInfo2.calloc(1, stack);
        submit.get(0).sType$Default().pCommandBufferInfos(commands);
        check(vkQueueSubmit2(queue, submit, fence), "vkQueueSubmit2");
        check(vkWaitForFences(device, fence, true, FRAME_TIMEOUT_NANOS), "vkWaitForFences");
    }

    private BufferedImage read(MemoryStack stack, long memory, int size, int width, int height) {
        PointerBuffer mapped = stack.mallocPointer(1);
        check(vkMapMemory(device, memory, 0, size, 0, mapped), "vkMapMemory");
        ByteBuffer rgba = MemoryUtil.memByteBuffer(mapped.get(0), size);
        BufferedImage image = new BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < height; y++) {
            for (int x = 0; x < width; x++) {
                int i = (y * width + x) * 4;
                int r = rgba.get(i) & 0xFF;
                int g = rgba.get(i + 1) & 0xFF;
                int b = rgba.get(i + 2) & 0xFF;
                int a = rgba.get(i + 3) & 0xFF;
                image.setRGB(x, y, a << 24 | r << 16 | g << 8 | b);
            }
        }
        vkUnmapMemory(device, memory);
        return image;
    }

    // ---- instance and device

    private VkInstance createInstance() {
        Set<String> layers = new TreeSet<>();
        Set<String> available = new TreeSet<>();
        try (MemoryStack stack = stackPush()) {
            IntBuffer count = stack.mallocInt(1);
            check(vkEnumerateInstanceLayerProperties(count, null), "enumerate layers");
            try (var all = VkLayerProperties.malloc(count.get(0))) {
                check(vkEnumerateInstanceLayerProperties(count, all), "enumerate layers");
                all.forEach(layer -> layers.add(layer.layerNameString()));
            }
            String anyLayer = null;
            check(
                    vkEnumerateInstanceExtensionProperties(anyLayer, count, null),
                    "enumerate instance extensions");
            try (var all = VkExtensionProperties.malloc(count.get(0))) {
                check(
                        vkEnumerateInstanceExtensionProperties(anyLayer, count, all),
                        "enumerate instance extensions");
                all.forEach(extension -> available.add(extension.extensionNameString()));
            }
        }
        if (!layers.contains(VALIDATION_LAYER)) {
            throw new IllegalStateException(
                    VALIDATION_LAYER
                            + " is not installed, so these tests would miss invalid Vulkan calls."
                            + " See Setup in AGENTS.md");
        }
        List<String> extensions = new ArrayList<>(List.of(VK_EXT_DEBUG_UTILS_EXTENSION_NAME));
        int flags = 0;
        if (available.contains(VK_KHR_PORTABILITY_ENUMERATION_EXTENSION_NAME)) {
            extensions.add(VK_KHR_PORTABILITY_ENUMERATION_EXTENSION_NAME);
            flags = VK_INSTANCE_CREATE_ENUMERATE_PORTABILITY_BIT_KHR;
        }

        VkDebugUtilsMessengerCallbackEXT callback =
                VkDebugUtilsMessengerCallbackEXT.create((severity, types, data, user) -> {
                    validationMessages.add(
                            VkDebugUtilsMessengerCallbackDataEXT.create(data).pMessageString());
                    return VK_FALSE;
                });
        cleanup.push(callback::free);
        try (MemoryStack stack = stackPush()) {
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
                            .pfnUserCallback(callback);
            VkInstanceCreateInfo info =
                    VkInstanceCreateInfo.calloc(stack)
                            .sType$Default()
                            .pNext(debugInfo.address())
                            .flags(flags)
                            .pApplicationInfo(
                                    VkApplicationInfo.calloc(stack)
                                            .sType$Default()
                                            .pApplicationName(stack.UTF8("Strata render tests"))
                                            .apiVersion(VK_API_VERSION_1_3))
                            .ppEnabledLayerNames(strings(stack, List.of(VALIDATION_LAYER)))
                            .ppEnabledExtensionNames(strings(stack, extensions));
            PointerBuffer pointer = stack.mallocPointer(1);
            check(vkCreateInstance(info, null, pointer), "vkCreateInstance");
            VkInstance created = new VkInstance(pointer.get(0), info);
            cleanup.push(() -> vkDestroyInstance(created, null));
            LongBuffer handle = stack.mallocLong(1);
            check(
                    vkCreateDebugUtilsMessengerEXT(created, debugInfo, null, handle),
                    "vkCreateDebugUtilsMessengerEXT");
            long messenger = handle.get(0);
            cleanup.push(() -> vkDestroyDebugUtilsMessengerEXT(created, messenger, null));
            return created;
        }
    }

    private VkPhysicalDevice firstDevice() {
        try (MemoryStack stack = stackPush()) {
            IntBuffer count = stack.mallocInt(1);
            check(vkEnumeratePhysicalDevices(instance, count, null), "enumerate devices");
            if (count.get(0) == 0) {
                throw new IllegalStateException(
                        "No Vulkan device. Is lavapipe installed? See Setup in AGENTS.md");
            }
            PointerBuffer devices = stack.mallocPointer(count.get(0));
            check(vkEnumeratePhysicalDevices(instance, count, devices), "enumerate devices");
            return new VkPhysicalDevice(devices.get(0), instance);
        }
    }

    private Frame.Driver describeDriver() {
        try (MemoryStack stack = stackPush()) {
            VkPhysicalDeviceDriverProperties properties =
                    VkPhysicalDeviceDriverProperties.calloc(stack).sType$Default();
            VkPhysicalDeviceProperties2 device2 =
                    VkPhysicalDeviceProperties2.calloc(stack)
                            .sType$Default()
                            .pNext(properties.address());
            vkGetPhysicalDeviceProperties2(physicalDevice, device2);
            return new Frame.Driver(
                    device2.properties().deviceNameString(),
                    properties.driverNameString() + " " + properties.driverInfoString(),
                    properties.driverID() == VK_DRIVER_ID_MESA_LLVMPIPE);
        }
    }

    private int graphicsQueueFamily() {
        try (MemoryStack stack = stackPush()) {
            IntBuffer count = stack.mallocInt(1);
            vkGetPhysicalDeviceQueueFamilyProperties(physicalDevice, count, null);
            VkQueueFamilyProperties.Buffer families =
                    VkQueueFamilyProperties.malloc(count.get(0), stack);
            vkGetPhysicalDeviceQueueFamilyProperties(physicalDevice, count, families);
            for (int i = 0; i < families.capacity(); i++) {
                if ((families.get(i).queueFlags() & VK_QUEUE_GRAPHICS_BIT) != 0) {
                    return i;
                }
            }
        }
        throw new IllegalStateException(driver.device() + " has no graphics queue");
    }

    private VkDevice createDevice() {
        try (MemoryStack stack = stackPush()) {
            List<String> extensions = new ArrayList<>();
            IntBuffer count = stack.mallocInt(1);
            String anyLayer = null;
            check(
                    vkEnumerateDeviceExtensionProperties(physicalDevice, anyLayer, count, null),
                    "enumerate device extensions");
            try (var all = VkExtensionProperties.malloc(count.get(0))) {
                check(
                        vkEnumerateDeviceExtensionProperties(physicalDevice, anyLayer, count, all),
                        "enumerate device extensions");
                // Vulkan requires enabling this one wherever a driver offers it (MoltenVK does).
                if (all.stream()
                        .anyMatch(e ->
                                e.extensionNameString()
                                        .equals(VK_KHR_PORTABILITY_SUBSET_EXTENSION_NAME))) {
                    extensions.add(VK_KHR_PORTABILITY_SUBSET_EXTENSION_NAME);
                }
            }
            VkDeviceQueueCreateInfo.Buffer queues = VkDeviceQueueCreateInfo.calloc(1, stack);
            queues.get(0)
                    .sType$Default()
                    .queueFamilyIndex(queueFamily)
                    .pQueuePriorities(stack.floats(1.0f));
            VkPhysicalDeviceVulkan13Features features13 =
                    VkPhysicalDeviceVulkan13Features.calloc(stack)
                            .sType$Default()
                            .dynamicRendering(true)
                            .synchronization2(true);
            VkDeviceCreateInfo info =
                    VkDeviceCreateInfo.calloc(stack)
                            .sType$Default()
                            .pNext(features13.address())
                            .pQueueCreateInfos(queues)
                            .ppEnabledExtensionNames(strings(stack, extensions));
            PointerBuffer pointer = stack.mallocPointer(1);
            check(vkCreateDevice(physicalDevice, info, null, pointer), "vkCreateDevice");
            VkDevice created =
                    new VkDevice(pointer.get(0), physicalDevice, info, VK_API_VERSION_1_3);
            cleanup.push(() -> vkDestroyDevice(created, null));
            return created;
        }
    }

    private VkQueue graphicsQueue() {
        try (MemoryStack stack = stackPush()) {
            PointerBuffer pointer = stack.mallocPointer(1);
            vkGetDeviceQueue(device, queueFamily, 0, pointer);
            return new VkQueue(pointer.get(0), device);
        }
    }

    // ---- helpers

    static void check(int result, String what) {
        if (result != VK_SUCCESS) {
            throw new IllegalStateException(what + " failed: VkResult " + result);
        }
    }

    private static PointerBuffer strings(MemoryStack stack, List<String> values) {
        PointerBuffer buffer = stack.mallocPointer(values.size());
        values.forEach(value -> buffer.put(stack.UTF8(value)));
        return buffer.flip();
    }

    private static void runAll(Deque<Runnable> actions) {
        while (!actions.isEmpty()) {
            actions.pop().run();
        }
    }
}
