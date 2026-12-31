package io.github.mmolokii.strata.render;

import static io.github.mmolokii.strata.render.VulkanSupport.check;
import static io.github.mmolokii.strata.render.VulkanSupport.deviceExtensions;
import static io.github.mmolokii.strata.render.VulkanSupport.strings;
import static org.lwjgl.system.MemoryStack.stackPush;
import static org.lwjgl.vulkan.KHRPortabilitySubset.VK_KHR_PORTABILITY_SUBSET_EXTENSION_NAME;
import static org.lwjgl.vulkan.KHRSurface.vkGetPhysicalDeviceSurfaceSupportKHR;
import static org.lwjgl.vulkan.KHRSwapchain.VK_KHR_SWAPCHAIN_EXTENSION_NAME;
import static org.lwjgl.vulkan.VK10.*;
import static org.lwjgl.vulkan.VK11.vkGetPhysicalDeviceFeatures2;
import static org.lwjgl.vulkan.VK11.vkGetPhysicalDeviceProperties2;
import static org.lwjgl.vulkan.VK13.VK_API_VERSION_1_3;

import java.nio.IntBuffer;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import org.jspecify.annotations.Nullable;
import org.lwjgl.PointerBuffer;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.vulkan.*;

/** The logical device, and the one queue that draws and presents. */
final class VulkanDevice implements AutoCloseable {

    private final VkPhysicalDevice physical;
    private final int queueFamily;
    private final String description;
    private final VkDevice handle;
    private final VkQueue queue;

    /** Uses the first device that can draw to {@code surface}; the error says why none can. */
    VulkanDevice(VkInstance instance, long surface) {
        Choice choice = choose(instance, surface);
        physical = choice.device();
        queueFamily = choice.queueFamily();
        description = describe(physical);
        handle = create();
        try (MemoryStack stack = stackPush()) {
            PointerBuffer pointer = stack.mallocPointer(1);
            vkGetDeviceQueue(handle, queueFamily, 0, pointer);
            queue = new VkQueue(pointer.get(0), handle);
        }
    }

    VkPhysicalDevice physical() {
        return physical;
    }

    VkDevice handle() {
        return handle;
    }

    VkQueue queue() {
        return queue;
    }

    int queueFamily() {
        return queueFamily;
    }

    /** Device and driver name, for logs. */
    String description() {
        return description;
    }

    @Override
    public void close() {
        vkDestroyDevice(handle, null);
    }

    private record Choice(VkPhysicalDevice device, int queueFamily) {}

    private static Choice choose(VkInstance instance, long surface) {
        try (MemoryStack stack = stackPush()) {
            IntBuffer count = stack.mallocInt(1);
            check(vkEnumeratePhysicalDevices(instance, count, null), "vkEnumeratePhysicalDevices");
            if (count.get(0) == 0) {
                throw new IllegalStateException("No Vulkan driver found any device");
            }
            PointerBuffer devices = stack.mallocPointer(count.get(0));
            check(
                    vkEnumeratePhysicalDevices(instance, count, devices),
                    "vkEnumeratePhysicalDevices");
            List<String> rejected = new ArrayList<>();
            for (int i = 0; i < devices.capacity(); i++) {
                VkPhysicalDevice device = new VkPhysicalDevice(devices.get(i), instance);
                int family = queueFamily(device, surface);
                String problem =
                        family < 0 ? "can't draw to this window" : missingRequirement(device);
                if (problem == null) {
                    return new Choice(device, family);
                }
                rejected.add(name(device) + ": " + problem);
            }
            throw new IllegalStateException("No suitable Vulkan device. " + rejected);
        }
    }

