package io.github.brainage04.vein_miner.vein;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.brainage04.vein_miner.config.EnumAdjacencyMode;
import it.unimi.dsi.fastutil.longs.LongArrayFIFOQueue;
import it.unimi.dsi.fastutil.longs.LongArrayList;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.function.Predicate;
import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import net.jqwik.api.constraints.IntRange;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import org.junit.jupiter.api.Test;

class VeinSearchTest {
    /** Accepted blocks lie at most this many blocks from the origin on each axis. */
    private static final int REACH = 5;

    private static final VeinSearch.ILoadedChunks ALL_LOADED = (chunkX, chunkZ) -> true;

    @Property
    void neverReturnsMoreThanTheCapAllows(
            @ForAll @IntRange(min = -2, max = 200) final int maxBlocks,
            @ForAll final EnumAdjacencyMode adjacency,
            @ForAll final long seed,
            @ForAll @IntRange(min = 0, max = 100) final int density) {
        final BlockPos origin = new BlockPos(0, 64, 0);
        final LongArrayList vein =
                VeinSearch.connectedBlocks(
                        origin, maxBlocks, adjacency, ALL_LOADED, accepted(origin, seed, density));
        assertTrue(vein.size() <= Math.max(0, maxBlocks - 1), vein.size() + " for " + maxBlocks);
    }

    @Property
    void anOpenFieldFillsTheCapExactly(
            @ForAll @IntRange(min = 1, max = 600) final int maxBlocks,
            @ForAll final EnumAdjacencyMode adjacency) {
        final LongArrayList vein =
                VeinSearch.connectedBlocks(
                        new BlockPos(3, 70, -9), maxBlocks, adjacency, ALL_LOADED, pos -> true);
        assertEquals(maxBlocks - 1, vein.size());
    }

    @Property
    void neverOffersABlockOutsideALoadedArea(
            @ForAll @IntRange(min = -40, max = 40) final int originX,
            @ForAll @IntRange(min = -40, max = 40) final int originZ,
            @ForAll final EnumAdjacencyMode adjacency,
            @ForAll final long seed,
            @ForAll @IntRange(min = 30, max = 100) final int density,
            @ForAll final long chunkSeed,
            @ForAll @IntRange(min = 50, max = 100) final int loadedShare) {
        final BlockPos origin = new BlockPos(originX, 64, originZ);
        final VeinSearch.ILoadedChunks chunks = loadedChunks(chunkSeed, loadedShare);
        final Predicate<BlockPos> accepts = accepted(origin, seed, density);
        final List<BlockPos> offered = new ArrayList<>();
        final LongArrayList vein =
                VeinSearch.connectedBlocks(
                        origin,
                        10_000,
                        adjacency,
                        chunks,
                        pos -> {
                            offered.add(pos.immutable());
                            return accepts.test(pos);
                        });

        for (BlockPos pos : offered) {
            assertTrue(areaLoaded(chunks, pos), "offered " + pos + " outside a loaded area");
        }
        for (long packed : vein) {
            assertTrue(areaLoaded(chunks, BlockPos.of(packed)));
        }
    }

    @Property
    void offersEachBlockOnceAndNeverTheOrigin(
            @ForAll final EnumAdjacencyMode adjacency,
            @ForAll final long seed,
            @ForAll @IntRange(min = 0, max = 100) final int density,
            @ForAll @IntRange(min = 2, max = 400) final int maxBlocks) {
        final BlockPos origin = new BlockPos(-7, 12, 30);
        final Predicate<BlockPos> accepts = accepted(origin, seed, density);
        final LongOpenHashSet offered = new LongOpenHashSet();
        final LongArrayList vein =
                VeinSearch.connectedBlocks(
                        origin,
                        maxBlocks,
                        adjacency,
                        ALL_LOADED,
                        pos -> {
                            assertTrue(offered.add(pos.asLong()), pos + " offered twice");
                            return accepts.test(pos);
                        });

        assertFalse(offered.contains(origin.asLong()));
        assertEquals(vein.size(), new LongOpenHashSet(vein).size(), "a block came back twice");
    }

    @Property
    void eachBlockTouchesTheOriginOrAnEarlierBlock(
            @ForAll final EnumAdjacencyMode adjacency,
            @ForAll final long seed,
            @ForAll @IntRange(min = 20, max = 100) final int density,
            @ForAll @IntRange(min = 2, max = 400) final int maxBlocks) {
        final BlockPos origin = new BlockPos(0, 0, 0);
        final LongArrayList vein =
                VeinSearch.connectedBlocks(
                        origin, maxBlocks, adjacency, ALL_LOADED, accepted(origin, seed, density));

        final List<BlockPos> reached = new ArrayList<>(List.of(origin));
        for (long packed : vein) {
            final BlockPos pos = BlockPos.of(packed);
            assertTrue(
                    reached.stream().anyMatch(earlier -> adjacent(adjacency, earlier, pos)),
                    pos + " touches no earlier block");
            reached.add(pos);
        }
    }

