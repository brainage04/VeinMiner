package io.github.brainage04.vein_miner;

import com.mojang.authlib.GameProfile;
import io.github.brainage04.minecraftmodconventions.ClientGameTestScenes;
import io.github.brainage04.minecraftmodconventions.ClientGameTestWaits;
import io.github.brainage04.minecraftmodconventions.GalleryBot;
import io.github.brainage04.minecraftmodconventions.GalleryKit;
import io.github.brainage04.minecraftmodconventions.GalleryView;
import io.github.brainage04.minecraftmodconventions.NaturalGallery;
import io.github.brainage04.vein_miner.config.EnumActivationMode;
import io.github.brainage04.vein_miner.config.EnumAdjacencyMode;
import io.github.brainage04.vein_miner.config.VeinMinerConfig;
import io.github.brainage04.vein_miner.config.VeinMinerConfigManager;
import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.function.Function;
import java.util.stream.Stream;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.client.CameraType;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.Difficulty;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.SwingAnimation;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * Takes VeinMiner's two pairs of store pictures: a jungle tree and an iron vein, before and after.
 */
@SuppressWarnings("UnstableApiUsage") // Fabric marks its client GameTest API experimental
public final class VeinMinerNaturalGallery implements FabricClientGameTest {
    // The places are picked for the cliff-open-lush-arc world in gallery-worlds.json.
    private static final GalleryView JUNGLE =
            new GalleryView(-82.5D, 128.0D, -189.5D, 45.0F, -5.0F);
    private static final GalleryView CAVE = new GalleryView(64.5D, -16.0D, -47.5D, 180.0F, -3.0F);
    private static final BlockPos CAVE_WALL = new BlockPos(64, -14, -57);

    private static final int FRIENDS = 4;
    private static final int SWING_TICKS = 2;
    private static final int LIGHT_TICKS = 10;
    private static final int TREE_DROP_TICKS = 68;
    private static final int CAVE_DROP_TICKS = 45;
    private static final int LANDING_TIMEOUT_TICKS = 80;
    private static final double GROUND_MARGIN = 3.5D;
    private static final AABB DROP_AREA = AABB.ofSize(Vec3.ZERO, 28.0D, 48.0D, 28.0D);

    private NaturalGallery gallery;
    private JungleTree tree;
    private List<Vec3> jungleSpots;
    private CaveVein vein;
    private List<Vec3> caveSpots;

    @Override
    public void runTest(final ClientGameTestContext context) {
        NaturalGallery.run(context, Difficulty.PEACEFUL, this::prepare, this::takePictures);
    }

    private GalleryView prepare(final ServerLevel level) {
        enableVeinMining();
        this.tree = JungleTree.at(level, -92, -182, JUNGLE.yaw(), JUNGLE.pitch());
        this.jungleSpots =
                List.of(
                        this.tree.standingAt(level, 2.1D, -1.8D),
                        this.tree.standingAt(level, 2.6D, -4.3D),
                        this.tree.standingAt(level, 2.9D, 2.6D),
                        this.tree.standingAt(level, 1.6D, 4.6D));
        this.tree.trimBrush(level, JUNGLE.position(), this.jungleSpots);

        final List<BlockPos> floors =
                Stream.of(
                                CAVE_WALL.offset(-1, -2, 2),
                                CAVE_WALL.offset(-3, -2, 2),
                                CAVE_WALL.offset(2, -2, 3),
                                CAVE_WALL.offset(4, -2, 2))
                        .map(near -> CaveVein.floorNear(level, near))
                        .toList();
        this.vein = CaveVein.build(level, CAVE_WALL, floors.getFirst());
        this.caveSpots = floors.stream().map(Vec3::atBottomCenterOf).toList();
        return JUNGLE;
    }

