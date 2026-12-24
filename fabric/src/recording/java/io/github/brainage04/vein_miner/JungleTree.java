package io.github.brainage04.vein_miner;

import com.google.common.math.IntMath;
import io.github.brainage04.minecraftmodconventions.ClientGameTestScenes;
import io.github.brainage04.minecraftmodconventions.GalleryView;
import io.github.brainage04.vein_miner.config.EnumAdjacencyMode;
import io.github.brainage04.vein_miner.config.VeinMinerConfig;
import io.github.brainage04.vein_miner.vein.VeinSearch;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.stream.Stream;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Avatar;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;

/** The giant jungle tree of the first two pictures, with the brush in front of it trimmed. */
record JungleTree(GalleryView trunk, BlockPos base, List<BlockPos> logs) {
    private static final int LOWEST_BASE = 124;
    private static final int HIGHEST_BASE = 130;
    private static final int LEAF_REACH = 3;
    private static final int CANOPY_HEIGHT = 12;
    private static final int CANOPY_RADIUS_SQUARED = 81;
    private static final int STUMP_RADIUS = 5;
    private static final int STUMP_RADIUS_SQUARED = 27;
    private static final int LOG_STACKS = 32;
    private static final int SAPLING_STACKS = 10;
    private static final int STICK_STACKS = 8;
    private static final double SAME_ITEM_SPACING = 0.8246D;
    private static final double ACTOR_CLEARANCE = 0.6708D;

    static JungleTree at(
            final ServerLevel level, final int x, final int z, final float yaw, final float pitch) {
        for (int y = LOWEST_BASE; y <= HIGHEST_BASE; y++) {
            final BlockPos base = new BlockPos(x, y, z);
            if (isTrunk(level, base) && !isTrunk(level, base.below())) {
                return new JungleTree(
                        new GalleryView(x + 1.0D, y, z + 1.0D, yaw, pitch),
                        base,
                        connectedLogs(level, base));
            }
        }
        throw new AssertionError("No giant jungle tree at " + x + ", " + z);
    }

    private static boolean isTrunk(final ServerLevel level, final BlockPos corner) {
        return BlockPos.betweenClosedStream(corner, corner.offset(1, 0, 1))
                .allMatch(pos -> level.getBlockState(pos).is(Blocks.JUNGLE_LOG));
    }

    private static List<BlockPos> connectedLogs(final ServerLevel level, final BlockPos base) {
        final List<BlockPos> logs = new ArrayList<>();
        logs.add(base);
        for (long log :
                VeinSearch.connectedBlocks(
                        base,
                        VeinMinerConfig.DEFAULT_MAX_TREE_BLOCKS,
                        EnumAdjacencyMode.FACES_EDGES_CORNERS,
                        (_, _) -> true,
                        pos -> level.getBlockState(pos).is(Blocks.JUNGLE_LOG))) {
            logs.add(BlockPos.of(log));
        }
        return List.copyOf(logs);
    }

    /** The bottom log nearest to the camera, which the miner breaks. */
    BlockPos firstLog(final Vec3 camera) {
        return BlockPos.betweenClosedStream(this.base, this.base.offset(1, 0, 1))
                .map(BlockPos::immutable)
                .min(Comparator.comparingDouble(pos -> pos.distToCenterSqr(camera)))
                .orElseThrow();
    }

    /** The middle of the ground block this far in front of and beside the trunk. */
    Vec3 standingAt(final ServerLevel level, final double inFront, final double right) {
        final Vec3 near = this.trunk.at(-inFront, right, 0.0D);
        return Vec3.atBottomCenterOf(
                new BlockPos(
                        Mth.floor(near.x),
                        groundY(level, Mth.floor(near.x), Mth.floor(near.z)),
                        Mth.floor(near.z)));
    }