    @Property
    void withRoomToSpareTheVeinIsTheWholeConnectedRegion(
            @ForAll @IntRange(min = -40, max = 40) final int originX,
            @ForAll @IntRange(min = -40, max = 40) final int originZ,
            @ForAll final EnumAdjacencyMode adjacency,
            @ForAll final long seed,
            @ForAll @IntRange(min = 0, max = 100) final int density,
            @ForAll final long chunkSeed,
            @ForAll @IntRange(min = 50, max = 100) final int loadedShare) {
        final BlockPos origin = new BlockPos(originX, -20, originZ);
        final VeinSearch.ILoadedChunks chunks = loadedChunks(chunkSeed, loadedShare);
        final Predicate<BlockPos> accepts = accepted(origin, seed, density);
        final LongArrayList vein =
                VeinSearch.connectedBlocks(origin, 10_000, adjacency, chunks, accepts);

        assertEquals(
                floodFill(origin, adjacency, pos -> areaLoaded(chunks, pos) && accepts.test(pos)),
                Set.copyOf(vein));
    }

    @Test
    void aLargeCallerLimitCannotOverflowTheVisitedSetCapacity() {
        final BlockPos origin = new BlockPos(0, 64, 0);
        assertEquals(
                List.of(origin.east().asLong()),
                VeinSearch.connectedBlocks(
                        origin,
                        Integer.MAX_VALUE,
                        EnumAdjacencyMode.FACES,
                        ALL_LOADED,
                        origin.east()::equals));
    }

    @Test
    void aLongVeinStopsAtTheServerLimitWithoutRecursion() {
        final LongArrayList vein =
                VeinSearch.connectedBlocks(
                        BlockPos.ZERO,
                        4096,
                        EnumAdjacencyMode.FACES,
                        ALL_LOADED,
                        pos -> pos.getX() > 0 && pos.getY() == 0 && pos.getZ() == 0);
        assertEquals(4095, vein.size());
        assertEquals(new BlockPos(4095, 0, 0).asLong(), vein.getLong(4094));
    }

    @Test
    void packingDoesNotConnectOppositeEndsOfADimension() {
        for (BlockPos edge :
                List.of(
                        new BlockPos(0, 2047, 0),
                        new BlockPos(0, -2048, 0),
                        new BlockPos(33554431, 0, 0),
                        new BlockPos(0, 0, -33554432))) {
            final List<BlockPos> candidates = new ArrayList<>();
            VeinSearch.connectedBlocks(
                    edge,
                    10,
                    EnumAdjacencyMode.FACES,
                    ALL_LOADED,
                    pos -> {
                        candidates.add(pos);
                        return false;
                    });
            assertEquals(5, candidates.size());
            assertTrue(candidates.stream().allMatch(p -> p.distManhattan(edge) == 1));
        }
    }

    @Test
    void aRevokedChunkTicketStopsAnAlreadyDiscoveredBreak() {
        final BlockPos origin = new BlockPos(15, 64, 0);
        final BlockPos target = origin.east();
        final boolean[] loaded = {true};
        final VeinSearch.ILoadedChunks chunks = (x, z) -> x != 2 || z != 1 || loaded[0];
        assertEquals(
                List.of(target.asLong()),
                VeinSearch.connectedBlocks(
                        origin, 2, EnumAdjacencyMode.FACES, chunks, target::equals));
        loaded[0] = false;
        assertFalse(VeinSearch.isAreaLoaded(chunks, target));
        assertTrue(VeinSearch.isAreaLoaded(chunks, origin));
    }

    @Test
    void nearerBlocksComeFirstAndTheCapCutsTheFarEnd() {
        final BlockPos origin = new BlockPos(0, 64, 0);
        final Predicate<BlockPos> line =
                pos -> pos.getY() == 64 && pos.getZ() == 0 && pos.getX() > 0;
        final LongArrayList vein =
                VeinSearch.connectedBlocks(origin, 4, EnumAdjacencyMode.FACES, ALL_LOADED, line);
        assertEquals(
                List.of(
                        new BlockPos(1, 64, 0).asLong(),
                        new BlockPos(2, 64, 0).asLong(),
                        new BlockPos(3, 64, 0).asLong()),
                vein);
    }

