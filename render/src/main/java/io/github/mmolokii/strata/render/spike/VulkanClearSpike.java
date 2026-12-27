package io.github.mmolokii.strata.render.spike;

import static org.lwjgl.glfw.GLFW.*;
import static org.lwjgl.glfw.GLFWVulkan.glfwCreateWindowSurface;
import static org.lwjgl.glfw.GLFWVulkan.glfwGetRequiredInstanceExtensions;
import static org.lwjgl.glfw.GLFWVulkan.glfwInitVulkanLoader;
import static org.lwjgl.system.MemoryStack.stackPush;
import static org.lwjgl.system.MemoryUtil.NULL;
import static org.lwjgl.vulkan.EXTDebugUtils.*;
import static org.lwjgl.vulkan.KHRPortabilityEnumeration.VK_INSTANCE_CREATE_ENUMERATE_PORTABILITY_BIT_KHR;
import static org.lwjgl.vulkan.KHRPortabilityEnumeration.VK_KHR_PORTABILITY_ENUMERATION_EXTENSION_NAME;
import static org.lwjgl.vulkan.KHRPortabilitySubset.VK_KHR_PORTABILITY_SUBSET_EXTENSION_NAME;
import static org.lwjgl.vulkan.KHRSurface.*;
import static org.lwjgl.vulkan.KHRSwapchain.*;
import static org.lwjgl.vulkan.VK10.*;
import static org.lwjgl.vulkan.VK11.vkGetPhysicalDeviceFeatures2;
import static org.lwjgl.vulkan.VK11.vkGetPhysicalDeviceProperties2;
import static org.lwjgl.vulkan.VK13.*;

import java.nio.IntBuffer;
import java.nio.LongBuffer;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import org.lwjgl.PointerBuffer;
import org.lwjgl.glfw.GLFWErrorCallback;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.vulkan.*;

/**
 * Spike for #11: can LWJGL drive Vulkan on the author's Mac, through which driver, with which
 * features?
 *
 * <p>Opens a GLFW window, creates a Vulkan instance with validation, picks a device, and clears a
 * swapchain image every frame with dynamic rendering. Resize and minimise recreate the swapchain.
 * With {@code --script} it resizes, minimises and restores the window itself and exits, so a run is
 * repeatable; the exit code is 1 if the validation layer reported any error or warning.
 *
 * <p>Throwaway by design: #14 and #30 promote what survives into the renderer, then this package
 * goes.
 */
public final class VulkanClearSpike {

    private static final int FRAMES_IN_FLIGHT = 2;
    private static final String VALIDATION_LAYER = "VK_LAYER_KHRONOS_validation";

    private final boolean scripted;
    private final List<String> validationMessages = new ArrayList<>();
    private int validationProblems;

    private long window = NULL;
    private boolean framebufferResized;
    private int swapchainRecreations;
    private int minimisedWaits;
    private long framesDrawn;

    // Set in stages while rendering starts up; only cleanup() can see them unset, and it checks.
    @SuppressWarnings("NullAway.Init")
    private VkInstance instance;

    private long debugMessenger = VK_NULL_HANDLE;

    @SuppressWarnings("NullAway.Init")
    private VkDebugUtilsMessengerCallbackEXT debugCallback;

    private long surface = VK_NULL_HANDLE;

    @SuppressWarnings("NullAway.Init")
    private VkPhysicalDevice physicalDevice;

    @SuppressWarnings("NullAway.Init")
    private VkDevice device;

    private int queueFamily = -1;

    @SuppressWarnings("NullAway.Init")
    private VkQueue queue;

    private long swapchain = VK_NULL_HANDLE;
    private int swapchainFormat;
    private int swapchainWidth;
    private int swapchainHeight;
    private long[] swapchainImages = new long[0];
    private long[] swapchainViews = new long[0];
    private long[] renderFinished = new long[0];

    private final long[] commandPools = new long[FRAMES_IN_FLIGHT];
    private final VkCommandBuffer[] commandBuffers = new VkCommandBuffer[FRAMES_IN_FLIGHT];
    private final long[] imageAvailable = new long[FRAMES_IN_FLIGHT];
    private final long[] inFlight = new long[FRAMES_IN_FLIGHT];

    private VulkanClearSpike(boolean scripted) {
        this.scripted = scripted;
    }

    public static void main(String[] args) {
        boolean scripted = List.of(args).contains("--script");
        VulkanClearSpike spike = new VulkanClearSpike(scripted);
        int status;
        try {
            status = spike.run();
        } finally {
            spike.cleanup();
        }
        System.exit(status);
    }

