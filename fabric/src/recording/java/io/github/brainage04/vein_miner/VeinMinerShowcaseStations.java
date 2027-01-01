package io.github.brainage04.vein_miner;

import io.github.brainage04.vein_miner.config.VeinMinerConfig;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Queue;
import java.util.Set;
import java.util.function.Predicate;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.data.worldgen.features.OreFeatures;
import net.minecraft.data.worldgen.features.TreeFeatures;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.phys.AABB;

/**
 * The film's scenes: a rock face holding a vanilla ore feature, or a vanilla oak. A scene looks the
 * same each time it is built, so both sides of a pair show one vein from one place. It is built
 * between two stages, off camera.
 */
final class VeinMinerShowcaseStations {
    private static final int HALF_WIDTH = 3;
    private static final int WALL_HEIGHT = 4;
    private static final int WALL_DEPTH = 3;
    // The rows of the mixed rock face that are deepslate, from the floor up.
    private static final int DEEPSLATE_ROWS = 2;
    // Far enough that the film's site never shows it.
    private static final int SEARCH_SITE_X = 96;
    private static final int SEED_LIMIT = 4000;
    // The tallest vanilla oak (trunk height 4 to 6, TreeFeatures.createStraightBlobTree). Its
    // leaves start above the line of sight of the leaf decay shot.
    private static final int OAK_LOGS = 6;
    private static final int RAW_BLOCKS = 2;
    private static final int CLEAR_RADIUS = 4;
    private static final int CLEAR_HEIGHT = 10;

    private final Map<EnumScene, Long> seeds = new EnumMap<>(EnumScene.class);
    private final int standY;

    VeinMinerShowcaseStations(final int standY) {
        this.standY = standY;
    }

    /** Finds the seed that gives the scene the shape its pair needs, away from the camera. */
    void findSeed(final ServerLevel level, final EnumScene scene) {
        for (long attempt = 0; attempt < SEED_LIMIT; attempt++) {
            if (scene.accepts(this.place(level, scene, SEARCH_SITE_X, attempt))) {
                this.seeds.put(scene, attempt);
                this.clear(level, SEARCH_SITE_X);
                return;
            }
        }
        throw new AssertionError("No seed below " + SEED_LIMIT + " builds the scene " + scene);
    }

    Station build(final ServerLevel level, final EnumScene scene, final int siteX) {
        return this.place(level, scene, siteX, this.seeds.get(scene));
    }

    private Station place(
            final ServerLevel level, final EnumScene scene, final int siteX, final long attempt) {
        this.clear(level, siteX);
        final long seed = attempt / scene.originOffsets;
        final int east = (int) (attempt % scene.originOffsets);
        // The block at the crosshair: the view of a tree is tilted up one block further.
        final BlockPos target =
                new BlockPos(siteX, this.standY + (scene.wall() ? 1 : 2), scene.wall() ? -1 : 0);
        if (scene.wall()) {
            this.buildWall(level, scene, siteX);
            // An ore feature spreads from up to two blocks below its origin.
            this.placeFeature(level, scene.feature, target.above(2).east(east), seed);
            if (scene == EnumScene.RAW_GOLD) {
                this.addRawGold(level, siteX, target);
            }
        } else {
            this.placeFeature(level, scene.feature, new BlockPos(siteX, this.standY, 0), seed);
            if (scene == EnumScene.STRIPPED_OAK) {
                strip(level, target);
            }
        }

        final BlockState state = level.getBlockState(target);
        if (!scene.family.test(state)) {
            return new Station(siteX, target, List.of(), 0, 0, 0);
        }
        final Block block = state.getBlock();
        return new Station(
                siteX,
                target,
                this.connected(level, siteX, target, scene.family, false),
                this.connected(level, siteX, target, other -> other.is(block), false).size(),
                this.connected(level, siteX, target, scene.family, true).size(),
                (int)
                        BlockPos.betweenClosedStream(
                                        siteX - HALF_WIDTH,
                                        this.standY,
                                        target.getZ(),
                                        siteX + HALF_WIDTH,
                                        this.standY + WALL_HEIGHT - 1,
                                        target.getZ())
                                .filter(pos -> level.getBlockState(pos).is(block))
                                .count());
    }

