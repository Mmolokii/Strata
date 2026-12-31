package io.github.mmolokii.strata.render;

import static io.github.mmolokii.strata.render.VulkanSupport.check;
import static io.github.mmolokii.strata.render.VulkanSupport.runAll;
import static io.github.mmolokii.strata.render.VulkanSupport.strings;
import static org.lwjgl.system.MemoryStack.stackPush;
import static org.lwjgl.vulkan.EXTDebugUtils.*;
import static org.lwjgl.vulkan.KHRPortabilityEnumeration.VK_INSTANCE_CREATE_ENUMERATE_PORTABILITY_BIT_KHR;
import static org.lwjgl.vulkan.KHRPortabilityEnumeration.VK_KHR_PORTABILITY_ENUMERATION_EXTENSION_NAME;
import static org.lwjgl.vulkan.VK10.*;
import static org.lwjgl.vulkan.VK13.VK_API_VERSION_1_3;

import java.nio.IntBuffer;
import java.nio.LongBuffer;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Set;
import java.util.TreeSet;
import java.util.concurrent.atomic.AtomicInteger;
import org.lwjgl.PointerBuffer;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.vulkan.*;

/**
 * The Vulkan instance, with the Khronos validation layer when asked for and installed. Validation
 * errors and warnings go to stderr as they happen and are counted.
 */
final class VulkanInstance implements AutoCloseable {

    private static final String VALIDATION_LAYER = "VK_LAYER_KHRONOS_validation";

    private final Deque<Runnable> cleanup = new ArrayDeque<>();
    private final AtomicInteger validationProblems = new AtomicInteger();
    private final boolean validating;
    private final VkInstance handle;

    VulkanInstance(PointerBuffer surfaceExtensions, boolean wantValidation) {
        validating = wantValidation && layers().contains(VALIDATION_LAYER);
        if (wantValidation && !validating) {
            System.err.println(
                    "WARNING: " + VALIDATION_LAYER + " isn't installed; Vulkan use is unchecked");
        }
        boolean started = false;
        try {
            handle = create(surfaceExtensions);
            started = true;
        } finally {
            if (!started) {
                runAll(cleanup);
            }
        }
    }

    VkInstance handle() {
        return handle;
    }

    /** Whether the validation layer is checking this instance. */
    boolean validating() {
        return validating;
    }

    /** Errors and warnings so far. Complete only after {@link #close}, which reports leaks. */
    int validationProblems() {
        return validationProblems.get();
    }

    @Override
    public void close() {
        runAll(cleanup);
    }

    private VkInstance create(PointerBuffer surfaceExtensions) {
        try (MemoryStack stack = stackPush()) {
            Set<String> extensions = new TreeSet<>();
            for (int i = 0; i < surfaceExtensions.remaining(); i++) {
                extensions.add(surfaceExtensions.getStringASCII(i));
            }
            int flags = 0;
            if (extensions().contains(VK_KHR_PORTABILITY_ENUMERATION_EXTENSION_NAME)) {
                // Without this the loader hides macOS's drivers (ADR 0007).
                extensions.add(VK_KHR_PORTABILITY_ENUMERATION_EXTENSION_NAME);
                flags |= VK_INSTANCE_CREATE_ENUMERATE_PORTABILITY_BIT_KHR;
            }
            VkInstanceCreateInfo info =
                    VkInstanceCreateInfo.calloc(stack)
                            .sType$Default()
                            .flags(flags)
                            .pApplicationInfo(
                                    VkApplicationInfo.calloc(stack)
                                            .sType$Default()
                                            .pApplicationName(stack.UTF8("Strata"))
                                            .pEngineName(stack.UTF8("Strata"))
                                            .apiVersion(VK_API_VERSION_1_3));
            if (!validating) {
                return create(stack, info.ppEnabledExtensionNames(strings(stack, extensions)));
            }

            extensions.add(VK_EXT_DEBUG_UTILS_EXTENSION_NAME);
            VkDebugUtilsMessengerCreateInfoEXT messenger = messengerInfo(stack);
            info.ppEnabledExtensionNames(strings(stack, extensions))
                    .ppEnabledLayerNames(strings(stack, Set.of(VALIDATION_LAYER)))
                    // Also covers creating and destroying the instance itself.
                    .pNext(messenger.address());
            VkInstance instance = create(stack, info);
            LongBuffer pointer = stack.mallocLong(1);
            check(
                    vkCreateDebugUtilsMessengerEXT(instance, messenger, null, pointer),
                    "vkCreateDebugUtilsMessengerEXT");
            long messengerHandle = pointer.get(0);
            cleanup.push(() -> vkDestroyDebugUtilsMessengerEXT(instance, messengerHandle, null));
            return instance;
        }
    }

    private VkInstance create(MemoryStack stack, VkInstanceCreateInfo info) {
        PointerBuffer pointer = stack.mallocPointer(1);
        check(vkCreateInstance(info, null, pointer), "vkCreateInstance");
        VkInstance instance = new VkInstance(pointer.get(0), info);
        cleanup.push(() -> vkDestroyInstance(instance, null));
        return instance;
    }

    private VkDebugUtilsMessengerCreateInfoEXT messengerInfo(MemoryStack stack) {
        VkDebugUtilsMessengerCallbackEXT callback =
                VkDebugUtilsMessengerCallbackEXT.create((severity, types, data, user) -> {
                    validationProblems.incrementAndGet();
                    System.err.println(
                            "[vulkan] "
                                    + VkDebugUtilsMessengerCallbackDataEXT.create(data)
                                            .pMessageString());
                    return VK_FALSE;
                });
        cleanup.push(callback::free);
        return VkDebugUtilsMessengerCreateInfoEXT.calloc(stack)
                .sType$Default()
                .messageSeverity(
                        VK_DEBUG_UTILS_MESSAGE_SEVERITY_WARNING_BIT_EXT
                                | VK_DEBUG_UTILS_MESSAGE_SEVERITY_ERROR_BIT_EXT)
                .messageType(
                        VK_DEBUG_UTILS_MESSAGE_TYPE_GENERAL_BIT_EXT
                                | VK_DEBUG_UTILS_MESSAGE_TYPE_VALIDATION_BIT_EXT
                                | VK_DEBUG_UTILS_MESSAGE_TYPE_PERFORMANCE_BIT_EXT)
                .pfnUserCallback(callback);
    }

    private static Set<String> layers() {
        try (MemoryStack stack = stackPush()) {
            IntBuffer count = stack.mallocInt(1);
            check(vkEnumerateInstanceLayerProperties(count, null), "enumerate instance layers");
            try (VkLayerProperties.Buffer layers = VkLayerProperties.malloc(count.get(0))) {
                check(
                        vkEnumerateInstanceLayerProperties(count, layers),
                        "enumerate instance layers");
                Set<String> names = new TreeSet<>();
                layers.forEach(l -> names.add(l.layerNameString()));
                return names;
            }
        }
    }

    private static Set<String> extensions() {
        try (MemoryStack stack = stackPush()) {
            IntBuffer count = stack.mallocInt(1);
            check(
                    vkEnumerateInstanceExtensionProperties((String) null, count, null),
                    "enumerate instance extensions");
            try (VkExtensionProperties.Buffer extensions =
                    VkExtensionProperties.malloc(count.get(0))) {
                check(
                        vkEnumerateInstanceExtensionProperties((String) null, count, extensions),
                        "enumerate instance extensions");
                Set<String> names = new TreeSet<>();
                extensions.forEach(e -> names.add(e.extensionNameString()));
                return names;
            }
        }
    }
}
