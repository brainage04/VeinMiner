package io.github.brainage04.vein_miner;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.PriorityQueue;
import java.util.Set;
import java.util.stream.Stream;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.WallTorchBlock;
import net.minecraft.world.level.block.state.BlockState;

/** The iron vein of the last two pictures, grown into a natural cave wall that faces south. */
record CaveVein(BlockPos wall, BlockPos firstOre, List<BlockPos> blocks) {
    private static final int ORE_COUNT = 48;
    private static final int RAW_BLOCKS = 4;
    private static final double RAW_BLOCK_SPACING_SQUARED = 7.0D;

    static CaveVein build(final ServerLevel level, final BlockPos wall, final BlockPos miner) {
        final Map<BlockPos, Double> priorities = new HashMap<>();
        for (int lat = -6; lat <= 6; lat++) {
            for (int dy = -2; dy <= 5; dy++) {
                for (int depth = -1; depth <= 3; depth++) {
                    final BlockPos pos = wall.offset(lat, dy, -depth);
                    if (isRock(level, pos)) {
                        final double priority = priority(level, pos, lat, dy, depth);
                        if (!Double.isNaN(priority)) {
                            priorities.put(pos, priority);
                        }
                    }
                }
            }
        }
        // Whether a block is exposed does not change here: tuff replaces rock, never air.
        for (BlockPos pos : priorities.keySet()) {
            if (isExposed(level, pos) || (hash(pos) >> 4 & 3) != 0) {
                level.setBlock(pos, Blocks.TUFF.defaultBlockState(), Block.UPDATE_ALL);
            }
        }
        final BlockPos target = miner.north(2);
        final List<BlockPos> ores = grow(level, priorities, target);
        for (BlockPos pos : ores) {
            level.setBlock(pos, Blocks.DEEPSLATE_IRON_ORE.defaultBlockState(), Block.UPDATE_ALL);
        }
        final BlockPos firstOre =
                ores.stream()
                        .filter(pos -> isExposed(level, pos))
                        .min(
                                Comparator.comparingInt(
                                                (BlockPos pos) ->
                                                        Math.abs(pos.getY() - miner.getY() - 1))
                                        .thenComparingDouble(pos -> pos.distSqr(target)))
                        .orElseThrow();
        placeRawBlocks(level, ores, firstOre);
        clearStrayOre(level, wall, ores);
        placeTorches(level, wall, ores);
        return new CaveVein(wall, firstOre, ores);
    }

    /** Lower grows first, and NaN stays outside the vein: a main ribbon with one branch. */
    private static double priority(
            final ServerLevel level,
            final BlockPos pos,
            final int lat,
            final int dy,
            final int depth) {
        final double main =
                Mth.square(dy - (0.28D * lat + 0.90D * Math.sin(lat * 0.65D) + 0.45D))
                        + Mth.square(depth - (0.45D + 0.65D * Math.cos(lat * 0.50D)));
        final double branch =
                lat >= -2 && lat <= 5
                        ? Mth.square(
                                        dy
                                                - (-0.32D * (lat - 1.0D)
                                                        - 0.75D
                                                        + 0.45D * Math.sin(lat * 0.85D)))
                                + Mth.square(depth - (0.50D + 0.50D * Math.sin(lat * 0.60D)))
                        : Double.MAX_VALUE;
        final int hash = hash(pos);
        final double jitter = (hash & 0xFF) / 255.0D;
        if (main > 6.2D + jitter * 2.2D && branch > 4.2D + jitter * 1.6D) {
            return Double.NaN;
        }
        final double nearest = Math.min(main, branch);
        final boolean inRibbon =
                main <= 2.9D + jitter * 0.9D
                        || lat >= -1 && lat <= 4 && branch <= 2.1D + jitter * 0.7D;
        final boolean tuffPocket = nearest > 0.85D && (hash >> 8 & 3) == 0;
        return (inRibbon && !tuffPocket ? 0.0D : 12.0D)
                + nearest
                + (isExposed(level, pos) ? 0.0D : 1.15D)
                + jitter * 0.95D;
    }

    private static List<BlockPos> grow(
            final ServerLevel level,
            final Map<BlockPos, Double> priorities,
            final BlockPos target) {
        final BlockPos seed =
                priorities.keySet().stream()
                        .filter(pos -> isExposed(level, pos))
                        .min(
                                Comparator.comparingDouble(
                                        pos -> priorities.get(pos) + pos.distSqr(target) * 0.15D))
                        .orElseThrow();
        final PriorityQueue<BlockPos> frontier =
                new PriorityQueue<>(Comparator.comparingDouble(priorities::get));
        final Set<BlockPos> seen = new HashSet<>(Set.of(seed));
        final List<BlockPos> ores = new ArrayList<>();
        frontier.add(seed);
        while (!frontier.isEmpty() && ores.size() < ORE_COUNT) {
            final BlockPos ore = frontier.poll();
            ores.add(ore);
            neighbours(ore)
                    .filter(next -> priorities.containsKey(next) && seen.add(next))
                    .forEach(frontier::add);
        }
        return ores;
    }