    private int run() {
        GLFWErrorCallback.createPrint(System.err).set();
        // GLFW must find Vulkan through the same loader LWJGL uses, or surfaces won't match the
        // instance.
        glfwInitVulkanLoader(VK.getFunctionProvider().getFunctionAddress("vkGetInstanceProcAddr"));
        if (!glfwInit()) {
            throw new IllegalStateException("glfwInit failed");
        }
        glfwWindowHint(GLFW_CLIENT_API, GLFW_NO_API);
        glfwWindowHint(GLFW_RESIZABLE, GLFW_TRUE);
        window = glfwCreateWindow(800, 600, "Strata · Vulkan spike", NULL, NULL);
        if (window == NULL) {
            throw new IllegalStateException("glfwCreateWindow failed");
        }
        glfwSetFramebufferSizeCallback(window, (w, width, height) -> framebufferResized = true);
        glfwSetKeyCallback(
                window,
                (w, key, scancode, action, mods) -> {
                    if (key == GLFW_KEY_ESCAPE && action == GLFW_RELEASE) {
                        glfwSetWindowShouldClose(w, true);
                    }
                });

        createInstance();
        createSurface();
        pickPhysicalDevice();
        report();
        createDevice();
        createSwapchain();
        createFrameResources();

        loop();
        vkDeviceWaitIdle(device);

        System.out.printf(
                "%nframes drawn: %d, swapchain recreations: %d, waits while minimised: %d,"
                        + " validation errors+warnings: %d%n",
                framesDrawn, swapchainRecreations, minimisedWaits, validationProblems);
        validationMessages.stream().limit(20).forEach(m -> System.out.println("  " + m));
        return validationProblems == 0 ? 0 : 1;
    }

    // ---------------------------------------------------------------- instance