    private static void enableVeinMining() {
        final VeinMinerConfig config = VeinMinerConfigManager.getConfig();
        config.enableVeinMining = true;
        config.defaultActivationMode = EnumActivationMode.WHILE_SNEAKING;
        config.adjacencyMode = EnumAdjacencyMode.FACES_EDGES_CORNERS;
        config.maxOreBlocks = VeinMinerConfig.DEFAULT_MAX_ORE_BLOCKS;
        config.maxTreeBlocks = VeinMinerConfig.DEFAULT_MAX_TREE_BLOCKS;
        config.betterOreVeinMining = true;
        config.betterTreeVeinMining = true;
        config.fastLeafDecayEnabled = true;
        config.leafDecaySpeedMultiplier = VeinMinerConfig.DEFAULT_LEAF_DECAY_SPEED_MULTIPLIER;
        config.whitelist.clear();
        config.deniedBlocks.clear();
        config.deniedTags.clear();
        config.allowedTags =
                new LinkedHashSet<>(
                        List.of(
                                VeinMinerConfig.ORE_CATEGORY_TAG.location().toString(),
                                VeinMinerConfig.TREE_CATEGORY_TAG.location().toString()));
    }

    private void takePictures(final NaturalGallery session) {
        this.gallery = session;
        final List<GameProfile> friends = this.gallery.roster().friends();
        if (this.gallery.wants("01-jungle-tree-before")) {
            final Pair pair = this.jungleTree(this.gallery.join(friends.subList(0, FRIENDS)));
            this.mine(pair, false);
            this.mine(pair, true);
        }
        if (this.gallery.wants("03-iron-vein-before")) {
            this.gallery.dismissBots();
            final Pair pair =
                    this.ironVein(this.gallery.join(friends.subList(FRIENDS, 2 * FRIENDS)));
            this.mine(pair, false);
            this.mine(pair, true);
        }
    }

    private Pair jungleTree(final List<GalleryBot> friends) {
        final Vec3 trunk = this.tree.trunk().position();
        final BlockPos firstLog = this.tree.firstLog(JUNGLE.position());
        return new Pair(
                "01-jungle-tree-before",
                "02-jungle-tree-after",
                JUNGLE,
                friends,
                this.jungleSpots,
                level ->
                        List.of(
                                worker(
                                                Items.DIAMOND_CHESTPLATE,
                                                Items.IRON_LEGGINGS,
                                                Items.DIAMOND_BOOTS,
                                                efficient(level, Items.DIAMOND_AXE))
                                        .offhand(Items.SHIELD),
                                worker(
                                                Items.IRON_CHESTPLATE,
                                                Items.IRON_LEGGINGS,
                                                Items.IRON_BOOTS,
                                                new ItemStack(Items.IRON_AXE))
                                        .offhand(Items.SHIELD),
                                explorer(),
                                worker(
                                        Items.DIAMOND_CHESTPLATE,
                                        Items.DIAMOND_LEGGINGS,
                                        Items.IRON_BOOTS,
                                        new ItemStack(Items.DIAMOND_SWORD))),
                VeinMinerNaturalGallery::lumberjack,
                firstLog,
                this.tree.logs(),
                trunk.add(0.0D, 13.0D, 0.0D),
                trunk,
                TREE_DROP_TICKS,
                level -> {
                    final int logs = countDrops(level, trunk, Items.JUNGLE_LOG);
                    ClientGameTestScenes.require(
                            logs >= 40, "Expected the tree's logs on the ground, found " + logs);
                    drops(level, trunk).forEach(Entity::discard);
                    this.tree.scatterDrops(level, logs, this.jungleSpots);
                    return trunk.add(0.0D, 0.35D, 0.0D);
                });
    }

