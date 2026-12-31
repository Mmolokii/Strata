package io.github.mmolokii.strata.core.coord;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class LocalIndexTest {

    /** Walks a whole chunk, which also pins the order: x fastest, then z, then y. */
    @Test
    void countsThroughTheChunkWithoutGapsAndRoundTrips() {
        int expected = 0;
        for (int y = 0; y < ChunkPos.SIZE; y++) {
            for (int z = 0; z < ChunkPos.SIZE; z++) {
                for (int x = 0; x < ChunkPos.SIZE; x++) {
                    int index = LocalIndex.of(x, y, z);
                    assertEquals(expected++, index);
                    assertEquals(x, LocalIndex.x(index));
                    assertEquals(y, LocalIndex.y(index));
                    assertEquals(z, LocalIndex.z(index));
                }
            }
        }
        assertEquals(ChunkPos.VOLUME, expected);
    }

    @ParameterizedTest
    @ValueSource(ints = {Integer.MIN_VALUE, -1, 32, Integer.MAX_VALUE})
    void refusesCoordinatesOutsideTheChunk(int outside) {
        assertThrows(IllegalArgumentException.class, () -> LocalIndex.of(outside, 0, 0));
        assertThrows(IllegalArgumentException.class, () -> LocalIndex.of(0, outside, 0));
        assertThrows(IllegalArgumentException.class, () -> LocalIndex.of(0, 0, outside));
    }
}
