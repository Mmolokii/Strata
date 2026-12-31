package io.github.mmolokii.strata.core.coord;

import static io.github.mmolokii.strata.core.coord.Positions.forAllBlocks;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

class BlockPosTest {

    @Test
    void chunkAndLocalIndexLeadBackToTheBlock() {
        forAllBlocks((x, y, z) -> {
            BlockPos block = new BlockPos(x, y, z);
            assertEquals(block, block.chunk().block(block.localIndex()));
        });
    }

    @Test
    void chunkAndLocalCoordinatesAreFloorDivisionAndRemainder() {
        forAllBlocks((x, y, z) -> {
            BlockPos block = new BlockPos(x, y, z);
            assertEquals(
                    new ChunkPos(Math.floorDiv(x, 32), Math.floorDiv(y, 32), Math.floorDiv(z, 32)),
                    block.chunk());
            int index = block.localIndex();
            assertEquals(Math.floorMod(x, 32), LocalIndex.x(index));
            assertEquals(Math.floorMod(y, 32), LocalIndex.y(index));
            assertEquals(Math.floorMod(z, 32), LocalIndex.z(index));
        });
    }

    @Test
    void packingRoundTrips() {
        forAllBlocks((x, y, z) -> {
            BlockPos block = new BlockPos(x, y, z);
            long packed = block.pack();
            assertEquals(packed, BlockPos.pack(x, y, z));
            assertEquals(block, BlockPos.unpack(packed));
            assertEquals(x, BlockPos.unpackX(packed));
            assertEquals(y, BlockPos.unpackY(packed));
            assertEquals(z, BlockPos.unpackZ(packed));
        });
    }

    /** Saved worlds and messages may store packed positions, so the layout must not drift. */
    @ParameterizedTest
    @CsvSource({
        "0, 0, 0, 0",
        "0, 0, 1, 1",
        "0, 1, 0, 200000",
        "1, 0, 0, 40000000000",
        "-1, -1, -1, 7fffffffffffffff",
        "-1048576, 0, 1048575, 40000000000fffff"
    })
    void packedLayoutIsFixed(int x, int y, int z, String hex) {
        assertEquals(Long.parseUnsignedLong(hex, 16), BlockPos.pack(x, y, z));
    }

    @ParameterizedTest
    @ValueSource(ints = {Integer.MIN_VALUE, BlockPos.MIN - 1, BlockPos.MAX + 1, Integer.MAX_VALUE})
    void refusesCoordinatesOutsideTheWorld(int outside) {
        assertThrows(IllegalArgumentException.class, () -> new BlockPos(outside, 0, 0));
        assertThrows(IllegalArgumentException.class, () -> new BlockPos(0, outside, 0));
        assertThrows(IllegalArgumentException.class, () -> new BlockPos(0, 0, outside));
        assertThrows(IllegalArgumentException.class, () -> BlockPos.pack(outside, 0, 0));
    }
}