    /** Leaves plain grass at a site. */
    void clear(final ServerLevel level, final int siteX) {
        final AABB area =
                new AABB(
                        siteX - CLEAR_RADIUS,
                        this.standY - 1,
                        -CLEAR_RADIUS,
                        siteX + CLEAR_RADIUS + 1,
                        this.standY + CLEAR_HEIGHT,
                        CLEAR_RADIUS + 3);
        for (Entity entity :
                level.getEntitiesOfClass(
                        Entity.class,
                        // Some drops roll out of the site.
                        area.inflate(CLEAR_RADIUS),
                        entity -> !(entity instanceof Player))) {
            entity.discard();
        }
        final BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
        for (int x = siteX - CLEAR_RADIUS; x <= siteX + CLEAR_RADIUS; x++) {
            for (int z = -CLEAR_RADIUS; z <= CLEAR_RADIUS; z++) {
                level.setBlock(
                        cursor.set(x, this.standY - 1, z),
                        Blocks.GRASS_BLOCK.defaultBlockState(),
                        Block.UPDATE_CLIENTS);
                for (int y = this.standY; y < this.standY + CLEAR_HEIGHT; y++) {
                    level.setBlock(
                            cursor.set(x, y, z),
                            Blocks.AIR.defaultBlockState(),
                            Block.UPDATE_CLIENTS);
                }
            }
        }
    }

    private void buildWall(final ServerLevel level, final EnumScene scene, final int siteX) {
        final BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
        final int depth = scene == EnumScene.IRON_FOR_LIMIT ? 1 : WALL_DEPTH;
        final int halfWidth = scene == EnumScene.STONE_AND_ANDESITE ? HALF_WIDTH - 1 : HALF_WIDTH;
        for (int x = siteX - halfWidth; x <= siteX + halfWidth; x++) {
            for (int y = 0; y < WALL_HEIGHT; y++) {
                final Block rock =
                        scene == EnumScene.RAW_GOLD && y < DEEPSLATE_ROWS
                                ? Blocks.DEEPSLATE
                                : Blocks.STONE;
                for (int z = -depth; z < 0; z++) {
                    level.setBlock(
                            cursor.set(x, this.standY + y, z),
                            rock.defaultBlockState(),
                            Block.UPDATE_CLIENTS);
                }
            }
        }
    }

    private void placeFeature(
            final ServerLevel level,
            final ResourceKey<Feature> feature,
            final BlockPos origin,
            final long seed) {
        level.registryAccess()
                .lookupOrThrow(Registries.FEATURE)
                .getOrThrow(feature)
                .value()
                .place(
                        level,
                        level.getChunkSource().getGenerator(),
                        RandomSource.create(seed),
                        origin);
    }

    /**
     * Turns two of the vein's ores that face the player into raw gold blocks, as large iron and
     * copper veins hold raw blocks of their own metal.
     */
    private void addRawGold(final ServerLevel level, final int siteX, final BlockPos target) {
        if (!isGold(level.getBlockState(target))) {
            return;
        }
        final List<BlockPos> ores =
                this.connected(level, siteX, target, VeinMinerShowcaseStations::isGold, false);
        int added = 0;
        for (int index = ores.size() - 1; index > 0 && added < RAW_BLOCKS; index--) {
            final BlockPos ore = ores.get(index);
            if (ore.getZ() == target.getZ()) {
                level.setBlock(
                        ore, Blocks.RAW_GOLD_BLOCK.defaultBlockState(), Block.UPDATE_CLIENTS);
                added++;
            }
        }
    }

    /** Strips the two lowest logs, which are in the picture below the leaves. */
    private static void strip(final ServerLevel level, final BlockPos target) {
        level.setBlock(
                target.below(), Blocks.STRIPPED_OAK_WOOD.defaultBlockState(), Block.UPDATE_CLIENTS);
        level.setBlock(
                target.below(2), Blocks.STRIPPED_OAK_LOG.defaultBlockState(), Block.UPDATE_CLIENTS);
    }

    /** The blocks of the site connected to the target, the target first. */
    private List<BlockPos> connected(
            final ServerLevel level,
            final int siteX,
            final BlockPos target,
            final Predicate<BlockState> matches,
            final boolean facesOnly) {
        final List<BlockPos> found = new ArrayList<>();
        final Set<BlockPos> seen = new HashSet<>();
        final Queue<BlockPos> queue = new ArrayDeque<>();
        queue.add(target);
        seen.add(target);
        while (!queue.isEmpty()) {
            final BlockPos position = queue.remove();
            found.add(position);
            for (BlockPos offset : BlockPos.betweenClosed(-1, -1, -1, 1, 1, 1)) {
                if (facesOnly
                        && Math.abs(offset.getX())
                                        + Math.abs(offset.getY())
                                        + Math.abs(offset.getZ())
                                != 1) {
                    continue;
                }
                final BlockPos next = position.offset(offset);
                if (Math.abs(next.getX() - siteX) <= CLEAR_RADIUS
                        && next.getY() >= this.standY
                        && matches.test(level.getBlockState(next))
                        && seen.add(next)) {
                    queue.add(next);
                }
            }
        }
        return List.copyOf(found);
    }