    private static void placeRawBlocks(
            final ServerLevel level, final List<BlockPos> ores, final BlockPos firstOre) {
        final List<BlockPos> placed = new ArrayList<>();
        ores.stream()
                .filter(pos -> !pos.equals(firstOre) && isExposed(level, pos))
                .filter(pos -> neighbours(pos).filter(ores::contains).count() >= 2)
                .sorted(Comparator.comparingInt(CaveVein::hash))
                .forEach(
                        pos -> {
                            if (placed.size() < RAW_BLOCKS
                                    && placed.stream()
                                            .allMatch(
                                                    other ->
                                                            other.distSqr(pos)
                                                                    >= RAW_BLOCK_SPACING_SQUARED)) {
                                level.setBlock(
                                        pos,
                                        Blocks.RAW_IRON_BLOCK.defaultBlockState(),
                                        Block.UPDATE_ALL);
                                placed.add(pos);
                            }
                        });
    }

    /**
     * Ore the vein does not reach stays behind in the second picture, as if the mod had missed it.
     */
    private static void clearStrayOre(
            final ServerLevel level, final BlockPos wall, final List<BlockPos> ores) {
        for (BlockPos pos : BlockPos.betweenClosed(wall.offset(-9, -5, -4), wall.offset(9, 8, 2))) {
            if (level.getBlockState(pos).is(BlockTags.IRON_ORES) && !ores.contains(pos)) {
                level.setBlock(pos, Blocks.DEEPSLATE.defaultBlockState(), Block.UPDATE_ALL);
            }
        }
    }

    private static void placeTorches(
            final ServerLevel level, final BlockPos wall, final List<BlockPos> ores) {
        for (BlockPos near :
                List.of(
                        wall.offset(-4, -2, 6),
                        wall.offset(4, -2, 6),
                        wall.offset(-4, -2, 2),
                        wall.offset(5, -2, 2))) {
            final BlockPos floor = floorNear(level, near);
            if (floor != null
                    && !ores.contains(floor.below())
                    && level.getBlockState(floor.below())
                            .isFaceSturdy(level, floor.below(), Direction.UP)) {
                level.setBlock(floor, Blocks.TORCH.defaultBlockState(), Block.UPDATE_ALL);
            }
        }
        for (BlockPos near : List.of(wall.offset(-6, 1, 0), wall.offset(6, 1, 0))) {
            for (int depth = -1; depth <= 1; depth++) {
                final BlockPos behind = near.north(depth);
                if (!ores.contains(behind)
                        && level.getBlockState(behind.south()).isAir()
                        && level.getBlockState(behind)
                                .isFaceSturdy(level, behind, Direction.SOUTH)) {
                    level.setBlock(
                            behind.south(),
                            Blocks.WALL_TORCH
                                    .defaultBlockState()
                                    .setValue(WallTorchBlock.FACING, Direction.SOUTH),
                            Block.UPDATE_ALL);
                    break;
                }
            }
        }
    }

    /** The cave floor within a few blocks above or below, with room for a player. */
    static BlockPos floorNear(final ServerLevel level, final BlockPos near) {
        for (int dy = 2; dy >= -3; dy--) {
            final BlockPos feet = near.above(dy);
            if (level.getBlockState(feet).isAir()
                    && level.getBlockState(feet.above()).isAir()
                    && level.getBlockState(feet.above(2)).isAir()
                    && isRock(level, feet.below())) {
                return feet;
            }
        }
        return null;
    }

    private static Stream<BlockPos> neighbours(final BlockPos pos) {
        return BlockPos.betweenClosedStream(pos.offset(-1, -1, -1), pos.offset(1, 1, 1))
                .map(BlockPos::immutable)
                .filter(other -> !other.equals(pos));
    }

    private static boolean isRock(final ServerLevel level, final BlockPos pos) {
        final BlockState state = level.getBlockState(pos);
        return state.is(BlockTags.BASE_STONE_OVERWORLD) || state.is(BlockTags.ORES);
    }

    private static boolean isExposed(final ServerLevel level, final BlockPos pos) {
        return Direction.stream().anyMatch(side -> level.getBlockState(pos.relative(side)).isAir());
    }

    private static int hash(final BlockPos pos) {
        final int hash = pos.getX() * 73856093 ^ pos.getY() * 19349663 ^ pos.getZ() * 83492791;
        return hash ^ hash >>> 16;
    }
}