    private Pair ironVein(final List<GalleryBot> friends) {
        final Vec3 middle = Vec3.atCenterOf(this.vein.wall());
        return new Pair(
                "03-iron-vein-before",
                "04-iron-vein-after",
                CAVE,
                friends,
                this.caveSpots,
                level ->
                        List.of(
                                worker(
                                                Items.DIAMOND_CHESTPLATE,
                                                Items.DIAMOND_LEGGINGS,
                                                Items.IRON_BOOTS,
                                                efficient(level, Items.DIAMOND_PICKAXE))
                                        .offhand(Items.TORCH),
                                GalleryKit.wearing(
                                                Items.IRON_HELMET,
                                                Items.IRON_CHESTPLATE,
                                                Items.IRON_LEGGINGS,
                                                Items.IRON_BOOTS)
                                        .hotbar(fullHotbar(new ItemStack(Items.IRON_SWORD)))
                                        .backpack(fullBackpack())
                                        .offhand(Items.SHIELD),
                                explorer(),
                                worker(
                                                Items.IRON_CHESTPLATE,
                                                Items.DIAMOND_LEGGINGS,
                                                Items.IRON_BOOTS,
                                                new ItemStack(Items.IRON_PICKAXE))
                                        .offhand(Items.SHIELD)),
                VeinMinerNaturalGallery::caver,
                this.vein.firstOre(),
                this.vein.blocks(),
                middle,
                middle,
                CAVE_DROP_TICKS,
                level -> {
                    final int iron = countDrops(level, middle, Items.RAW_IRON);
                    final int blocks = countDrops(level, middle, Items.RAW_IRON_BLOCK);
                    ClientGameTestScenes.require(
                            iron >= 28 && blocks >= 3,
                            "Expected the vein's drops on the floor, found "
                                    + iron
                                    + " raw iron and "
                                    + blocks
                                    + " blocks");
                    return drops(level, middle)
                            .filter(drop -> drop.getItem().is(Items.RAW_IRON))
                            .map(Entity::position)
                            .reduce(Vec3::add)
                            .orElseThrow()
                            .scale(
                                    1.0D
                                            / drops(level, middle)
                                                    .filter(
                                                            drop ->
                                                                    drop.getItem()
                                                                            .is(Items.RAW_IRON))
                                                    .count())
                            .add(0.0D, 0.25D, 0.0D);
                });
    }

    private void mine(final Pair pair, final boolean enabled) {
        final ClientGameTestContext context = this.gallery.context();
        final GalleryView view = pair.view();
        final List<Vec3> spots = pair.spots();
        final Vec3 block = Vec3.atCenterOf(pair.firstBlock());
        this.gallery.onServer(
                viewer -> {
                    final ServerLevel level = viewer.level();
                    VeinMinerConfigManager.getConfig().enableVeinMining = enabled;
                    drops(level, pair.middle()).forEach(Entity::discard);
                    viewer.setGameMode(GameType.SURVIVAL);
                    pair.viewerKit().apply(level).equip(viewer);
                    view.place(viewer);
                    final List<GalleryKit> kits = pair.kits().apply(level);
                    for (int i = 0; i < FRIENDS; i++) {
                        kits.get(i).equip(pair.player(i));
                    }
                    stand(pair.player(0), spots.get(0), block, Pose.CROUCHING, true);
                    for (int i = 1; i < FRIENDS; i++) {
                        stand(pair.player(i), spots.get(i), pair.sight(), Pose.STANDING, true);
                    }
                });
        this.gallery.look(view, CameraType.FIRST_PERSON);
        this.gallery.waitForHands();
        this.gallery.settle();
        context.waitTicks(LIGHT_TICKS);
        final BlockState first =
                this.gallery
                        .server()
                        .computeOnServer(
                                server -> server.overworld().getBlockState(pair.firstBlock()));
        this.gallery.onServer(viewer -> breakFirstBlock(viewer.level(), pair, enabled));
        context.waitTicks(pair.dropTicks());
        ClientGameTestWaits.waitForServer(
                context,
                this.gallery.server(),
                server ->
                        drops(server.overworld(), pair.middle())
                                .allMatch(
                                        drop ->
                                                drop.onGround()
                                                        || drop.getY()
                                                                <= view.position().y
                                                                        + GROUND_MARGIN),
                LANDING_TIMEOUT_TICKS,
                "the drops land on the ground");
        this.gallery.onServer(
                viewer -> {
                    final Vec3 loot =
                            enabled
                                    ? pair.collect().apply(viewer.level())
                                    : onlyDrop(viewer.level(), pair);
                    stand(pair.player(0), spots.get(0), loot, Pose.STANDING, true);
                    stand(pair.player(2), spots.get(2), loot, Pose.CROUCHING, true);
                    jump(pair.player(1), spots.get(1), 0.78D, loot);
                    jump(pair.player(3), spots.get(3), 1.06D, loot);
                    swing(pair.player(1));
                    swing(pair.player(3));
                });
        this.capture(enabled ? pair.after() : pair.before(), view);
        if (!enabled) {
            this.gallery.onServer(
                    viewer -> viewer.level().setBlockAndUpdate(pair.firstBlock(), first));
        }
    }

