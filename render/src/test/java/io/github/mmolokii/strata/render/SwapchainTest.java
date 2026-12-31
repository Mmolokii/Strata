package io.github.mmolokii.strata.render;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class SwapchainTest {

    @Test
    void usesTheSurfaceSizeWhenItHasOne() {
        assertEquals(800, Swapchain.extent(800, 640, 1, 4096));
        assertEquals(0, Swapchain.extent(0, 640, 1, 4096), "a minimised window on Windows");
    }

    @Test
    void usesTheWindowSizeWithinLimitsWhenTheSurfaceLeavesItOpen() {
        assertEquals(640, Swapchain.extent(Swapchain.ANY_EXTENT, 640, 1, 4096));
        assertEquals(1, Swapchain.extent(Swapchain.ANY_EXTENT, 0, 1, 4096));
        assertEquals(4096, Swapchain.extent(Swapchain.ANY_EXTENT, 9999, 1, 4096));
    }

    @Test
    void asksForOneImageMoreThanTheMinimumUpToTheMaximum() {
        assertEquals(3, Swapchain.imageCount(2, 0), "0 means no maximum");
        assertEquals(3, Swapchain.imageCount(2, 8));
        assertEquals(2, Swapchain.imageCount(2, 2));
    }
}