    private void createInstance() {
        try (MemoryStack stack = stackPush()) {
            List<String> layers = new ArrayList<>();
            if (availableInstanceLayers().contains(VALIDATION_LAYER)) {
                layers.add(VALIDATION_LAYER);
            } else {
                System.out.println(
                        "WARNING: " + VALIDATION_LAYER + " not found; running without validation");
            }

            PointerBuffer glfwExtensions = glfwGetRequiredInstanceExtensions();
            if (glfwExtensions == null) {
                throw new IllegalStateException(
                        "GLFW found no Vulkan loader or no surface extensions");
            }
            List<String> extensions = new ArrayList<>();
            for (int i = 0; i < glfwExtensions.remaining(); i++) {
                extensions.add(glfwExtensions.getStringASCII(i));
            }
            extensions.add(VK_EXT_DEBUG_UTILS_EXTENSION_NAME);
            int flags = 0;
            if (availableInstanceExtensions()
                    .contains(VK_KHR_PORTABILITY_ENUMERATION_EXTENSION_NAME)) {
                // MoltenVK and KosmicKrisp may advertise themselves as portability drivers.
                extensions.add(VK_KHR_PORTABILITY_ENUMERATION_EXTENSION_NAME);
                flags |= VK_INSTANCE_CREATE_ENUMERATE_PORTABILITY_BIT_KHR;
            }

            VkApplicationInfo app =
                    VkApplicationInfo.calloc(stack)
                            .sType$Default()
                            .pApplicationName(stack.UTF8("Strata Vulkan spike"))
                            .pEngineName(stack.UTF8("Strata"))
                            .apiVersion(VK_API_VERSION_1_3);

            debugCallback =
                    VkDebugUtilsMessengerCallbackEXT.create((severity, types, data, user) -> {
                        VkDebugUtilsMessengerCallbackDataEXT message =
                                VkDebugUtilsMessengerCallbackDataEXT.create(data);
                        String text = message.pMessageString();
                        if ((severity
                                        & (VK_DEBUG_UTILS_MESSAGE_SEVERITY_ERROR_BIT_EXT
                                                | VK_DEBUG_UTILS_MESSAGE_SEVERITY_WARNING_BIT_EXT))
                                != 0) {
                            validationProblems++;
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
                            .pNext(debugInfo.address()) // also reports problems in vkCreateInstance
                            // itself
                            .flags(flags)
                            .pApplicationInfo(app)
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
            System.out.println("instance layers: " + layers + ", extensions: " + extensions);
        }
    }

    private void createSurface() {
        try (MemoryStack stack = stackPush()) {
            LongBuffer handle = stack.mallocLong(1);
            check(
                    glfwCreateWindowSurface(instance, window, null, handle),
                    "glfwCreateWindowSurface");
            surface = handle.get(0);
        }
    }

    // ---------------------------------------------------------------- device

    private void pickPhysicalDevice() {
        try (MemoryStack stack = stackPush()) {
            IntBuffer count = stack.mallocInt(1);
            check(vkEnumeratePhysicalDevices(instance, count, null), "enumerate devices");
            PointerBuffer devices = stack.mallocPointer(count.get(0));
            check(vkEnumeratePhysicalDevices(instance, count, devices), "enumerate devices");
            for (int i = 0; i < devices.capacity(); i++) {
                VkPhysicalDevice candidate = new VkPhysicalDevice(devices.get(i), instance);
                int family = graphicsPresentFamily(candidate);
                if (family >= 0
                        && deviceExtensions(candidate).contains(VK_KHR_SWAPCHAIN_EXTENSION_NAME)) {
                    physicalDevice = candidate;
                    queueFamily = family;
                    return;
                }
            }
            throw new IllegalStateException(
                    "No Vulkan device can render and present to this window");
        }
    }

    private int graphicsPresentFamily(VkPhysicalDevice candidate) {
        try (MemoryStack stack = stackPush()) {
            IntBuffer count = stack.mallocInt(1);
            vkGetPhysicalDeviceQueueFamilyProperties(candidate, count, null);
            VkQueueFamilyProperties.Buffer families =
                    VkQueueFamilyProperties.malloc(count.get(0), stack);
            vkGetPhysicalDeviceQueueFamilyProperties(candidate, count, families);
            IntBuffer present = stack.mallocInt(1);
            for (int i = 0; i < families.capacity(); i++) {
                vkGetPhysicalDeviceSurfaceSupportKHR(candidate, i, surface, present);
                if ((families.get(i).queueFlags() & VK_QUEUE_GRAPHICS_BIT) != 0
                        && present.get(0) == VK_TRUE) {
                    return i;
                }
            }
            return -1;
        }
    }

    /** Prints what the device and driver offer, for ADR 0007. */
    private void report() {
        try (MemoryStack stack = stackPush()) {
            VkPhysicalDeviceDriverProperties driver =
                    VkPhysicalDeviceDriverProperties.calloc(stack).sType$Default();
            VkPhysicalDeviceProperties2 props2 =
                    VkPhysicalDeviceProperties2.calloc(stack)
                            .sType$Default()
                            .pNext(driver.address());
            vkGetPhysicalDeviceProperties2(physicalDevice, props2);
            VkPhysicalDeviceProperties props = props2.properties();
            VkPhysicalDeviceLimits limits = props.limits();

            VkPhysicalDeviceVulkan13Features v13 =
                    VkPhysicalDeviceVulkan13Features.calloc(stack).sType$Default();
            VkPhysicalDeviceVulkan12Features v12 =
                    VkPhysicalDeviceVulkan12Features.calloc(stack)
                            .sType$Default()
                            .pNext(v13.address());
            VkPhysicalDeviceFeatures2 features2 =
                    VkPhysicalDeviceFeatures2.calloc(stack).sType$Default().pNext(v12.address());
            vkGetPhysicalDeviceFeatures2(physicalDevice, features2);
            VkPhysicalDeviceFeatures core = features2.features();

            Set<String> extensions = deviceExtensions(physicalDevice);
            int api = props.apiVersion();
            VkConformanceVersion conformance = driver.conformanceVersion();

            Map<String, Object> r = new LinkedHashMap<>();
            r.put("device", props.deviceNameString());
            r.put("driver", driver.driverNameString() + " " + driver.driverInfoString());
            r.put(
                    "api version",
                    VK_API_VERSION_MAJOR(api)
                            + "."
                            + VK_API_VERSION_MINOR(api)
                            + "."
                            + VK_API_VERSION_PATCH(api));
            r.put(
                    "conformance version",
                    conformance.major()
                            + "."
                            + conformance.minor()
                            + "."
                            + conformance.subminor()
                            + "."
                            + conformance.patch());
            r.put(
                    "portability subset (non-conformant parts)",
                    extensions.contains(VK_KHR_PORTABILITY_SUBSET_EXTENSION_NAME));
            r.put("queue family (graphics+present)", queueFamily);
            r.put("compute on that family", (familyFlags(queueFamily) & VK_QUEUE_COMPUTE_BIT) != 0);
            r.put("1.3 dynamicRendering", v13.dynamicRendering());
            r.put("1.3 synchronization2", v13.synchronization2());
            r.put("1.3 maintenance4", v13.maintenance4());
            r.put("1.2 descriptorIndexing", v12.descriptorIndexing());
            r.put("1.2 runtimeDescriptorArray", v12.runtimeDescriptorArray());
            r.put("1.2 descriptorBindingPartiallyBound", v12.descriptorBindingPartiallyBound());
            r.put(
                    "1.2 shaderSampledImageArrayNonUniformIndexing",
                    v12.shaderSampledImageArrayNonUniformIndexing());
            r.put("1.2 bufferDeviceAddress", v12.bufferDeviceAddress());
            r.put("1.2 timelineSemaphore", v12.timelineSemaphore());
            r.put("1.2 drawIndirectCount", v12.drawIndirectCount());
            r.put("multiDrawIndirect", core.multiDrawIndirect());
            r.put("drawIndirectFirstInstance", core.drawIndirectFirstInstance());
            r.put("shaderInt64", core.shaderInt64());
            r.put("geometryShader", core.geometryShader());
            r.put("fillModeNonSolid", core.fillModeNonSolid());
            r.put("VK_EXT_mesh_shader", extensions.contains("VK_EXT_mesh_shader"));
            r.put("maxDrawIndirectCount", Integer.toUnsignedString(limits.maxDrawIndirectCount()));
            r.put("maxComputeWorkGroupInvocations", limits.maxComputeWorkGroupInvocations());
            r.put(
                    "maxStorageBufferRange",
                    Integer.toUnsignedString(limits.maxStorageBufferRange()));
            r.put("maxPushConstantsSize", limits.maxPushConstantsSize());
            r.put("maxBoundDescriptorSets", limits.maxBoundDescriptorSets());
            r.put(
                    "maxPerStageDescriptorSampledImages",
                    limits.maxPerStageDescriptorSampledImages());
            r.put("maxImageArrayLayers", limits.maxImageArrayLayers());
            r.put("maxImageDimension2D", limits.maxImageDimension2D());
            r.put("device extensions", extensions.size());

            System.out.println("---- device report ----");
            r.forEach((k, v) -> System.out.printf("%-48s %s%n", k, v));
            System.out.println("-----------------------");

            if (!v13.dynamicRendering() || !v13.synchronization2()) {
                throw new IllegalStateException(
                        "The spike needs dynamicRendering and synchronization2");
            }
        }
    }

    private void createDevice() {
        try (MemoryStack stack = stackPush()) {
            List<String> extensions = new ArrayList<>(List.of(VK_KHR_SWAPCHAIN_EXTENSION_NAME));
            if (deviceExtensions(physicalDevice)
                    .contains(VK_KHR_PORTABILITY_SUBSET_EXTENSION_NAME)) {
                extensions.add(
                        VK_KHR_PORTABILITY_SUBSET_EXTENSION_NAME); // required when advertised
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
            VkPhysicalDeviceFeatures2 features2 =
                    VkPhysicalDeviceFeatures2.calloc(stack).sType$Default().pNext(v13.address());

            VkDeviceCreateInfo info =
                    VkDeviceCreateInfo.calloc(stack)
                            .sType$Default()
                            .pNext(features2.address())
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

    // ---------------------------------------------------------------- swapchain

    private void createSwapchain() {
        try (MemoryStack stack = stackPush()) {
            VkSurfaceCapabilitiesKHR caps = VkSurfaceCapabilitiesKHR.malloc(stack);
            check(
                    vkGetPhysicalDeviceSurfaceCapabilitiesKHR(physicalDevice, surface, caps),
                    "surface caps");

            IntBuffer count = stack.mallocInt(1);
            vkGetPhysicalDeviceSurfaceFormatsKHR(physicalDevice, surface, count, null);
            VkSurfaceFormatKHR.Buffer formats = VkSurfaceFormatKHR.malloc(count.get(0), stack);
            vkGetPhysicalDeviceSurfaceFormatsKHR(physicalDevice, surface, count, formats);
            VkSurfaceFormatKHR chosen = formats.get(0);
            for (VkSurfaceFormatKHR f : formats) {
                if (f.format() == VK_FORMAT_B8G8R8A8_SRGB
                        && f.colorSpace() == VK_COLOR_SPACE_SRGB_NONLINEAR_KHR) {
                    chosen = f;
                }
            }
            swapchainFormat = chosen.format();

            if (caps.currentExtent().width() != 0xFFFFFFFF) {
                swapchainWidth = caps.currentExtent().width();
                swapchainHeight = caps.currentExtent().height();
            } else {
                IntBuffer w = stack.mallocInt(1);
                IntBuffer h = stack.mallocInt(1);
                glfwGetFramebufferSize(window, w, h);
                swapchainWidth =
                        clamp(
                                w.get(0),
                                caps.minImageExtent().width(),
                                caps.maxImageExtent().width());
                swapchainHeight =
                        clamp(
                                h.get(0),
                                caps.minImageExtent().height(),
                                caps.maxImageExtent().height());
            }
            int imageCount = caps.minImageCount() + 1;
            if (caps.maxImageCount() > 0) {
                imageCount = Math.min(imageCount, caps.maxImageCount());
            }

            VkSwapchainCreateInfoKHR info =
                    VkSwapchainCreateInfoKHR.calloc(stack)
                            .sType$Default()
                            .surface(surface)
                            .minImageCount(imageCount)
                            .imageFormat(swapchainFormat)
                            .imageColorSpace(chosen.colorSpace())
                            .imageExtent(e -> e.set(swapchainWidth, swapchainHeight))
                            .imageArrayLayers(1)
                            .imageUsage(VK_IMAGE_USAGE_COLOR_ATTACHMENT_BIT)
                            .imageSharingMode(VK_SHARING_MODE_EXCLUSIVE)
                            .preTransform(caps.currentTransform())
                            .compositeAlpha(VK_COMPOSITE_ALPHA_OPAQUE_BIT_KHR)
                            .presentMode(VK_PRESENT_MODE_FIFO_KHR) // always available; vsync
                            .clipped(true)
                            .oldSwapchain(VK_NULL_HANDLE);
            LongBuffer handle = stack.mallocLong(1);
            check(vkCreateSwapchainKHR(device, info, null, handle), "vkCreateSwapchainKHR");
            swapchain = handle.get(0);

            vkGetSwapchainImagesKHR(device, swapchain, count, null);
            LongBuffer images = stack.mallocLong(count.get(0));
            vkGetSwapchainImagesKHR(device, swapchain, count, images);
            swapchainImages = new long[count.get(0)];
            swapchainViews = new long[count.get(0)];
            renderFinished = new long[count.get(0)];
            for (int i = 0; i < swapchainImages.length; i++) {
                swapchainImages[i] = images.get(i);
                VkImageViewCreateInfo view =
                        VkImageViewCreateInfo.calloc(stack)
                                .sType$Default()
                                .image(swapchainImages[i])
                                .viewType(VK_IMAGE_VIEW_TYPE_2D)
                                .format(swapchainFormat)
                                .subresourceRange(r ->
                                        r.aspectMask(VK_IMAGE_ASPECT_COLOR_BIT)
                                                .levelCount(1)
                                                .layerCount(1));
                check(vkCreateImageView(device, view, null, handle), "vkCreateImageView");
                swapchainViews[i] = handle.get(0);
                // One per image, not per frame: a present may still be waiting on it
                // (VUID-vkQueueSubmit-pSignalSemaphores).
                renderFinished[i] = createSemaphore(stack);
            }
        }
    }

    private void destroySwapchain() {
        for (int i = 0; i < swapchainViews.length; i++) {
            vkDestroyImageView(device, swapchainViews[i], null);
            vkDestroySemaphore(device, renderFinished[i], null);
        }
        swapchainViews = new long[0];
        renderFinished = new long[0];
        if (swapchain != VK_NULL_HANDLE) {
            vkDestroySwapchainKHR(device, swapchain, null);
            swapchain = VK_NULL_HANDLE;
        }
    }

    private void recreateSwapchain() {
        try (MemoryStack stack = stackPush()) {
            IntBuffer w = stack.mallocInt(1);
            IntBuffer h = stack.mallocInt(1);
            glfwGetFramebufferSize(window, w, h);
            // Minimised: a zero-sized swapchain is invalid, so wait until there's something to draw
            // into.
            if (w.get(0) == 0 || h.get(0) == 0) {
                minimisedWaits++;
            }
            while ((w.get(0) == 0 || h.get(0) == 0) && !glfwWindowShouldClose(window)) {
                glfwWaitEventsTimeout(0.05);
                runScript();
                glfwGetFramebufferSize(window, w, h);
            }
        }
        vkDeviceWaitIdle(device);
        destroySwapchain();
        createSwapchain();
        swapchainRecreations++;
        framebufferResized = false;
    }

    // ---------------------------------------------------------------- frames

    private void createFrameResources() {
        try (MemoryStack stack = stackPush()) {
            for (int i = 0; i < FRAMES_IN_FLIGHT; i++) {
                VkCommandPoolCreateInfo pool =
                        VkCommandPoolCreateInfo.calloc(stack)
                                .sType$Default()
                                .flags(VK_COMMAND_POOL_CREATE_TRANSIENT_BIT)
                                .queueFamilyIndex(queueFamily);
                LongBuffer handle = stack.mallocLong(1);
                check(vkCreateCommandPool(device, pool, null, handle), "vkCreateCommandPool");
                commandPools[i] = handle.get(0);

                VkCommandBufferAllocateInfo alloc =
                        VkCommandBufferAllocateInfo.calloc(stack)
                                .sType$Default()
                                .commandPool(commandPools[i])
                                .level(VK_COMMAND_BUFFER_LEVEL_PRIMARY)
                                .commandBufferCount(1);
                PointerBuffer buffer = stack.mallocPointer(1);
                check(vkAllocateCommandBuffers(device, alloc, buffer), "vkAllocateCommandBuffers");
                commandBuffers[i] = new VkCommandBuffer(buffer.get(0), device);

                imageAvailable[i] = createSemaphore(stack);
                VkFenceCreateInfo fence =
                        VkFenceCreateInfo.calloc(stack)
                                .sType$Default()
                                .flags(VK_FENCE_CREATE_SIGNALED_BIT);
                check(vkCreateFence(device, fence, null, handle), "vkCreateFence");
                inFlight[i] = handle.get(0);
            }
        }
    }

    private void loop() {
        int frame = 0;
        long start = System.nanoTime();
        while (!glfwWindowShouldClose(window)) {
            glfwPollEvents();
            runScript();
            if (glfwGetWindowAttrib(window, GLFW_ICONIFIED) == GLFW_TRUE) {
                // macOS keeps the framebuffer size when minimised, so check the flag: draw nothing
                // until restored.
                minimisedWaits++;
                while (glfwGetWindowAttrib(window, GLFW_ICONIFIED) == GLFW_TRUE
                        && !glfwWindowShouldClose(window)) {
                    glfwWaitEventsTimeout(0.05);
                    runScript();
                }
                continue;
            }
            if (drawFrame(frame, (System.nanoTime() - start) / 1e9)) {
                frame = (frame + 1) % FRAMES_IN_FLIGHT;
            }
        }
    }

    /**
     * @return whether a frame was submitted
     */
    private boolean drawFrame(int frame, double seconds) {
        try (MemoryStack stack = stackPush()) {
            vkWaitForFences(device, inFlight[frame], true, Long.MAX_VALUE);

            IntBuffer imageIndex = stack.mallocInt(1);
            int acquired =
                    vkAcquireNextImageKHR(
                            device,
                            swapchain,
                            Long.MAX_VALUE,
                            imageAvailable[frame],
                            VK_NULL_HANDLE,
                            imageIndex);
            if (acquired == VK_ERROR_OUT_OF_DATE_KHR) {
                recreateSwapchain();
                return false;
            }
            if (acquired != VK_SUCCESS && acquired != VK_SUBOPTIMAL_KHR) {
                check(acquired, "vkAcquireNextImageKHR");
            }
            int image = imageIndex.get(0);
            vkResetFences(device, inFlight[frame]);

            vkResetCommandPool(device, commandPools[frame], 0);
            VkCommandBuffer cmd = commandBuffers[frame];
            check(
                    vkBeginCommandBuffer(
                            cmd,
                            VkCommandBufferBeginInfo.calloc(stack)
                                    .sType$Default()
                                    .flags(VK_COMMAND_BUFFER_USAGE_ONE_TIME_SUBMIT_BIT)),
                    "vkBeginCommandBuffer");

            barrier(
                    stack,
                    cmd,
                    swapchainImages[image],
                    VK_PIPELINE_STAGE_2_COLOR_ATTACHMENT_OUTPUT_BIT,
                    0,
                    VK_PIPELINE_STAGE_2_COLOR_ATTACHMENT_OUTPUT_BIT,
                    VK_ACCESS_2_COLOR_ATTACHMENT_WRITE_BIT,
                    VK_IMAGE_LAYOUT_UNDEFINED,
                    VK_IMAGE_LAYOUT_COLOR_ATTACHMENT_OPTIMAL);

            // Slowly cycling slate colour, so a frozen frame is visible.
            float t = (float) seconds;
            VkClearValue clear = VkClearValue.calloc(stack);
            clear.color()
                    .float32(0, 0.15f + 0.10f * (float) Math.sin(t))
                    .float32(1, 0.20f + 0.10f * (float) Math.sin(t + 2.1f))
                    .float32(2, 0.30f + 0.10f * (float) Math.sin(t + 4.2f))
                    .float32(3, 1.0f);
            VkRenderingAttachmentInfo.Buffer color = VkRenderingAttachmentInfo.calloc(1, stack);
            color.get(0)
                    .sType$Default()
                    .imageView(swapchainViews[image])
                    .imageLayout(VK_IMAGE_LAYOUT_COLOR_ATTACHMENT_OPTIMAL)
                    .loadOp(VK_ATTACHMENT_LOAD_OP_CLEAR)
                    .storeOp(VK_ATTACHMENT_STORE_OP_STORE)
                    .clearValue(clear);
            VkRenderingInfo rendering =
                    VkRenderingInfo.calloc(stack)
                            .sType$Default()
                            .renderArea(a -> a.extent().set(swapchainWidth, swapchainHeight))
                            .layerCount(1)
                            .pColorAttachments(color);
            vkCmdBeginRendering(cmd, rendering);
            vkCmdEndRendering(cmd);

            barrier(
                    stack,
                    cmd,
                    swapchainImages[image],
                    VK_PIPELINE_STAGE_2_COLOR_ATTACHMENT_OUTPUT_BIT,
                    VK_ACCESS_2_COLOR_ATTACHMENT_WRITE_BIT,
                    VK_PIPELINE_STAGE_2_NONE,
                    0,
                    VK_IMAGE_LAYOUT_COLOR_ATTACHMENT_OPTIMAL,
                    VK_IMAGE_LAYOUT_PRESENT_SRC_KHR);
            check(vkEndCommandBuffer(cmd), "vkEndCommandBuffer");

            VkSemaphoreSubmitInfo.Buffer wait = VkSemaphoreSubmitInfo.calloc(1, stack);
            wait.get(0)
                    .sType$Default()
                    .semaphore(imageAvailable[frame])
                    .stageMask(VK_PIPELINE_STAGE_2_COLOR_ATTACHMENT_OUTPUT_BIT);
            VkSemaphoreSubmitInfo.Buffer signal = VkSemaphoreSubmitInfo.calloc(1, stack);
            signal.get(0)
                    .sType$Default()
                    .semaphore(renderFinished[image])
                    .stageMask(VK_PIPELINE_STAGE_2_COLOR_ATTACHMENT_OUTPUT_BIT);
            VkCommandBufferSubmitInfo.Buffer cmds = VkCommandBufferSubmitInfo.calloc(1, stack);
            cmds.get(0).sType$Default().commandBuffer(cmd);
            VkSubmitInfo2.Buffer submit = VkSubmitInfo2.calloc(1, stack);
            submit.get(0)
                    .sType$Default()
                    .pWaitSemaphoreInfos(wait)
                    .pCommandBufferInfos(cmds)
                    .pSignalSemaphoreInfos(signal);
            check(vkQueueSubmit2(queue, submit, inFlight[frame]), "vkQueueSubmit2");

            VkPresentInfoKHR present =
                    VkPresentInfoKHR.calloc(stack)
                            .sType$Default()
                            .pWaitSemaphores(stack.longs(renderFinished[image]))
                            .swapchainCount(1)
                            .pSwapchains(stack.longs(swapchain))
                            .pImageIndices(stack.ints(image));
            int presented = vkQueuePresentKHR(queue, present);
            framesDrawn++;
            if (presented == VK_ERROR_OUT_OF_DATE_KHR
                    || presented == VK_SUBOPTIMAL_KHR
                    || framebufferResized) {
                recreateSwapchain();
            } else if (presented != VK_SUCCESS) {
                check(presented, "vkQueuePresentKHR");
            }
            return true;
        }
    }

    private static void barrier(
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

    // ---------------------------------------------------------------- scripted run

    private long scriptStart;
    private int scriptStep;

    /** With --script: resize, minimise, restore, then exit, so the run is repeatable. */
    private void runScript() {
        if (!scripted) {
            return;
        }
        if (scriptStart == 0) {
            scriptStart = System.nanoTime();
        }
        double t = (System.nanoTime() - scriptStart) / 1e9;
        double[] at = {1.0, 2.0, 3.0, 4.0, 5.0, 6.5};
        if (scriptStep >= at.length || t < at[scriptStep]) {
            return;
        }
        switch (scriptStep) {
            case 0 -> glfwSetWindowSize(window, 1024, 768);
            case 1 -> glfwSetWindowSize(window, 640, 360);
            case 2 -> glfwIconifyWindow(window);
            case 3 -> glfwRestoreWindow(window);
            case 4 -> glfwSetWindowSize(window, 800, 600);
            default -> glfwSetWindowShouldClose(window, true);
        }
        System.out.printf("script t=%.1fs step %d%n", t, scriptStep);
        scriptStep++;
    }

    // ---------------------------------------------------------------- helpers

    private long createSemaphore(MemoryStack stack) {
        LongBuffer handle = stack.mallocLong(1);
        check(
                vkCreateSemaphore(
                        device, VkSemaphoreCreateInfo.calloc(stack).sType$Default(), null, handle),
                "vkCreateSemaphore");
        return handle.get(0);
    }

    private int familyFlags(int family) {
        try (MemoryStack stack = stackPush()) {
            IntBuffer count = stack.mallocInt(1);
            vkGetPhysicalDeviceQueueFamilyProperties(physicalDevice, count, null);
            VkQueueFamilyProperties.Buffer families =
                    VkQueueFamilyProperties.malloc(count.get(0), stack);
            vkGetPhysicalDeviceQueueFamilyProperties(physicalDevice, count, families);
            return families.get(family).queueFlags();
        }
    }

    private static Set<String> availableInstanceLayers() {
        try (MemoryStack stack = stackPush()) {
            IntBuffer count = stack.mallocInt(1);
            vkEnumerateInstanceLayerProperties(count, null);
            VkLayerProperties.Buffer layers = VkLayerProperties.malloc(count.get(0), stack);
            vkEnumerateInstanceLayerProperties(count, layers);
            Set<String> names = new TreeSet<>();
            layers.forEach(l -> names.add(l.layerNameString()));
            return names;
        }
    }

    private static Set<String> availableInstanceExtensions() {
        try (MemoryStack stack = stackPush()) {
            IntBuffer count = stack.mallocInt(1);
            vkEnumerateInstanceExtensionProperties((String) null, count, null);
            VkExtensionProperties.Buffer exts = VkExtensionProperties.malloc(count.get(0), stack);
            vkEnumerateInstanceExtensionProperties((String) null, count, exts);
            Set<String> names = new TreeSet<>();
            exts.forEach(e -> names.add(e.extensionNameString()));
            return names;
        }
    }

    private static Set<String> deviceExtensions(VkPhysicalDevice device) {
        try (MemoryStack stack = stackPush()) {
            IntBuffer count = stack.mallocInt(1);
            vkEnumerateDeviceExtensionProperties(device, (String) null, count, null);
            VkExtensionProperties.Buffer exts = VkExtensionProperties.malloc(count.get(0), stack);
            vkEnumerateDeviceExtensionProperties(device, (String) null, count, exts);
            Set<String> names = new TreeSet<>();
            exts.forEach(e -> names.add(e.extensionNameString()));
            return names;
        }
    }

    private static PointerBuffer strings(MemoryStack stack, List<String> values) {
        PointerBuffer buffer = stack.mallocPointer(values.size());
        values.forEach(v -> buffer.put(stack.UTF8(v)));
        return buffer.flip();
    }

    private static int clamp(int value, int min, int max) {
        return Math.max(min, Math.min(max, value));
    }

    private static void check(int result, String what) {
        if (result != VK_SUCCESS) {
            throw new IllegalStateException(what + " failed: VkResult " + result);
        }
    }

    private void cleanup() {
        if (device != null) {
            vkDeviceWaitIdle(device);
            for (int i = 0; i < FRAMES_IN_FLIGHT; i++) {
                if (inFlight[i] != VK_NULL_HANDLE) vkDestroyFence(device, inFlight[i], null);
                if (imageAvailable[i] != VK_NULL_HANDLE)
                    vkDestroySemaphore(device, imageAvailable[i], null);
                if (commandPools[i] != VK_NULL_HANDLE)
                    vkDestroyCommandPool(device, commandPools[i], null);
            }
            destroySwapchain();
            vkDestroyDevice(device, null);
        }
        if (instance != null) {
            if (surface != VK_NULL_HANDLE) vkDestroySurfaceKHR(instance, surface, null);
            if (debugMessenger != VK_NULL_HANDLE)
                vkDestroyDebugUtilsMessengerEXT(instance, debugMessenger, null);
            vkDestroyInstance(instance, null);
        }
        if (debugCallback != null) {
            debugCallback.free();
        }
        if (window != NULL) {
            glfwDestroyWindow(window);
        }
        glfwTerminate();
        GLFWErrorCallback previous = glfwSetErrorCallback(null);
        if (previous != null) {
            previous.free();
        }
    }
}
