package io.github.mmolokii.strata.world.save;

import java.io.IOException;
import java.nio.file.Path;

/** A world file that can't be used. The message is meant for the player. */
public final class WorldFileException extends IOException {

    private static final long serialVersionUID = 1L;

    WorldFileException(Path file, String problem) {
        super("Can't open the world in " + file + ": " + problem + " The file was not changed.");
    }
}