    void trimBrush(final ServerLevel level, final Vec3 camera, final List<Vec3> actors) {
        final Vec3 eye = camera.add(0.0D, Avatar.DEFAULT_EYE_HEIGHT, 0.0D);
        final List<Vec3> targets = new ArrayList<>();
        for (int height = 0; height <= 14; height += 2) {
            targets.add(this.trunk.position().add(0.0D, height, 0.0D));
        }
        for (Vec3 actor : actors) {
            targets.add(actor.add(0.0D, 1.1D, 0.0D));
            targets.add(actor.add(0.0D, 2.2D, 0.0D));
        }
        for (Vec3 target : targets) {
            for (double share = 0.05D; share <= 0.90D; share += 0.04D) {
                final BlockPos middle = BlockPos.containing(eye.lerp(target, share));
                for (BlockPos pos :
                        BlockPos.betweenClosed(middle.offset(-1, -1, -1), middle.offset(1, 1, 1))) {
                    if (level.getBlockState(pos).is(Blocks.JUNGLE_LOG)
                            && !this.logs.contains(pos)) {
                        this.fell(level, pos.immutable());
                    } else if (!this.isCanopy(pos) && isBrushOrBush(level, pos)) {
                        this.clear(level, pos);
                    }
                }
            }
        }
        final BlockPos stump = BlockPos.containing(this.trunk.position());
        for (BlockPos pos :
                BlockPos.betweenClosed(
                        stump.offset(-STUMP_RADIUS, -1, -STUMP_RADIUS),
                        stump.offset(STUMP_RADIUS, 3, STUMP_RADIUS))) {
            if (horizontalDistanceSquared(pos, stump) <= STUMP_RADIUS_SQUARED
                    && isBrush(level.getBlockState(pos))) {
                this.clear(level, pos);
            }
        }
        for (Vec3 pad : Stream.concat(Stream.of(camera), actors.stream()).toList()) {
            for (int dy = 0; dy <= 3; dy++) {
                this.clear(level, BlockPos.containing(pad).above(dy));
            }
        }
    }

    /** Removes a small tree that hides the giant one, leaves and vines included. */
    private void fell(final ServerLevel level, final BlockPos trunk) {
        for (BlockPos log : connectedLogs(level, trunk)) {
            this.clear(level, log);
            for (BlockPos pos :
                    BlockPos.betweenClosed(
                            log.offset(-LEAF_REACH, -1, -LEAF_REACH),
                            log.offset(LEAF_REACH, LEAF_REACH, LEAF_REACH))) {
                if (!this.isCanopy(pos) && isBrushOrBush(level, pos)) {
                    this.clear(level, pos);
                }
            }
        }
    }

    private boolean isCanopy(final BlockPos pos) {
        return pos.getY() >= this.base.getY() + CANOPY_HEIGHT
                && horizontalDistanceSquared(pos, this.base) < CANOPY_RADIUS_SQUARED;
    }

