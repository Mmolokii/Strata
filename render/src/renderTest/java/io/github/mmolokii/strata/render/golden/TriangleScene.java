package io.github.mmolokii.strata.render.golden;

import static io.github.mmolokii.strata.render.golden.OffscreenRenderer.check;
import static org.lwjgl.system.MemoryStack.stackPush;
import static org.lwjgl.vulkan.VK10.*;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.ByteBuffer;
import java.nio.LongBuffer;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.system.MemoryUtil;
import org.lwjgl.vulkan.*;

/** A colour-interpolated triangle: the smallest scene that exercises shaders and rasterisation. */
final class TriangleScene implements Scene {

    @Override
    public String name() {
        return "triangle";
    }

    @Override
    public Drawing create(VkDevice device, int colorFormat) {
        try (MemoryStack stack = stackPush()) {
            LongBuffer handle = stack.mallocLong(1);
            check(
                    vkCreatePipelineLayout(
                            device,
                            VkPipelineLayoutCreateInfo.calloc(stack).sType$Default(),
                            null,
                            handle),
                    "vkCreatePipelineLayout");
            long layout = handle.get(0);
            long vert = shaderModule(device, "/shaders/golden/triangle.vert.spv");
            long frag = shaderModule(device, "/shaders/golden/triangle.frag.spv");
            long pipeline = createPipeline(stack, device, colorFormat, layout, vert, frag);
            vkDestroyShaderModule(device, vert, null);
            vkDestroyShaderModule(device, frag, null);
            return new Drawing() {
                @Override
                public void record(VkCommandBuffer commands) {
                    vkCmdBindPipeline(commands, VK_PIPELINE_BIND_POINT_GRAPHICS, pipeline);
                    vkCmdDraw(commands, 3, 1, 0, 0);
                }

                @Override
                public void close() {
                    vkDestroyPipeline(device, pipeline, null);
                    vkDestroyPipelineLayout(device, layout, null);
                }
            };
        }
    }

    private static long createPipeline(
            MemoryStack stack,
            VkDevice device,
            int colorFormat,
            long layout,
            long vert,
            long frag) {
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
                        .pColorAttachmentFormats(stack.ints(colorFormat));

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
                                .scissorCount(1))
                .pDynamicState(
                        VkPipelineDynamicStateCreateInfo.calloc(stack)
                                .sType$Default()
                                .pDynamicStates(
                                        stack.ints(
                                                VK_DYNAMIC_STATE_VIEWPORT,
                                                VK_DYNAMIC_STATE_SCISSOR)))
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

    private static long shaderModule(VkDevice device, String resource) {
        byte[] code;
        try (InputStream in = TriangleScene.class.getResourceAsStream(resource)) {
            if (in == null) {
                throw new IllegalStateException(
                        resource + " is missing: :render:compileRenderTestShaders creates it");
            }
            code = in.readAllBytes();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        ByteBuffer spirv = MemoryUtil.memAlloc(code.length).put(code).flip();
        try (MemoryStack stack = stackPush()) {
            LongBuffer handle = stack.mallocLong(1);
            check(
                    vkCreateShaderModule(
                            device,
                            VkShaderModuleCreateInfo.calloc(stack).sType$Default().pCode(spirv),
                            null,
                            handle),
                    "vkCreateShaderModule " + resource);
            return handle.get(0);
        } finally {
            MemoryUtil.memFree(spirv);
        }
    }
}
