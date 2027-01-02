package io.github.mmolokii.strata.world.gen;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

/** The approved world hashes: one file for each generator version, never changed once merged. */
record ApprovedWorlds(Path folder, int generatorVersion) {

    private static final String APPROVE = "./gradlew :world:determinismTest -Pworlds.approve";

    Path file() {
        return folder.resolve("generator-" + generatorVersion + ".txt");
    }

    /**
     * Compares worlds with the approved ones.
     *
     * @throws AssertionError if any differ, saying what to do
     */
    void check(List<String> worlds) throws IOException {
        if (!Files.exists(file())) {
            throw new AssertionError(
                    "Generator version "
                            + generatorVersion
                            + " has no approved worlds. If you bumped the version on purpose, run "
                            + APPROVE);
        }
        List<String> approved = Files.readAllLines(file());
        if (!approved.equals(worlds)) {
            throw new AssertionError(
                    """
                    Seeds no longer give the same worlds.
                    Approved in %s:
                      %s
                    Now:
                      %s
                    If this fails on only some machines, generation isn't repeatable. Fix that first.
                    If you didn't mean to change any world, undo the change that did.
                    If you did, bump StrataVersion.GENERATOR_VERSION, run %s, and say why in the PR.
                    """
                            .formatted(
                                    file(),
                                    String.join("\n  ", approved),
                                    String.join("\n  ", worlds),
                                    APPROVE));
        }
    }

    /**
     * Saves the worlds of a new generator version.
     *
     * @throws AssertionError if this version already has different ones
     */
    void approve(List<String> worlds) throws IOException {
        if (Files.exists(file())) {
            check(worlds);
        } else {
            Files.write(file(), worlds);
        }
    }
}