    private static Vec3 onlyDrop(final ServerLevel level, final Pair pair) {
        final List<ItemEntity> found = drops(level, pair.middle()).toList();
        ClientGameTestScenes.require(
                found.size() == 1, "One block must drop one item, found " + found);
        return found.getFirst().position();
    }

    private void capture(final String name, final GalleryView view) {
        this.gallery.context().waitTicks(SWING_TICKS);
        this.gallery.turnClient(view);
        this.gallery.clearHud();
        this.gallery.requireViewer(view);
        this.gallery.capture(name);
    }

    private static void breakFirstBlock(
            final ServerLevel level, final Pair pair, final boolean enabled) {
        final ServerPlayer miner = pair.player(0);
        ClientGameTestScenes.require(
                miner.isShiftKeyDown() && miner.gameMode.destroyBlock(pair.firstBlock()),
                "The sneaking miner must break " + pair.firstBlock());
        final List<BlockPos> left =
                pair.blocks().stream().filter(pos -> !level.getBlockState(pos).isAir()).toList();
        ClientGameTestScenes.require(
                left.size() == (enabled ? 0 : pair.blocks().size() - 1),
                "With vein mining "
                        + enabled
                        + ", "
                        + left.size()
                        + " blocks of the vein are left");
        stand(miner, pair.spots().getFirst(), pair.middle(), Pose.STANDING, true);
    }

    private static void jump(
            final ServerPlayer player, final Vec3 spot, final double height, final Vec3 target) {
        stand(player, spot.add(0.0D, height, 0.0D), target, Pose.STANDING, false);
    }

    private static void stand(
            final ServerPlayer player,
            final Vec3 spot,
            final Vec3 target,
            final Pose pose,
            final boolean onGround) {
        player.setGameMode(GameType.SURVIVAL);
        player.setShiftKeyDown(pose == Pose.CROUCHING);
        player.setPose(pose);
        new GalleryView(
                        spot,
                        GalleryView.yawTowards(spot, target),
                        GalleryView.pitchTowards(
                                spot.add(0.0D, player.getEyeHeight(pose), 0.0D), target))
                .place(player);
        player.setOnGround(onGround);
    }

    /** Swings for joy, unless a sword would make it a hit on a friend. */
    private static void swing(final ServerPlayer player) {
        if (player.getMainHandItem().is(ItemTags.SWORDS)) {
            return;
        }
        player.swing(InteractionHand.MAIN_HAND, SwingAnimation.DEFAULT, true);
    }

    private static Stream<ItemEntity> drops(final ServerLevel level, final Vec3 middle) {
        return ClientGameTestScenes.droppedItems(level, DROP_AREA.move(middle)).stream();
    }

    private static int countDrops(final ServerLevel level, final Vec3 middle, final Item item) {
        return drops(level, middle)
                .map(ItemEntity::getItem)
                .filter(stack -> stack.is(item))
                .mapToInt(ItemStack::getCount)
                .sum();
    }

    private static GalleryKit explorer() {
        return worker(
                        Items.DIAMOND_CHESTPLATE,
                        Items.IRON_LEGGINGS,
                        Items.DIAMOND_BOOTS,
                        new ItemStack(Items.DIAMOND_PICKAXE))
                .offhand(Items.TORCH);
    }

    /** Has a full inventory, so nobody picks up the drops. */
    private static GalleryKit worker(
            final Item chestplate, final Item leggings, final Item boots, final ItemStack tool) {
        return GalleryKit.wearing(null, chestplate, leggings, boots)
                .hotbar(fullHotbar(tool))
                .backpack(fullBackpack());
    }