    /**
     * A built scene: the block the player breaks, every block of its kind connected to it, how many
     * of those are the same block, how many touch it face to face, and how many blocks like it the
     * front of the scene has.
     */
    record Station(
            int siteX,
            BlockPos target,
            List<BlockPos> vein,
            int sameBlock,
            int faces,
            int sameInFront) {
        /** How many blocks of the vein face the player. */
        long visible() {
            return this.vein.stream().filter(pos -> pos.getZ() == this.target.getZ()).count();
        }
    }

    enum EnumScene {
        IRON(OreFeatures.ORE_IRON, VeinMinerShowcaseStations::isIron),
        DIAGONAL_IRON(OreFeatures.ORE_IRON, VeinMinerShowcaseStations::isIron),
        DIAMOND(
                OreFeatures.ORE_DIAMOND_MEDIUM,
                state -> state.is(Blocks.DIAMOND_ORE) || state.is(Blocks.DEEPSLATE_DIAMOND_ORE)),
        RAW_GOLD(OreFeatures.ORE_GOLD, state -> isGold(state) || state.is(Blocks.RAW_GOLD_BLOCK)),
        // An andesite blob is far bigger than the rock face, so it is also tried off centre.
        ANDESITE(OreFeatures.ORE_ANDESITE, state -> state.is(Blocks.ANDESITE), 8),
        // The whole rock face is one vein, so it is small enough for the limit for other blocks.
        STONE_AND_ANDESITE(
                OreFeatures.ORE_ANDESITE,
                state -> state.is(Blocks.STONE) || state.is(Blocks.ANDESITE),
                8),
        // One block deep, so every ore of the vein is in the picture and can be counted.
        IRON_FOR_LIMIT(OreFeatures.ORE_IRON, VeinMinerShowcaseStations::isIron),
        OAK(TreeFeatures.OAK, state -> state.is(BlockTags.LOGS)),
        STRIPPED_OAK(TreeFeatures.OAK, state -> state.is(BlockTags.LOGS));

        private final ResourceKey<Feature> feature;
        private final Predicate<BlockState> family;
        // How many places east of the target the search tries as the feature's origin.
        private final int originOffsets;

        EnumScene(final ResourceKey<Feature> feature, final Predicate<BlockState> family) {
            this(feature, family, 1);
        }

        EnumScene(
                final ResourceKey<Feature> feature,
                final Predicate<BlockState> family,
                final int originOffsets) {
            this.feature = feature;
            this.family = family;
            this.originOffsets = originOffsets;
        }

        boolean wall() {
            return this != OAK && this != STRIPPED_OAK;
        }

        private boolean accepts(final Station station) {
            final int size = station.vein().size();
            return switch (this) {
                // Tool protection mines six of the vein, so at least one more has to stay.
                case IRON -> size >= 8 && size <= 12 && station.visible() >= 5;
                case RAW_GOLD ->
                        size >= 7
                                && size - station.sameBlock() >= RAW_BLOCKS
                                && station.visible() >= 5;
                case DIAGONAL_IRON -> size - station.faces() >= 3 && station.visible() >= 4;
                case DIAMOND -> size >= 4 && station.visible() >= 3;
                // Under the limit for other blocks, and not the whole rock face.
                case ANDESITE ->
                        size >= 6
                                && size <= VeinMinerConfig.DEFAULT_MAX_OTHER_BLOCKS
                                && station.visible() >= 4
                                && station.visible() <= 22;
                // Both kinds of rock are plain to see before they break.
                case STONE_AND_ANDESITE ->
                        size <= VeinMinerConfig.DEFAULT_MAX_OTHER_BLOCKS
                                && station.sameInFront() >= 7
                                && station.visible() - station.sameInFront() >= 7;
                case IRON_FOR_LIMIT -> size >= 6;
                case OAK, STRIPPED_OAK -> size == OAK_LOGS;
            };
        }
    }

    private static boolean isGold(final BlockState state) {
        return state.is(Blocks.GOLD_ORE) || state.is(Blocks.DEEPSLATE_GOLD_ORE);
    }

    private static boolean isIron(final BlockState state) {
        return state.is(Blocks.IRON_ORE) || state.is(Blocks.DEEPSLATE_IRON_ORE);
    }
}
