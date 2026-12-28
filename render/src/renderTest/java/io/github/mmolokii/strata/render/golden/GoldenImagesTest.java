package io.github.mmolokii.strata.render.golden;

import static io.github.mmolokii.strata.render.golden.ImageComparisonTest.filled;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class GoldenImagesTest {

    private static final int RED = 0xFFFF0000;
    private static final int BLUE = 0xFF0000FF;
    private static final Frame.Driver LAVAPIPE = new Frame.Driver("cpu", "Mesa 1", true);
    private static final Frame.Driver OTHER = new Frame.Driver("gpu", "Other 2", false);

    @TempDir Path temp;
    private Path golden = Path.of("");
    private Path output = Path.of("");

    @BeforeEach
    void approveRed() throws IOException {
        golden = temp.resolve("golden");
        output = temp.resolve("out");
        images("scene").verify("scene", frame(RED, LAVAPIPE));
    }

    private GoldenImages images(String... approving) {
        return new GoldenImages(golden, output, Set.of(approving));
    }

    private static Frame frame(int argb, Frame.Driver driver, String... messages) {
        return new Frame(filled(4, 4, argb), driver, List.of(messages));
    }

    private int goldenPixel() throws IOException {
        BufferedImage image = ImageIO.read(golden.resolve("scene.png").toFile());
        return image.getRGB(0, 0);
    }

    private boolean wrote(String name) {
        return Files.exists(output.resolve("scene").resolve(name));
    }

    @Test
    void approvingStoresTheImageAndItsDriver() throws IOException {
        assertEquals(RED, goldenPixel());
        assertEquals(
                "device: cpu\ndriver: Mesa 1\n", Files.readString(golden.resolve("scene.txt")));
        assertEquals(Set.of("scene"), images().names());
    }

    @Test
    void matchingFramePasses() throws IOException {
        images().verify("scene", frame(RED, OTHER));
        assertTrue(wrote("actual.png"));
        assertFalse(wrote("diff.png"));
    }

    @Test
    void mismatchWritesAllThreeImagesAndNamesBothDrivers() throws IOException {
        var error =
                assertThrows(
                        AssertionError.class, () -> images().verify("scene", frame(BLUE, OTHER)));
        String message = String.valueOf(error.getMessage());
        assertTrue(message.contains("16 pixels differ"), message);
        assertTrue(message.contains("Mesa 1") && message.contains("Other 2"), message);
        assertTrue(message.contains("-Pgolden.approve=scene"), message);
        assertTrue(wrote("expected.png") && wrote("actual.png") && wrote("diff.png"));
        assertEquals(RED, goldenPixel());

        images().verify("scene", frame(RED, LAVAPIPE));
        assertFalse(wrote("diff.png"), "a later pass removes the old failure's images");
    }

    @Test
    void validationMessageFailsAMatchingFrame() {
        var error =
                assertThrows(
                        AssertionError.class,
                        () -> images().verify("scene", frame(RED, LAVAPIPE, "VUID-example")));
        assertTrue(String.valueOf(error.getMessage()).contains("VUID-example"));
    }

    @Test
    void missingGoldenImageFails() {
        var error =
                assertThrows(
                        AssertionError.class, () -> images().verify("new", frame(RED, LAVAPIPE)));
        assertTrue(String.valueOf(error.getMessage()).contains("no golden image"));
    }

    @Test
    void approvingReplacesTheImageAndKeepsTheOldOneToCompare() throws IOException {
        images("scene").verify("scene", frame(BLUE, LAVAPIPE));
        assertEquals(BLUE, goldenPixel());
        assertTrue(wrote("expected.png") && wrote("diff.png"));
    }

    @Test
    void approvingTouchesOnlyTheNamedScene() {
        assertThrows(
                AssertionError.class, () -> images("other").verify("scene", frame(BLUE, LAVAPIPE)));
    }

    @Test
    void approvingNeedsLavapipeAndCleanValidation() throws IOException {
        assertThrows(
                AssertionError.class, () -> images("scene").verify("scene", frame(BLUE, OTHER)));
        assertThrows(
                AssertionError.class,
                () -> images("scene").verify("scene", frame(BLUE, LAVAPIPE, "VUID-example")));
        assertEquals(RED, goldenPixel());
    }
}