    private static ItemStack[] fullHotbar(final ItemStack held) {
        final ItemStack[] hotbar = new ItemStack[Inventory.getSelectionSize()];
        Arrays.fill(hotbar, new ItemStack(Items.COBBLESTONE, 64));
        hotbar[0] = held;
        return hotbar;
    }

    private static ItemStack[] fullBackpack() {
        final ItemStack[] backpack =
                new ItemStack[Inventory.INVENTORY_SIZE - Inventory.getSelectionSize()];
        Arrays.fill(backpack, new ItemStack(Items.COBBLESTONE, 64));
        return backpack;
    }

    private static GalleryKit lumberjack(final ServerLevel level) {
        return GalleryKit.wearing(
                        Items.IRON_HELMET,
                        Items.IRON_CHESTPLATE,
                        Items.IRON_LEGGINGS,
                        Items.IRON_BOOTS)
                .hotbar(
                        worn(new ItemStack(Items.IRON_SWORD), 42),
                        worn(efficient(level, Items.IRON_AXE), 29),
                        worn(new ItemStack(Items.IRON_SHOVEL), 15),
                        worn(new ItemStack(Items.IRON_PICKAXE), 61),
                        new ItemStack(Items.COOKED_BEEF, 19),
                        new ItemStack(Items.GOLDEN_APPLE, 3),
                        new ItemStack(Items.LAVA_BUCKET),
                        new ItemStack(Items.COBBLESTONE, 43),
                        new ItemStack(Items.WATER_BUCKET))
                .selected(1)
                .vitals(18.0F, 17, 14, 0.42F, 0.0F);
    }

    private static GalleryKit caver(final ServerLevel level) {
        final ItemStack sword =
                ClientGameTestScenes.enchanted(
                        level, Items.DIAMOND_SWORD, Enchantments.SHARPNESS, 4);
        ClientGameTestScenes.enchant(level, sword, Enchantments.UNBREAKING, 3);
        return GalleryKit.wearing(
                        Items.DIAMOND_HELMET,
                        Items.DIAMOND_CHESTPLATE,
                        Items.DIAMOND_LEGGINGS,
                        Items.IRON_BOOTS)
                .hotbar(
                        worn(sword, 88),
                        new ItemStack(Items.FISHING_ROD),
                        new ItemStack(Items.BOW),
                        worn(efficient(level, Items.DIAMOND_PICKAXE), 143),
                        new ItemStack(Items.GOLDEN_CARROT, 34),
                        new ItemStack(Items.GOLDEN_APPLE, 7),
                        new ItemStack(Items.LAVA_BUCKET),
                        new ItemStack(Items.COBBLED_DEEPSLATE, 52),
                        new ItemStack(Items.WATER_BUCKET))
                .selected(3)
                .vitals(20.0F, 19, 31, 0.76F, 4.0F);
    }

    private static ItemStack efficient(final ServerLevel level, final Item tool) {
        final ItemStack stack =
                ClientGameTestScenes.enchanted(level, tool, Enchantments.EFFICIENCY, 5);
        ClientGameTestScenes.enchant(level, stack, Enchantments.UNBREAKING, 3);
        return stack;
    }

    private static ItemStack worn(final ItemStack stack, final int damage) {
        stack.setDamageValue(damage);
        return stack;
    }

    /** The first friend mines; {@code collect} checks the drops and returns where to look. */
    private record Pair(
            String before,
            String after,
            GalleryView view,
            List<GalleryBot> friends,
            List<Vec3> spots,
            Function<ServerLevel, List<GalleryKit>> kits,
            Function<ServerLevel, GalleryKit> viewerKit,
            BlockPos firstBlock,
            List<BlockPos> blocks,
            Vec3 sight,
            Vec3 middle,
            int dropTicks,
            Function<ServerLevel, Vec3> collect) {
        private ServerPlayer player(final int friend) {
            return this.friends.get(friend).player();
        }
    }
}
