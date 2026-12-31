package io.github.mmolokii.strata.core.coord;

import static io.github.mmolokii.strata.core.coord.Positions.forAllChunks;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

class ChunkPosTest {

    @ParameterizedTest
    @CsvSource({
        "0, 0",
        "31, 0",
        "32, 1",
        "-1, -1",
        "-32, -1",
        "-33, -2",
        "-1048576, -32768",
        "1048575, 32767"
    })
    void roundsBlockCoordinatesDown(int block, int chunk) {
        assertEquals(chunk, ChunkPos.fromBlock(block));
    }

    @Test
    void firstAndLastBlocksBelongToTheChunk() {
        forAllChunks((x, y, z) -> {
            ChunkPos chunk = new ChunkPos(x, y, z);
            assertEquals(new BlockPos(x * 32, y * 32, z * 32), chunk.block(0));
            assertEquals(chunk, chunk.block(0).chunk());
            assertEquals(chunk, chunk.block(ChunkPos.VOLUME - 1).chunk());
        });
    }

    @Test
    void packingRoundTrips() {
        forAllChunks((x, y, z) -> {
            ChunkPos chunk = new ChunkPos(x, y, z);
            long packed = chunk.pack();
            assertEquals(packed, ChunkPos.pack(x, y, z));
            assertEquals(chunk, ChunkPos.unpack(packed));
            assertEquals(x, ChunkPos.unpackX(packed));
            assertEquals(y, ChunkPos.unpackY(packed));
            assertEquals(z, ChunkPos.unpackZ(packed));
        });
    }

    @ParameterizedTest
    @ValueSource(ints = {Integer.MIN_VALUE, ChunkPos.MIN - 1, ChunkPos.MAX + 1, Integer.MAX_VALUE})
    void refusesCoordinatesOutsideTheWorld(int outside) {
        assertThrows(IllegalArgumentException.class, () -> new ChunkPos(outside, 0, 0));
        assertThrows(IllegalArgumentException.class, () -> new ChunkPos(0, outside, 0));
        assertThrows(IllegalArgumentException.class, () -> new ChunkPos(0, 0, outside));
        assertThrows(IllegalArgumentException.class, () -> ChunkPos.pack(outside, 0, 0));
    }

    @ParameterizedTest
    @ValueSource(ints = {-1, ChunkPos.VOLUME})
    void refusesLocalIndexesOutsideTheChunk(int index) {
        ChunkPos chunk = new ChunkPos(0, 0, 0);
        assertThrows(IllegalArgumentException.class, () -> chunk.block(index));
    }
}
