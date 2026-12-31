package io.github.mmolokii.strata.render;

import static org.lwjgl.system.MemoryStack.stackPush;
import static org.lwjgl.vulkan.VK10.*;

import java.nio.IntBuffer;
import java.nio.LongBuffer;
import java.util.Collection;
import java.util.Deque;
import java.util.Set;
import java.util.TreeSet;
import org.lwjgl.PointerBuffer;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.vulkan.VkDevice;
import org.lwjgl.vulkan.VkExtensionProperties;
import org.lwjgl.vulkan.VkPhysicalDevice;
import org.lwjgl.vulkan.VkSemaphoreCreateInfo;

/** Small helpers shared by the Vulkan classes. */
final class VulkanSupport {

    private VulkanSupport() {}

    static void check(int result, String what) {
        if (result != VK_SUCCESS) {
            throw new IllegalStateException(what + " failed: VkResult " + result);
        }
    }

    /** Runs and removes every action, last added first. */
    static void runAll(Deque<Runnable> cleanup) {
        while (!cleanup.isEmpty()) {
            cleanup.pop().run();
        }
    }

    static PointerBuffer strings(MemoryStack stack, Collection<String> values) {
        PointerBuffer buffer = stack.mallocPointer(values.size());
        values.forEach(v -> buffer.put(stack.UTF8(v)));
        return buffer.flip();
    }

    static long createSemaphore(MemoryStack stack, VkDevice device) {
        LongBuffer handle = stack.mallocLong(1);
        VkSemaphoreCreateInfo info = VkSemaphoreCreateInfo.calloc(stack).sType$Default();
        check(vkCreateSemaphore(device, info, null, handle), "vkCreateSemaphore");
        return handle.get(0);
    }

    static Set<String> deviceExtensions(VkPhysicalDevice device) {
        try (MemoryStack stack = stackPush()) {
            IntBuffer count = stack.mallocInt(1);
            check(
                    vkEnumerateDeviceExtensionProperties(device, (String) null, count, null),
                    "vkEnumerateDeviceExtensionProperties");
            // On the heap: drivers list hundreds of extensions, more than the stack holds.
            try (VkExtensionProperties.Buffer extensions =
                    VkExtensionProperties.malloc(count.get(0))) {
                check(
                        vkEnumerateDeviceExtensionProperties(
                                device, (String) null, count, extensions),
                        "vkEnumerateDeviceExtensionProperties");
                Set<String> names = new TreeSet<>();
                extensions.forEach(e -> names.add(e.extensionNameString()));
                return names;
            }
        }
    }
}
