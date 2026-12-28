package io.github.mmolokii.strata.render.golden;

import java.awt.image.BufferedImage;
import java.util.List;

/** A rendered image, where it was rendered, and what the validation layer said about it. */
record Frame(BufferedImage image, Driver driver, List<String> validationMessages) {

    /**
     * The Vulkan driver that rendered a frame.
     *
     * @param reference whether this is lavapipe, the only driver golden images are approved on
     */
    record Driver(String device, String version, boolean reference) {

        /** The text stored next to a golden image. */
        String describe() {
            return "device: " + device + "\ndriver: " + version + "\n";
        }
    }
}
