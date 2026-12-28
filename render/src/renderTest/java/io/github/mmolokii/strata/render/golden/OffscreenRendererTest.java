package io.github.mmolokii.strata.render.golden;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.lwjgl.system.MemoryStack.stackPush;
import static org.lwjgl.vulkan.VK10.*;

import java.nio.LongBuffer;
import java.util.List;
import java.util.function.Consumer;
import org.junit.jupiter.api.Test;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.vulkan.VkCommandBuffer;
import org.lwjgl.vulkan.VkDevice;
import org.lwjgl.vulkan.VkPipelineLayoutCreateInfo;
import org.lwjgl.vulkan.VkRect2D;

/** The harness must notice invalid Vulkan calls, or a green golden test means less than it says. */
class OffscreenRendererTest {

    @Test
    void clearedFrameIsOpaqueBlackAtTheSceneSize() {
        try (OffscreenRenderer renderer = new OffscreenRenderer()) {
            Frame frame = renderer.render(scene(device -> {}, commands -> {}));
            assertEquals(List.of(), frame.validationMessages());
            assertEquals(40, frame.image().getWidth());
            assertEquals(20, frame.image().getHeight());
            assertEquals(0xFF000000, frame.image().getRGB(39, 19));
        }
    }

    @Test
    void invalidCommandIsReportedWithItsFrameOnly() {
        try (OffscreenRenderer renderer = new OffscreenRenderer()) {
            Frame bad =
                    renderer.render(scene(device -> {}, OffscreenRendererTest::setNegativeScissor));
            assertTrue(
                    bad.validationMessages().stream()
                            .anyMatch(m -> m.contains("VUID-vkCmdSetScissor-x-00595")),
                    () -> "validation said: " + bad.validationMessages());
            Frame good = renderer.render(scene(device -> {}, commands -> {}));
            assertEquals(List.of(), good.validationMessages());
        }
    }

    @Test
    void leakedObjectIsReportedAtShutdown() {
        try (OffscreenRenderer renderer = new OffscreenRenderer()) {
            Frame frame = renderer.render(scene(OffscreenRendererTest::leakLayout, commands -> {}));
            assertEquals(List.of(), frame.validationMessages());
            assertTrue(
                    renderer.shutDown().stream().anyMatch(m -> m.contains("VkPipelineLayout")),
                    "a leaked pipeline layout should be reported");
        }
    }

    private static void setNegativeScissor(VkCommandBuffer commands) {
        try (MemoryStack stack = stackPush()) {
            VkRect2D.Buffer scissor = VkRect2D.calloc(1, stack);
            scissor.get(0).offset().set(-1, 0);
            scissor.get(0).extent().set(1, 1);
            vkCmdSetScissor(commands, 0, scissor);
        }
    }

    private static void leakLayout(VkDevice device) {
        try (MemoryStack stack = stackPush()) {
            LongBuffer handle = stack.mallocLong(1);
            OffscreenRenderer.check(
                    vkCreatePipelineLayout(
                            device,
                            VkPipelineLayoutCreateInfo.calloc(stack).sType$Default(),
                            null,
                            handle),
                    "vkCreatePipelineLayout");
        }
    }

    private static Scene scene(Consumer<VkDevice> create, Consumer<VkCommandBuffer> record) {
        return new Scene() {
            @Override
            public String name() {
                return "test";
            }

            @Override
            public int width() {
                return 40;
            }

            @Override
            public int height() {
                return 20;
            }

            @Override
            public Drawing create(VkDevice device, int colorFormat) {
                create.accept(device);
                return new Drawing() {
                    @Override
                    public void record(VkCommandBuffer commands) {
                        record.accept(commands);
                    }

                    @Override
                    public void close() {}
                };
            }
        };
    }
}