    private void clear(final ServerLevel level, final BlockPos pos) {
        if (!this.logs.contains(pos) && !level.getBlockState(pos).isAir()) {
            level.setBlock(pos, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
        }
    }

    private static int horizontalDistanceSquared(final BlockPos from, final BlockPos to) {
        return Mth.square(from.getX() - to.getX()) + Mth.square(from.getZ() - to.getZ());
    }

    private static boolean isBrushOrBush(final ServerLevel level, final BlockPos pos) {
        final BlockState state = level.getBlockState(pos);
        return isBrush(state)
                || state.is(BlockTags.LEAVES)
                || state.is(Blocks.JUNGLE_LOG)
                        && !level.getBlockState(pos.above()).is(Blocks.JUNGLE_LOG);
    }

    private static boolean isBrush(final BlockState state) {
        return state.is(Blocks.VINE)
                || state.is(Blocks.BAMBOO)
                || state.is(Blocks.LARGE_FERN)
                || state.is(Blocks.FERN)
                || state.is(Blocks.SHORT_GRASS)
                || state.is(Blocks.TALL_GRASS);
    }

    /** Spreads the felled tree's logs over the clearing, with some saplings and sticks. */
    void scatterDrops(final ServerLevel level, final int logCount, final List<Vec3> actors) {
        final List<Vec3> spots = this.dropSpots(level, actors);
        final List<Vec3> logSpots = new ArrayList<>();
        for (Vec3 spot : spots) {
            if (logSpots.size() < LOG_STACKS && isClear(spot, logSpots, SAME_ITEM_SPACING)) {
                logSpots.add(spot);
            }
        }
        for (int stack = 0; stack < logSpots.size(); stack++) {
            final int extra = stack < logCount % logSpots.size() ? 1 : 0;
            drop(level, logSpots.get(stack), Items.JUNGLE_LOG, logCount / logSpots.size() + extra);
        }
        final List<Vec3> between =
                spots.stream()
                        .map(spot -> this.trunk.movedTo(spot).at(0.26D, 0.32D, 0.0D))
                        .toList();
        this.scatter(level, between, actors, Items.JUNGLE_SAPLING, 1, SAPLING_STACKS, 5, 3);
        final List<Vec3> beside =
                spots.stream()
                        .map(spot -> this.trunk.movedTo(spot).at(-0.30D, -0.28D, 0.0D))
                        .toList();
        this.scatter(level, beside, actors, Items.STICK, 2, STICK_STACKS, 7, 5);
    }

    private void scatter(
            final ServerLevel level,
            final List<Vec3> spots,
            final List<Vec3> actors,
            final Item item,
            final int smallestStack,
            final int stacks,
            final int stride,
            final int first) {
        int step = stride;
        while (IntMath.gcd(step, spots.size()) != 1) {
            step++;
        }
        final List<Vec3> used = new ArrayList<>();
        for (int i = 0; i < spots.size() && used.size() < stacks; i++) {
            final Vec3 spot =
                    this.onGround(level, spots.get((i * step + first) % spots.size()), actors);
            if (spot != null && isClear(spot, used, SAME_ITEM_SPACING)) {
                drop(level, spot, item, smallestStack + i % 2);
                used.add(spot);
            }
        }
    }

    /** A staggered grid in an ellipse in front of the trunk, nearest to its middle first. */
    private List<Vec3> dropSpots(final ServerLevel level, final List<Vec3> actors) {
        final List<Vec3> spots = new ArrayList<>();
        int index = 0;
        for (int row = 0; row < 7; row++) {
            for (int column = 0; column < 9; column++, index++) {
                final double right =
                        -4.2D + column * 0.95D + row % 2 * 0.45D + (index * 37 % 11 - 5) * 0.035D;
                final double inFront = -1.6D + row * 0.95D + (index * 53 % 11 - 5) * 0.035D;
                if (Math.hypot(right / 4.6D, (inFront - 1.3D) / 3.3D) <= 1.0D) {
                    final Vec3 spot =
                            this.onGround(level, this.trunk.at(-inFront, right, 0.0D), actors);
                    if (spot != null) {
                        spots.add(spot);
                    }
                }
            }
        }
        final Vec3 middle = this.trunk.at(-1.4D, 0.0D, 0.0D);
        spots.sort(Comparator.comparingDouble(middle::distanceToSqr));
        return spots;
    }

    private Vec3 onGround(final ServerLevel level, final Vec3 spot, final List<Vec3> actors) {
        final int x = Mth.floor(spot.x);
        final int z = Mth.floor(spot.z);
        final int y = groundY(level, x, z);
        final boolean usable =
                Math.abs(y - this.base.getY()) <= 3
                        && level.getFluidState(new BlockPos(x, y - 1, z)).isEmpty()
                        && isPassable(level.getBlockState(new BlockPos(x, y, z)))
                        && isClear(spot, actors, ACTOR_CLEARANCE);
        return usable ? new Vec3(spot.x, y + 0.12D, spot.z) : null;
    }

    private static boolean isClear(
            final Vec3 spot, final List<Vec3> others, final double distance) {
        return others.stream()
                .allMatch(other -> Math.hypot(spot.x - other.x, spot.z - other.z) >= distance);
    }

    private static void drop(
            final ServerLevel level, final Vec3 pos, final Item item, final int count) {
        final ItemEntity drop =
                new ItemEntity(
                        level, pos.x, pos.y, pos.z, new ItemStack(item, count), 0.0D, 0.0D, 0.0D);
        drop.setNeverPickUp();
        drop.setOnGround(true);
        level.addFreshEntity(drop);
    }

    private static int groundY(final ServerLevel level, final int x, final int z) {
        int y = ClientGameTestScenes.topY(level, Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
        BlockState below = level.getBlockState(new BlockPos(x, y - 1, z));
        while (below.is(BlockTags.LOGS) || below.is(BlockTags.LEAVES) || isPassable(below)) {
            y--;
            below = level.getBlockState(new BlockPos(x, y - 1, z));
        }
        return y;
    }

    private static boolean isPassable(final BlockState state) {
        return state.isAir() || state.canBeReplaced();
    }
}
