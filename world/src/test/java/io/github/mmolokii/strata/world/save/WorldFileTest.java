package io.github.mmolokii.strata.world.save;

import static java.nio.charset.StandardCharsets.UTF_8;
import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.mmolokii.strata.core.StrataVersion;
import io.github.mmolokii.strata.world.gen.WorldParameters;
import java.io.IOException;
import java.nio.file.FileAlreadyExistsException;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class WorldFileTest {

    private static final WorldMetadata WORLD =
            new WorldMetadata(
                    -42,
                    StrataVersion.GENERATOR_VERSION,
                    new WorldParameters(80),
                    Instant.parse("2027-01-02T10:20:30.987Z"));

    @TempDir Path folder;
    private Path file;

    @BeforeEach
    void setUp() {
        file = folder.resolve("world.strata");
    }

    /** Puts {@code lines} in the file, with a correct checksum. */
    private void write(String lines) throws IOException {
        Files.writeString(file, lines + "checksum=" + WorldFile.checksum(lines) + "\n");
    }

    /** Reading must fail, say why, name the file and leave it alone. */
    private void assertRefused(String reason) throws IOException {
        byte[] before = Files.readAllBytes(file);
        WorldFileException e = assertThrows(WorldFileException.class, () -> WorldFile.read(file));
        String message = String.valueOf(e.getMessage());
        assertTrue(message.contains(reason), message);
        assertTrue(message.contains(file.toString()), message);
        assertArrayEquals(before, Files.readAllBytes(file));
    }

    @ParameterizedTest
    @ValueSource(longs = {0, 1, -1, Long.MIN_VALUE, Long.MAX_VALUE})
    void readsBackWhatItWrote(long seed) throws IOException {
        for (int relief : new int[] {0, WorldParameters.MAX_RELIEF}) {
            WorldMetadata world =
                    new WorldMetadata(
                            seed,
                            StrataVersion.GENERATOR_VERSION,
                            new WorldParameters(relief),
                            WORLD.createdAt());
            WorldFile.create(file, world);
            assertEquals(world, WorldFile.read(file));
            Files.delete(file);
        }
    }

    /** Worlds already saved look like this. If it fails, they can't be opened: bump the format. */
    @Test
    void theFormatIsFixed() throws IOException {
        WorldFile.create(file, WORLD);
        String lines =
                """
                strata-world 1
                seed=-42
                generatorVersion=%d
                relief=80
                createdAt=2027-01-02T10:20:30Z
                """
                        .formatted(StrataVersion.GENERATOR_VERSION);
        assertEquals(
                lines + "checksum=" + WorldFile.checksum(lines) + "\n", Files.readString(file));
        // The standard check value for CRC-32.
        assertEquals("cbf43926", WorldFile.checksum("123456789"));
    }

    @Test
    void neverReplacesAFileEvenABrokenOne() throws IOException {
        Files.writeString(file, "broken");
        assertThrows(FileAlreadyExistsException.class, () -> WorldFile.create(file, WORLD));
        assertEquals("broken", Files.readString(file));
    }

    @Test
    void leavesNothingElseBehind() throws IOException {
        WorldFile.create(file, WORLD);
        try (var files = Files.list(folder)) {
            assertEquals(List.of(file), files.toList());
        }
    }

    @Test
    void everyDamagedByteIsNoticed() throws IOException {
        WorldFile.create(file, WORLD);
        byte[] good = Files.readAllBytes(file);
        for (int i = 0; i < good.length; i++) {
            for (int bit = 0; bit < 8; bit++) {
                byte[] bad = good.clone();
                bad[i] ^= (byte) (1 << bit);
                Files.write(file, bad);
                assertThrows(WorldFileException.class, () -> WorldFile.read(file));
            }
        }
    }

    @Test
    void everyCutOffFileIsNoticed() throws IOException {
        WorldFile.create(file, WORLD);
        String good = Files.readString(file, UTF_8);
        for (int length = 0; length < good.length(); length++) {
            Files.writeString(file, good.substring(0, length));
            assertRefused("damaged");
        }
        Files.writeString(file, good + "\n");
        assertRefused("damaged");
    }

    @Test
    void anotherFileFormatIsRefused() throws IOException {
        Files.writeString(file, "strata-world 2\nanything at all");
        assertRefused("it uses file format 2, and this Strata reads only format 1");
    }

    @ParameterizedTest
    @ValueSource(ints = {-1, 1})
    void anotherGeneratorVersionIsRefused(int difference) throws IOException {
        int version = StrataVersion.GENERATOR_VERSION + difference;
        WorldFile.create(
                file, new WorldMetadata(1, version, WORLD.parameters(), WORLD.createdAt()));
        assertRefused("world generator " + version + " made it");
    }

    @ParameterizedTest
    @ValueSource(
            strings = {
                "seed=9223372036854775808\ngeneratorVersion=1\nrelief=1\ncreatedAt=2027-01-02T10:20:30Z",
                "seed=1\ngeneratorVersion=99999999999\nrelief=1\ncreatedAt=2027-01-02T10:20:30Z",
                "seed=1\ngeneratorVersion=1\nrelief=1025\ncreatedAt=2027-01-02T10:20:30Z",
                "seed=1\ngeneratorVersion=1\nrelief=1\ncreatedAt=yesterday",
            })
    void impossibleValuesAreRefused(String values) throws IOException {
        write("strata-world 1\n" + values + "\n");
        assertRefused("isn't allowed");
    }

    @Test
    void aMissingFileIsNotCalledDamaged() {
        assertThrows(NoSuchFileException.class, () -> WorldFile.read(file));
    }
}