    @Test
    void aMissingDiagonalChunkStopsTheVeinAtTheBlocksBesideIt() {
        // The origin is the last block of chunk (0, 0) and the vein runs diagonally into chunk
        // (1, 1). Chunk (2, 2) is missing, so no block of chunk (1, 1) may be read.
        final BlockPos origin = new BlockPos(15, 64, 15);
        final VeinSearch.ILoadedChunks chunks = (chunkX, chunkZ) -> !(chunkX == 2 && chunkZ == 2);
        final Predicate<BlockPos> diagonal =
                pos -> pos.getY() == 64 && pos.getX() == pos.getZ() && pos.getX() >= 15;
        final LongArrayList vein =
                VeinSearch.connectedBlocks(
                        origin, 64, EnumAdjacencyMode.FACES_EDGES_CORNERS, chunks, diagonal);
        assertTrue(vein.isEmpty(), "found " + vein);
    }

    @Test
    void aCapOfOneOrLessFindsNothingAndAsksNothing() {
        for (int maxBlocks : new int[] {Integer.MIN_VALUE, -1, 0, 1}) {
            final LongArrayList vein =
                    VeinSearch.connectedBlocks(
                            BlockPos.ZERO,
                            maxBlocks,
                            EnumAdjacencyMode.FACES,
                            (chunkX, chunkZ) -> {
                                throw new AssertionError("asked for a chunk");
                            },
                            pos -> {
                                throw new AssertionError("asked for a block");
                            });
            assertTrue(vein.isEmpty());
        }
    }

    private static Predicate<BlockPos> accepted(
            final BlockPos origin, final long seed, final int density) {
        return pos ->
                Math.abs(pos.getX() - origin.getX()) <= REACH
                        && Math.abs(pos.getY() - origin.getY()) <= REACH
                        && Math.abs(pos.getZ() - origin.getZ()) <= REACH
                        && Math.floorMod(hash(seed, pos.getX(), pos.getY(), pos.getZ()), 100)
                                < density;
    }

    private static VeinSearch.ILoadedChunks loadedChunks(final long seed, final int loadedShare) {
        return (chunkX, chunkZ) -> Math.floorMod(hash(seed, chunkX, 0, chunkZ), 100) < loadedShare;
    }

    private static boolean areaLoaded(final VeinSearch.ILoadedChunks chunks, final BlockPos pos) {
        final int chunkX = SectionPos.blockToSectionCoord(pos.getX());
        final int chunkZ = SectionPos.blockToSectionCoord(pos.getZ());
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                if (!chunks.isLoaded(chunkX + dx, chunkZ + dz)) {
                    return false;
                }
            }
        }
        return true;
    }

    private static boolean adjacent(
            final EnumAdjacencyMode adjacency, final BlockPos from, final BlockPos to) {
        final int dx = to.getX() - from.getX();
        final int dy = to.getY() - from.getY();
        final int dz = to.getZ() - from.getZ();
        return Math.abs(dx) <= 1
                && Math.abs(dy) <= 1
                && Math.abs(dz) <= 1
                && !(dx == 0 && dy == 0 && dz == 0)
                && adjacency.includes(dx, dy, dz);
    }

    private static Set<Long> floodFill(
            final BlockPos origin,
            final EnumAdjacencyMode adjacency,
            final Predicate<BlockPos> joins) {
        final LongOpenHashSet seen = new LongOpenHashSet();
        final LongOpenHashSet region = new LongOpenHashSet();
        final LongArrayFIFOQueue queue = new LongArrayFIFOQueue();
        seen.add(origin.asLong());
        queue.enqueue(origin.asLong());
        while (!queue.isEmpty()) {
            final BlockPos current = BlockPos.of(queue.dequeueLong());
            for (int dx = -1; dx <= 1; dx++) {
                for (int dy = -1; dy <= 1; dy++) {
                    for (int dz = -1; dz <= 1; dz++) {
                        final BlockPos next = current.offset(dx, dy, dz);
                        if (adjacent(adjacency, current, next)
                                && seen.add(next.asLong())
                                && joins.test(next)) {
                            region.add(next.asLong());
                            queue.enqueue(next.asLong());
                        }
                    }
                }
            }
        }
        return Set.copyOf(region);
    }

    private static long hash(final long seed, final int x, final int y, final int z) {
        long h = seed;
        h ^= x * 0x9E3779B97F4A7C15L;
        h = Long.rotateLeft(h, 31) * 0xBF58476D1CE4E5B9L;
        h ^= y * 0xC2B2AE3D27D4EB4FL;
        h = Long.rotateLeft(h, 29) * 0x94D049BB133111EBL;
        h ^= z * 0x165667B19E3779F9L;
        h ^= h >>> 33;
        h *= 0xFF51AFD7ED558CCDL;
        h ^= h >>> 33;
        return h;
    }
}
