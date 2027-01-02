package io.github.mmolokii.strata.world.gen;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class ApprovedWorldsTest {

    private static final List<String> OLD = List.of("seed 1 sha256 aa", "seed 2 sha256 bb");
    private static final List<String> NEW = List.of("seed 1 sha256 aa", "seed 2 sha256 cc");

    @TempDir Path folder;

    @Test
    void approvedWorldsPass() throws IOException {
        ApprovedWorlds approved = new ApprovedWorlds(folder, 3);
        approved.approve(OLD);
        approved.check(OLD);
        approved.approve(OLD);
    }

    @Test
    void aChangedWorldFailsAndSaysWhatToDo() throws IOException {
        ApprovedWorlds approved = new ApprovedWorlds(folder, 3);
        approved.approve(OLD);
        String message =
                String.valueOf(
                        assertThrows(AssertionError.class, () -> approved.check(NEW)).getMessage());
        for (String part :
                List.of(
                        "seed 2 sha256 bb",
                        "seed 2 sha256 cc",
                        "generator-3.txt",
                        "bump StrataVersion.GENERATOR_VERSION",
                        "-Pworlds.approve")) {
            assertTrue(message.contains(part), message);
        }
    }

    @Test
    void approvingNeverReplacesAVersionsWorlds() throws IOException {
        ApprovedWorlds approved = new ApprovedWorlds(folder, 3);
        approved.approve(OLD);
        assertThrows(AssertionError.class, () -> approved.approve(NEW));
        assertEquals(OLD, Files.readAllLines(approved.file()));

        ApprovedWorlds bumped = new ApprovedWorlds(folder, 4);
        bumped.approve(NEW);
        bumped.check(NEW);
        approved.check(OLD);
    }

    @Test
    void aVersionWithoutApprovedWorldsFails() {
        ApprovedWorlds approved = new ApprovedWorlds(folder, 3);
        AssertionError e = assertThrows(AssertionError.class, () -> approved.check(OLD));
        assertTrue(
                String.valueOf(e.getMessage()).contains("version 3 has no approved worlds"),
                e::toString);
        assertFalse(Files.exists(approved.file()));
    }
}
