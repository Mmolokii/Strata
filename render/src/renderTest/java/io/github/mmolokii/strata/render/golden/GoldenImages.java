package io.github.mmolokii.strata.render.golden;

import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import javax.imageio.ImageIO;

/**
 * Compares frames with approved images, or approves them on request.
 *
 * <p>Each golden image {@code <name>.png} has a {@code <name>.txt} naming the driver it was
 * approved on, so a mismatch after a driver update is easy to recognise.
 */
final class GoldenImages {

    private final Path goldenDir;
    private final Path outputDir;
    private final Set<String> approving;

    /**
     * @param outputDir gets {@code <name>/actual.png}, plus {@code expected.png} and {@code
     *     diff.png} when the images differ
     * @param approving names of the scenes whose golden image should be replaced
     */
    GoldenImages(Path goldenDir, Path outputDir, Set<String> approving) {
        this.goldenDir = goldenDir;
        this.outputDir = outputDir;
        this.approving = Set.copyOf(approving);
    }

    /**
     * Fails unless the frame is free of validation messages and matches its golden image.
     *
     * @return one line for the log
     */
    String verify(String name, Frame frame) throws IOException {
        Path golden = goldenDir.resolve(name + ".png");
        Path output = outputDir.resolve(name);
        Files.createDirectories(output);
        for (String stale : List.of("actual.png", "expected.png", "diff.png")) {
            Files.deleteIfExists(output.resolve(stale));
        }
        write(frame.image(), output.resolve("actual.png"));

        String summary = "";
        List<String> problems = new ArrayList<>();
        if (!frame.validationMessages().isEmpty()) {
            problems.add(
                    "Vulkan validation reported:\n  "
                            + String.join("\n  ", frame.validationMessages()));
        }
        boolean approve = approving.contains(name);
        if (Files.exists(golden)) {
            BufferedImage expected = read(golden);
            ImageComparison comparison = ImageComparison.of(expected, frame.image());
            summary = name + ": " + comparison.summary();
            if (!comparison.matches()) {
                write(expected, output.resolve("expected.png"));
                write(comparison.diff(), output.resolve("diff.png"));
                if (!approve) {
                    problems.add(mismatch(name, frame, comparison, output));
                }
            }
        } else if (!approve) {
            problems.add(
                    "there is no golden image "
                            + golden
                            + ". Look at "
                            + output.resolve("actual.png")
                            + ", then approve it with: "
                            + approveCommand(name));
        }
        if (approve && !frame.driver().reference()) {
            problems.add(
                    "golden images are approved on lavapipe only (ADR 0015), not on "
                            + frame.driver().version());
        }
        if (!problems.isEmpty()) {
            throw new AssertionError(name + ": " + String.join("\n", problems));
        }
        if (approve) {
            Files.createDirectories(goldenDir);
            write(frame.image(), golden);
            Files.writeString(driverFile(name), frame.driver().describe());
            return name + ": approved " + golden + ". Look at it before committing.";
        }
        return summary;
    }

    /** Names of the golden images on disk. */
    Set<String> names() throws IOException {
        Set<String> names = new TreeSet<>();
        try (DirectoryStream<Path> files = Files.newDirectoryStream(goldenDir, "*.{png,txt}")) {
            for (Path file : files) {
                names.add(file.getFileName().toString().replaceFirst("\\.(png|txt)$", ""));
            }
        }
        return names;
    }

    private String mismatch(String name, Frame frame, ImageComparison comparison, Path output)
            throws IOException {
        Path driverFile = driverFile(name);
        String approvedOn =
                Files.exists(driverFile) ? Files.readString(driverFile).strip() : "unknown driver";
        return comparison.summary()
                + "\nexpected.png, actual.png and diff.png are in "
                + output
                + "\napproved on:\n"
                + approvedOn.indent(2)
                + "rendered on:\n"
                + frame.driver().describe().indent(2)
                + "If the change is intended, approve it with: "
                + approveCommand(name);
    }

    private static String approveCommand(String name) {
        return "./gradlew renderTest -Pgolden.approve=" + name;
    }

    private Path driverFile(String name) {
        return goldenDir.resolve(name + ".txt");
    }

    private static BufferedImage read(Path file) throws IOException {
        BufferedImage image = ImageIO.read(file.toFile());
        if (image == null) {
            throw new IOException(file + " is not an image");
        }
        return image;
    }

    private static void write(BufferedImage image, Path file) throws IOException {
        if (!ImageIO.write(image, "png", file.toFile())) {
            throw new IOException("no PNG writer for " + file);
        }
    }
}