    /** What the renderer needs and {@code device} lacks, or null. #30 adds the full baseline. */
    private static @Nullable String missingRequirement(VkPhysicalDevice device) {
        try (MemoryStack stack = stackPush()) {
            VkPhysicalDeviceProperties properties = VkPhysicalDeviceProperties.malloc(stack);
            vkGetPhysicalDeviceProperties(device, properties);
            if (properties.apiVersion() < VK_API_VERSION_1_3) {
                return "no Vulkan 1.3";
            }
            if (!deviceExtensions(device).contains(VK_KHR_SWAPCHAIN_EXTENSION_NAME)) {
                return "no " + VK_KHR_SWAPCHAIN_EXTENSION_NAME;
            }
            VkPhysicalDeviceVulkan13Features v13 =
                    VkPhysicalDeviceVulkan13Features.calloc(stack).sType$Default();
            vkGetPhysicalDeviceFeatures2(
                    device,
                    VkPhysicalDeviceFeatures2.calloc(stack).sType$Default().pNext(v13.address()));
            if (!v13.dynamicRendering()) {
                return "no dynamicRendering";
            }
            return v13.synchronization2() ? null : "no synchronization2";
        }
    }

    /** The first queue family that can both draw and present, or -1. */
    private static int queueFamily(VkPhysicalDevice device, long surface) {
        try (MemoryStack stack = stackPush()) {
            IntBuffer count = stack.mallocInt(1);
            vkGetPhysicalDeviceQueueFamilyProperties(device, count, null);
            VkQueueFamilyProperties.Buffer families =
                    VkQueueFamilyProperties.malloc(count.get(0), stack);
            vkGetPhysicalDeviceQueueFamilyProperties(device, count, families);
            IntBuffer canPresent = stack.mallocInt(1);
            for (int i = 0; i < families.capacity(); i++) {
                check(
                        vkGetPhysicalDeviceSurfaceSupportKHR(device, i, surface, canPresent),
                        "vkGetPhysicalDeviceSurfaceSupportKHR");
                if ((families.get(i).queueFlags() & VK_QUEUE_GRAPHICS_BIT) != 0
                        && canPresent.get(0) == VK_TRUE) {
                    return i;
                }
            }
            return -1;
        }
    }

    private VkDevice create() {
        try (MemoryStack stack = stackPush()) {
            List<String> extensions = new ArrayList<>(List.of(VK_KHR_SWAPCHAIN_EXTENSION_NAME));
            Set<String> available = deviceExtensions(physical);
            if (available.contains(VK_KHR_PORTABILITY_SUBSET_EXTENSION_NAME)) {
                // Vulkan requires enabling it wherever it's offered, as MoltenVK does.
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
            VkDeviceCreateInfo info =
                    VkDeviceCreateInfo.calloc(stack)
                            .sType$Default()
                            .pNext(v13.address())
                            .pQueueCreateInfos(queues)
                            .ppEnabledExtensionNames(strings(stack, extensions));
            PointerBuffer pointer = stack.mallocPointer(1);
            check(vkCreateDevice(physical, info, null, pointer), "vkCreateDevice");
            return new VkDevice(pointer.get(0), physical, info, VK_API_VERSION_1_3);
        }
    }

    private static String name(VkPhysicalDevice device) {
        try (MemoryStack stack = stackPush()) {
            VkPhysicalDeviceProperties properties = VkPhysicalDeviceProperties.malloc(stack);
            vkGetPhysicalDeviceProperties(device, properties);
            return properties.deviceNameString();
        }
    }

    private static String describe(VkPhysicalDevice device) {
        try (MemoryStack stack = stackPush()) {
            VkPhysicalDeviceDriverProperties driver =
                    VkPhysicalDeviceDriverProperties.calloc(stack).sType$Default();
            VkPhysicalDeviceProperties2 properties =
                    VkPhysicalDeviceProperties2.calloc(stack)
                            .sType$Default()
                            .pNext(driver.address());
            vkGetPhysicalDeviceProperties2(device, properties);
            return properties.properties().deviceNameString()
                    + " ("
                    + driver.driverNameString()
                    + " "
                    + driver.driverInfoString()
                    + ")";
        }
    }
}
