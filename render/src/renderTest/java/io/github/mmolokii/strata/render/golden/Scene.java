package io.github.mmolokii.strata.render.golden;

import org.lwjgl.vulkan.VkCommandBuffer;
import org.lwjgl.vulkan.VkDevice;

/** Something to draw and compare with an approved image. Register it in {@link GoldenSceneTest}. */
interface Scene {

    /** File name of the golden image, without its extension. */
    String name();

    /** Width of the image in pixels. */
    default int width() {
        return 256;
    }

    /** Height of the image in pixels. */
    default int height() {
        return 256;
    }

    /** Creates what the scene needs on the device. The harness closes it after the frame. */
    Drawing create(VkDevice device, int colorFormat);

    /** A scene's Vulkan objects. */
    interface Drawing extends AutoCloseable {

        /** Records draws. Rendering has begun, into one colour attachment cleared to black. */
        void record(VkCommandBuffer commands);

        /** Destroys everything the scene created; a leak is a validation error. */
        @Override
        void close();
    }
}
