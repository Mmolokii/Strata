package io.github.mmolokii.strata.world.save;

import io.github.mmolokii.strata.world.gen.WorldParameters;
import java.time.Instant;
import java.time.temporal.ChronoUnit;

/**
 * Everything that defines a world: the same seed, generator version and parameters always give the
 * same one (ADR 0005).
 *
 * @param generatorVersion the {@code StrataVersion.GENERATOR_VERSION} that made it
 * @param createdAt for showing to the player, to the second; never affects the world
 */
public record WorldMetadata(
        long seed, int generatorVersion, WorldParameters parameters, Instant createdAt) {

    /** Drops the fraction of a second. */
    public WorldMetadata {
        createdAt = createdAt.truncatedTo(ChronoUnit.SECONDS);
    }
}
