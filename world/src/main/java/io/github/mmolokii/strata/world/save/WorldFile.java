package io.github.mmolokii.strata.world.save;

import static java.nio.charset.StandardCharsets.UTF_8;

import io.github.mmolokii.strata.core.StrataVersion;
import io.github.mmolokii.strata.world.gen.WorldParameters;
import java.io.IOException;
import java.nio.file.FileAlreadyExistsException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.DateTimeException;
import java.time.Instant;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.zip.CRC32;

/**
 * Writes and reads {@link WorldMetadata} as a few lines of text.
 *
 * <p>The first line names the format and its version, and must keep its shape in every version. The
 * last line is a checksum of the lines above, because one wrong digit in the seed would otherwise
 * quietly open a different world.
 */
public final class WorldFile {

    /** Version of the file's layout. Bump it when the lines change. */
    static final int FORMAT = 1;

    private static final Pattern FIRST_LINE = Pattern.compile("strata-world (\\d+)\n");

    private static final Pattern LAYOUT =
            Pattern.compile(
                    "(strata-world 1\n"
                            + "seed=(-?\\d+)\n"
                            + "generatorVersion=(\\d+)\n"
                            + "relief=(\\d+)\n"
                            + "createdAt=(\\S+)\n)"
                            + "checksum=([0-9a-f]{8})\n");

    private WorldFile() {}

    /**
     * Saves a new world's metadata. It never replaces a file, even a broken one.
     *
     * @throws FileAlreadyExistsException if the file exists
     */
    public static void create(Path file, WorldMetadata metadata) throws IOException {
        if (Files.exists(file)) {
            throw new FileAlreadyExistsException(file.toString());
        }
        // Written in full under another name first, so a crash can't leave half a world file.
        Path unfinished = Files.createTempFile(file.toAbsolutePath().getParent(), "world", ".tmp");
        try {
            Files.writeString(unfinished, format(metadata), StandardOpenOption.SYNC);
            Files.move(unfinished, file);
        } finally {
            Files.deleteIfExists(unfinished);
        }
    }

    /**
     * Reads a world's metadata.
     *
     * @throws WorldFileException if the file is damaged, or this Strata can't make the same world
     */
    public static WorldMetadata read(Path file) throws IOException {
        // Bytes that aren't text turn into other characters here, and then fail the checks below.
        String text = new String(Files.readAllBytes(file), UTF_8);

        Matcher firstLine = FIRST_LINE.matcher(text);
        if (!firstLine.lookingAt()) {
            throw new WorldFileException(file, "it's damaged, or isn't a Strata world.");
        }
        if (!firstLine.group(1).equals(String.valueOf(FORMAT))) {
            throw new WorldFileException(
                    file,
                    "it uses file format "
                            + firstLine.group(1)
                            + ", and this Strata reads only format "
                            + FORMAT
                            + ". Use the Strata version that made it.");
        }
        WorldMetadata metadata = parse(file, text);
        if (metadata.generatorVersion() != StrataVersion.GENERATOR_VERSION) {
            throw new WorldFileException(
                    file,
                    "world generator "
                            + metadata.generatorVersion()
                            + " made it, and this Strata has generator "
                            + StrataVersion.GENERATOR_VERSION
                            + ", which would make a different world. Use the Strata version that"
                            + " made it.");
        }
        return metadata;
    }

    private static WorldMetadata parse(Path file, String text) throws WorldFileException {
        Matcher lines = LAYOUT.matcher(text);
        if (!lines.matches() || !lines.group(6).equals(checksum(lines.group(1)))) {
            throw new WorldFileException(file, "it's damaged.");
        }
        try {
            return new WorldMetadata(
                    Long.parseLong(lines.group(2)),
                    Integer.parseInt(lines.group(3)),
                    new WorldParameters(Integer.parseInt(lines.group(4))),
                    Instant.parse(lines.group(5)));
        } catch (IllegalArgumentException | DateTimeException e) {
            throw new WorldFileException(file, "it has a value that isn't allowed.");
        }
    }

    private static String format(WorldMetadata metadata) {
        String lines =
                "strata-world "
                        + FORMAT
                        + "\nseed="
                        + metadata.seed()
                        + "\ngeneratorVersion="
                        + metadata.generatorVersion()
                        + "\nrelief="
                        + metadata.parameters().relief()
                        + "\ncreatedAt="
                        + metadata.createdAt()
                        + "\n";
        return lines + "checksum=" + checksum(lines) + "\n";
    }

    static String checksum(String lines) {
        CRC32 crc = new CRC32();
        crc.update(lines.getBytes(UTF_8));
        return String.format("%08x", crc.getValue());
    }
}
