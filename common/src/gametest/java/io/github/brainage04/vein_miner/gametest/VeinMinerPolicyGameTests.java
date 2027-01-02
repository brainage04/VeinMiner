package io.github.brainage04.vein_miner.gametest;

import static io.github.brainage04.vein_miner.gametest.VeinMinerTestFixtures.ORIGIN;
import static io.github.brainage04.vein_miner.gametest.VeinMinerTestFixtures.allowBlock;
import static io.github.brainage04.vein_miner.gametest.VeinMinerTestFixtures.configureOreMining;
import static io.github.brainage04.vein_miner.gametest.VeinMinerTestFixtures.countWorldItem;
import static io.github.brainage04.vein_miner.gametest.VeinMinerTestFixtures.createPlayer;
import static io.github.brainage04.vein_miner.gametest.VeinMinerTestFixtures.destroyOrigin;
import static io.github.brainage04.vein_miner.gametest.VeinMinerTestFixtures.moveEastBorderTo;
import static io.github.brainage04.vein_miner.gametest.VeinMinerTestFixtures.prepareVeinMiner;
import static io.github.brainage04.vein_miner.gametest.VeinMinerTestFixtures.resetPlayer;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import io.github.brainage04.brainagelib.gametest.GameTestPlayer;
import io.github.brainage04.brainagelib.help.ServerModHelpRegistry;
import io.github.brainage04.vein_miner.VeinMiner;
import io.github.brainage04.vein_miner.config.EnumAdjacencyMode;
import io.github.brainage04.vein_miner.config.VeinMinerConfig;
import io.github.brainage04.vein_miner.config.VeinMinerConfigManager;
import io.github.brainage04.vein_miner.gametest.VeinMinerTestFixtures.ConfigSnapshot;
import io.github.brainage04.vein_miner.gametest.VeinMinerTestFixtures.IBreakInterference;
import io.github.brainage04.vein_miner.leaf.LeafDecayRateHandler;
import io.github.brainage04.vein_miner.player.VeinMinerPlayerSettings;
import io.github.brainage04.vein_miner.vein.VeinMiningHandler;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.SectionPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerChunkCache;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.TicketType;
import net.minecraft.stats.Stats;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.phys.AABB;

/** Server selection, limits, costs and settings storage, registered by both loaders. */
public final class VeinMinerPolicyGameTests {
    private static final int FAR_CHUNK_OFFSET = 1000;
    private static final int CHUNK_CASE_SPACING = 8;
    // Loads its chunk and expires on its own 20 ticks later (TicketType.java:17), so a failed
    // case cannot keep chunks loaded.
    private static final TicketType CHUNK_CASE_TICKET = TicketType.PLAYER_SPAWN;

    private VeinMinerPolicyGameTests() {}

    public static void faceAdjacencyLeavesDiagonalOreIntact(final GameTestHelper helper) {
        final VeinMinerConfig config = VeinMinerConfigManager.getConfig();
        final ConfigSnapshot snapshot = new ConfigSnapshot(config);
        final ServerPlayer player = createPlayer(helper, Items.DIAMOND_PICKAXE);
        try {
            configureOreMining(config, 2);
            config.adjacencyMode = EnumAdjacencyMode.FACES;
            final BlockPos diagonal = ORIGIN.east().above();
            helper.setBlock(ORIGIN, Blocks.DIAMOND_ORE);
            helper.setBlock(diagonal, Blocks.DIAMOND_ORE);

            destroyOrigin(helper, player);

            helper.assertBlockNotPresent(Blocks.DIAMOND_ORE, ORIGIN);
            helper.assertBlockPresent(Blocks.DIAMOND_ORE, diagonal);
        } finally {
            snapshot.restore(config);
            resetPlayer(player);
        }
        helper.succeed();
    }

    public static void categoryLimitCapsConnectedOreCount(final GameTestHelper helper) {
        final VeinMinerConfig config = VeinMinerConfigManager.getConfig();
        final ConfigSnapshot snapshot = new ConfigSnapshot(config);
        final ServerPlayer player = createPlayer(helper, Items.DIAMOND_PICKAXE);
        try {
            configureOreMining(config, 2);
            helper.setBlock(ORIGIN, Blocks.DIAMOND_ORE);
            helper.setBlock(ORIGIN.east(), Blocks.DIAMOND_ORE);
            helper.setBlock(ORIGIN.east(2), Blocks.DIAMOND_ORE);

            destroyOrigin(helper, player);

            helper.assertBlockNotPresent(Blocks.DIAMOND_ORE, ORIGIN);
            helper.assertBlockNotPresent(Blocks.DIAMOND_ORE, ORIGIN.east());
            helper.assertBlockPresent(Blocks.DIAMOND_ORE, ORIGIN.east(2));
        } finally {
            snapshot.restore(config);
            resetPlayer(player);
        }
        helper.succeed();
    }

    public static void blocksBeyondTheWorldBorderAreNotMined(final GameTestHelper helper) {
        final VeinMinerConfig config = VeinMinerConfigManager.getConfig();
        final ConfigSnapshot snapshot = new ConfigSnapshot(config);
        final ServerPlayer player = createPlayer(helper, Items.DIAMOND_PICKAXE);
        Runnable restoreBorder = () -> {};
        try {
            configureOreMining(config, 4);
            helper.setBlock(ORIGIN, Blocks.DIAMOND_ORE);
            helper.setBlock(ORIGIN.east(), Blocks.DIAMOND_ORE);
            helper.setBlock(ORIGIN.east(2), Blocks.DIAMOND_ORE);
            helper.setBlock(ORIGIN.east(3), Blocks.DIAMOND_ORE);
            restoreBorder = moveEastBorderTo(helper, ORIGIN.east(2));

            destroyOrigin(helper, player);

            helper.assertBlockNotPresent(Blocks.DIAMOND_ORE, ORIGIN);
            helper.assertBlockNotPresent(Blocks.DIAMOND_ORE, ORIGIN.east());
            helper.assertBlockPresent(Blocks.DIAMOND_ORE, ORIGIN.east(2));
            helper.assertBlockPresent(Blocks.DIAMOND_ORE, ORIGIN.east(3));
        } finally {
            restoreBorder.run();
            snapshot.restore(config);
            resetPlayer(player);
        }
        helper.succeed();
    }

    public static void borderMovedDuringTheVeinStopsTheVeinThere(
            final GameTestHelper helper, final IBreakInterference interference) {
        final VeinMinerConfig config = VeinMinerConfigManager.getConfig();
        final ConfigSnapshot snapshot = new ConfigSnapshot(config);
        final ServerPlayer player = createPlayer(helper, Items.DIAMOND_PICKAXE);
        final Runnable[] restoreBorder = {() -> {}};
        try {
            configureOreMining(config, 3);
            helper.setBlock(ORIGIN, Blocks.DIAMOND_ORE);
            helper.setBlock(ORIGIN.east(), Blocks.DIAMOND_ORE);
            helper.setBlock(ORIGIN.east(2), Blocks.DIAMOND_ORE);
            interference.runBefore(
                    helper.absolutePos(ORIGIN.east()),
                    () -> restoreBorder[0] = moveEastBorderTo(helper, ORIGIN.east(2)));

            destroyOrigin(helper, player);

            helper.assertBlockNotPresent(Blocks.DIAMOND_ORE, ORIGIN);
            helper.assertBlockNotPresent(Blocks.DIAMOND_ORE, ORIGIN.east());
            helper.assertBlockPresent(Blocks.DIAMOND_ORE, ORIGIN.east(2));
        } finally {
            interference.stop();
            restoreBorder[0].run();
            snapshot.restore(config);
            resetPlayer(player);
        }
        helper.succeed();
    }

    public static void refusedExtraBlockStaysWhileTheRestIsMined(
            final GameTestHelper helper, final IBreakInterference interference) {
        final VeinMinerConfig config = VeinMinerConfigManager.getConfig();
        final ConfigSnapshot snapshot = new ConfigSnapshot(config);
        // A joined player: Fabric answers a refused break with a block update to its connection.
        final GameTestPlayer joined = GameTestPlayer.mock(helper, GameType.SURVIVAL);
        final ServerPlayer player = joined.player();
        prepareVeinMiner(player, new ItemStack(Items.DIAMOND_PICKAXE));
        try {
            configureOreMining(config, 3);
            helper.setBlock(ORIGIN, Blocks.DIAMOND_ORE);
            helper.setBlock(ORIGIN.east(), Blocks.DIAMOND_ORE);
            helper.setBlock(ORIGIN.west(), Blocks.DIAMOND_ORE);
            interference.refuseAt(helper.absolutePos(ORIGIN.east()));

            destroyOrigin(helper, player);

            helper.assertBlockNotPresent(Blocks.DIAMOND_ORE, ORIGIN);
            helper.assertBlockPresent(Blocks.DIAMOND_ORE, ORIGIN.east());
            helper.assertBlockNotPresent(Blocks.DIAMOND_ORE, ORIGIN.west());
        } finally {
            interference.stop();
            snapshot.restore(config);
            resetPlayer(player);
            joined.close();
        }
        helper.succeed();
    }

    public static void originStillPresentMinesNoVein(final GameTestHelper helper) {
        final VeinMinerConfig config = VeinMinerConfigManager.getConfig();
        final ConfigSnapshot snapshot = new ConfigSnapshot(config);
        final ServerPlayer player = createPlayer(helper, Items.DIAMOND_PICKAXE);
        try {
            configureOreMining(config, 3);
            helper.setBlock(ORIGIN, Blocks.DIAMOND_ORE);
            helper.setBlock(ORIGIN.east(), Blocks.DIAMOND_ORE);
            final BlockPos originAbs = helper.absolutePos(ORIGIN);
            VeinMiningHandler.duringBlockBreak(
                    player,
                    originAbs,
                    () ->
                            VeinMiningHandler.beforeBlockBreak(
                                    helper.getLevel(),
                                    player,
                                    originAbs,
                                    helper.getBlockState(ORIGIN),
                                    null));
            helper.assertBlockPresent(Blocks.DIAMOND_ORE, ORIGIN);
            helper.assertBlockPresent(Blocks.DIAMOND_ORE, ORIGIN.east());
        } finally {
            snapshot.restore(config);
            resetPlayer(player);
        }
        helper.succeed();
    }

    public static void listenerBreaksDoNotStartVeinsOrInheritCosts(
            final GameTestHelper helper, final IBreakInterference interference) {
        final VeinMinerConfig config = VeinMinerConfigManager.getConfig();
        final ConfigSnapshot snapshot = new ConfigSnapshot(config);
        final ServerPlayer player = createPlayer(helper, Items.DIAMOND_PICKAXE);
        try {
            configureOreMining(config, 2);
            config.durabilityCostPerBlock = 3;
            final BlockPos nested = ORIGIN.south(2);
            final float saturation = player.getFoodData().getSaturationLevel();
            for (BlockPos trigger : List.of(ORIGIN, ORIGIN.east())) {
                config.exhaustionCostPerBlock = trigger.equals(ORIGIN) ? 0.0F : 2.0F;
                final ItemStack pickaxe = new ItemStack(Items.DIAMOND_PICKAXE);
                player.setItemInHand(InteractionHand.MAIN_HAND, pickaxe);
                for (BlockPos pos : List.of(ORIGIN, ORIGIN.east(), nested, nested.east())) {
                    helper.setBlock(pos, Blocks.DIAMOND_ORE);
                }
                interference.runBefore(
                        helper.absolutePos(trigger),
                        () -> player.gameMode.destroyBlock(helper.absolutePos(nested)));
                destroyOrigin(helper, player);
                helper.assertBlockNotPresent(Blocks.DIAMOND_ORE, ORIGIN.east());
                helper.assertBlockNotPresent(Blocks.DIAMOND_ORE, nested);
                helper.assertBlockPresent(Blocks.DIAMOND_ORE, nested.east());
                helper.assertValueEqual(pickaxe.getDamageValue(), 5, "two vanilla and one extra");
                player.getFoodData().tick(player);
            }
            // Charging the nested break another 2 would cross the exhaustion threshold.
            helper.assertValueEqual(
                    player.getFoodData().getSaturationLevel(), saturation, "saturation");
            helper.assertEntityPresent(EntityTypes.EXPERIENCE_ORB);
            helper.succeedWhen(
                    () ->
                            helper.assertValueEqual(
                                    countWorldItem(helper, Items.DIAMOND), 6, "drops"));
        } finally {
            interference.stop();
            snapshot.restore(config);
            resetPlayer(player);
        }
    }

    public static void policyChangesStopQueuedBreaks(
            final GameTestHelper helper, final IBreakInterference interference) {
        final VeinMinerConfig config = VeinMinerConfigManager.getConfig();
        final ConfigSnapshot snapshot = new ConfigSnapshot(config);
        final ServerPlayer player = createPlayer(helper, Items.DIAMOND_PICKAXE);
        try {
            for (Runnable revoke :
                    List.<Runnable>of(
                            () -> config.enableVeinMining = false,
                            () -> config.durabilityCostPerBlock = 0,
                            () -> config.exhaustionCostPerBlock = 4.0F,
                            () -> VeinMinerPlayerSettings.setEnabled(player, false),
                            () -> config.deniedTags.add("vein_miner:ores"))) {
                configureOreMining(config, 3);
                VeinMinerPlayerSettings.setEnabled(player, true);
                for (int i = 0; i < 3; i++) {
                    helper.setBlock(ORIGIN.east(i), Blocks.DIAMOND_ORE);
                }
                interference.runBefore(helper.absolutePos(ORIGIN.east()), revoke);
                destroyOrigin(helper, player);
                helper.assertBlockNotPresent(Blocks.DIAMOND_ORE, ORIGIN.east());
                helper.assertBlockPresent(Blocks.DIAMOND_ORE, ORIGIN.east(2));
            }
        } finally {
            interference.stop();
            snapshot.restore(config);
            resetPlayer(player);
        }
        helper.succeed();
    }

    public static void bareHandVeinStopsOnToolChange(
            final GameTestHelper helper, final IBreakInterference interference) {
        final VeinMinerConfig config = VeinMinerConfigManager.getConfig();
        final ConfigSnapshot snapshot = new ConfigSnapshot(config);
        final ServerPlayer player = createPlayer(helper, GameType.SURVIVAL, ItemStack.EMPTY);
        try {
            configureOreMining(config, 3);
            allowBlock(config, Blocks.OAK_LOG);
            config.maxTreeBlocks = 3;
            for (int i = 0; i < 3; i++) {
                helper.setBlock(ORIGIN.east(i), Blocks.OAK_LOG);
            }
            interference.runBefore(
                    helper.absolutePos(ORIGIN.east()),
                    () ->
                            player.setItemInHand(
                                    InteractionHand.MAIN_HAND, new ItemStack(Items.DIAMOND_AXE)));
            destroyOrigin(helper, player);
            helper.assertBlockNotPresent(Blocks.OAK_LOG, ORIGIN.east());
            helper.assertBlockPresent(Blocks.OAK_LOG, ORIGIN.east(2));
        } finally {
            interference.stop();
            snapshot.restore(config);
            resetPlayer(player);
        }
        helper.succeed();
    }

    public static void allowedTagCannotMineBedrockInSurvival(final GameTestHelper helper) {
        final VeinMinerConfig config = VeinMinerConfigManager.getConfig();
        final ConfigSnapshot snapshot = new ConfigSnapshot(config);
        final ServerPlayer player = createPlayer(helper, Items.DIAMOND_PICKAXE);
        try {
            configureOreMining(config, 4);
            config.maxOtherBlocks = 4;
            config.allowedTags.add("minecraft:dragon_immune");
            helper.setBlock(ORIGIN, Blocks.OBSIDIAN);
            helper.setBlock(ORIGIN.west(), Blocks.CRYING_OBSIDIAN);
            helper.setBlock(ORIGIN.east(), Blocks.BEDROCK);
            helper.setBlock(ORIGIN.east(2), Blocks.OBSIDIAN);
            destroyOrigin(helper, player);
            helper.assertBlockNotPresent(Blocks.CRYING_OBSIDIAN, ORIGIN.west());
            helper.assertBlockPresent(Blocks.BEDROCK, ORIGIN.east());
            helper.assertBlockPresent(Blocks.OBSIDIAN, ORIGIN.east(2));
            helper.assertValueEqual(player.getMainHandItem().getDamageValue(), 2, "tool wear");
        } finally {
            snapshot.restore(config);
            resetPlayer(player);
        }
        helper.succeed();
    }

    public static void creativeDoesNotSpendDurabilityOrDropLoot(final GameTestHelper helper) {
        final VeinMinerConfig config = VeinMinerConfigManager.getConfig();
        final ConfigSnapshot snapshot = new ConfigSnapshot(config);
        final ItemStack tool = new ItemStack(Items.DIAMOND_PICKAXE);
        tool.setDamageValue(tool.getMaxDamage() - 1);
        final ServerPlayer player = createPlayer(helper, GameType.CREATIVE, tool);
        try {
            configureOreMining(config, 2);
            helper.setBlock(ORIGIN, Blocks.DIAMOND_ORE);
            helper.setBlock(ORIGIN.east(), Blocks.DIAMOND_ORE);
            destroyOrigin(helper, player);
            helper.assertBlockNotPresent(Blocks.DIAMOND_ORE, ORIGIN.east());
            helper.assertValueEqual(tool.getDamageValue(), tool.getMaxDamage() - 1, "tool wear");
            helper.assertEntityNotPresent(EntityTypes.ITEM);
            helper.assertEntityNotPresent(EntityTypes.EXPERIENCE_ORB);
        } finally {
            snapshot.restore(config);
            resetPlayer(player);
        }
        helper.succeed();
    }

    public static void bareHandLogsAndExplicitlyAllowedLeavesVeinMine(final GameTestHelper helper) {
        final VeinMinerConfig config = VeinMinerConfigManager.getConfig();
        final ConfigSnapshot snapshot = new ConfigSnapshot(config);
        final ServerPlayer player = createPlayer(helper, GameType.SURVIVAL, ItemStack.EMPTY);
        final int randomTickSpeed =
                helper.getLevel().getGameRules().get(GameRules.RANDOM_TICK_SPEED);
        try {
            configureOreMining(config, 4);
            config.whitelist.clear();
            config.allowedTags.clear();
            config.allowedTags.add(VeinMinerConfig.TREE_CATEGORY_TAG.location().toString());
            config.betterTreeVeinMining = true;
            helper.setBlock(ORIGIN, Blocks.OAK_LOG);
            helper.setBlock(ORIGIN.east(), Blocks.OAK_LOG);
            destroyOrigin(helper, player);
            helper.assertBlockNotPresent(Blocks.OAK_LOG, ORIGIN);
            helper.assertBlockNotPresent(Blocks.OAK_LOG, ORIGIN.east());

            config.allowedTags.clear();
            config.whitelist.clear();
            config.maxOtherBlocks = 4;
            config.fastLeafDecayEnabled = false;
            allowBlock(config, Blocks.OAK_LEAVES);
            helper.getLevel()
                    .getGameRules()
                    .set(GameRules.RANDOM_TICK_SPEED, 0, helper.getLevel().getServer());
            final BlockState leaves =
                    Blocks.OAK_LEAVES
                            .defaultBlockState()
                            .setValue(BlockStateProperties.PERSISTENT, false)
                            .setValue(BlockStateProperties.DISTANCE, LeavesBlock.DECAY_DISTANCE);
            helper.setBlock(ORIGIN, leaves);
            helper.setBlock(ORIGIN.east(), leaves);
            destroyOrigin(helper, player);
            helper.assertBlockNotPresent(Blocks.OAK_LEAVES, ORIGIN);
            helper.assertBlockNotPresent(Blocks.OAK_LEAVES, ORIGIN.east());
        } finally {
            helper.getLevel()
                    .getGameRules()
                    .set(
                            GameRules.RANDOM_TICK_SPEED,
                            randomTickSpeed,
                            helper.getLevel().getServer());
            snapshot.restore(config);
            resetPlayer(player);
        }
        helper.succeed();
    }

    /**
     * Blocks one allowed tag holds break as one vein, up to the limit for other blocks. A block
     * allowed by name matches itself only, and an ore in the same tag keeps to its own family.
     */
    public static void blocksOfOneAllowedTagBreakTogether(final GameTestHelper helper) {
        final VeinMinerConfig config = VeinMinerConfigManager.getConfig();
        final ConfigSnapshot snapshot = new ConfigSnapshot(config);
        final ServerPlayer player = createPlayer(helper, Items.DIAMOND_PICKAXE);
        try {
            configureOreMining(config, 8);
            config.maxOtherBlocks = 4;
            config.whitelist.clear();
            config.allowedTags.clear();
            config.allowedTags.add(BlockTags.MINEABLE_WITH_PICKAXE.location().toString());
            mineRow(helper, player, Blocks.STONE, Blocks.ANDESITE, Blocks.STONE);
            helper.assertBlockNotPresent(Blocks.ANDESITE, ORIGIN.east());
            helper.assertBlockNotPresent(Blocks.STONE, ORIGIN.east(2));

            mineRow(helper, player, Blocks.STONE, Blocks.DIAMOND_ORE, Blocks.STONE);
            helper.assertBlockPresent(Blocks.DIAMOND_ORE, ORIGIN.east());
            mineRow(helper, player, Blocks.DIAMOND_ORE, Blocks.STONE, Blocks.DIAMOND_ORE);
            helper.assertBlockPresent(Blocks.STONE, ORIGIN.east());

            config.maxOtherBlocks = 2;
            mineRow(helper, player, Blocks.STONE, Blocks.ANDESITE, Blocks.STONE);
            helper.assertBlockNotPresent(Blocks.ANDESITE, ORIGIN.east());
            helper.assertBlockPresent(Blocks.STONE, ORIGIN.east(2));

            config.maxOtherBlocks = 4;
            player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.WOODEN_PICKAXE));
            mineRow(helper, player, Blocks.STONE, Blocks.OBSIDIAN, Blocks.STONE);
            helper.assertBlockPresent(Blocks.OBSIDIAN, ORIGIN.east());
            helper.assertBlockPresent(Blocks.STONE, ORIGIN.east(2));
            player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.DIAMOND_PICKAXE));

            config.deniedBlocks.add("minecraft:andesite");
            mineRow(helper, player, Blocks.STONE, Blocks.ANDESITE, Blocks.STONE);
            helper.assertBlockPresent(Blocks.ANDESITE, ORIGIN.east());
            config.deniedBlocks.clear();

            config.allowedTags.clear();
            allowBlock(config, Blocks.STONE);
            allowBlock(config, Blocks.ANDESITE);
            mineRow(helper, player, Blocks.STONE, Blocks.ANDESITE, Blocks.STONE);
            helper.assertBlockPresent(Blocks.ANDESITE, ORIGIN.east());
        } finally {
            snapshot.restore(config);
            resetPlayer(player);
        }
        helper.succeed();
    }

    private static void mineRow(
            final GameTestHelper helper,
            final ServerPlayer player,
            final Block origin,
            final Block second,
            final Block third) {
        helper.setBlock(ORIGIN, origin);
        helper.setBlock(ORIGIN.east(), second);
        helper.setBlock(ORIGIN.east(2), third);
        destroyOrigin(helper, player);
        helper.assertBlockNotPresent(origin, ORIGIN);
    }

    public static void itemWithoutMiningWearStaysUndamaged(final GameTestHelper helper) {
        final VeinMinerConfig config = VeinMinerConfigManager.getConfig();
        final ConfigSnapshot snapshot = new ConfigSnapshot(config);
        final ServerPlayer player = createPlayer(helper, Items.BOW);
        try {
            configureOreMining(config, 3);
            final ItemStack bow = player.getMainHandItem();
            final int nearlyBroken = bow.getMaxDamage() - 1;
            bow.setDamageValue(nearlyBroken);
            config.maxTreeBlocks = 3;
            config.allowedTags.add(VeinMinerConfig.TREE_CATEGORY_TAG.location().toString());
            helper.setBlock(ORIGIN, Blocks.OAK_LOG);
            helper.setBlock(ORIGIN.east(), Blocks.OAK_LOG);
            helper.setBlock(ORIGIN.east(2), Blocks.OAK_LOG);

            destroyOrigin(helper, player);

            helper.assertBlockNotPresent(Blocks.OAK_LOG, ORIGIN.east());
            helper.assertBlockNotPresent(Blocks.OAK_LOG, ORIGIN.east(2));
            helper.assertValueEqual(bow.getDamageValue(), nearlyBroken, "bow damage");
        } finally {
            snapshot.restore(config);
            resetPlayer(player);
        }
        helper.succeed();
    }

    public static void changedMidVeinBlockSkipsOnlyThatBranch(
            final GameTestHelper helper, final IBreakInterference interference) {
        final VeinMinerConfig config = VeinMinerConfigManager.getConfig();
        final ConfigSnapshot snapshot = new ConfigSnapshot(config);
        final ServerPlayer player = createPlayer(helper, Items.DIAMOND_PICKAXE);
        try {
            configureOreMining(config, 5);
            helper.setBlock(ORIGIN, Blocks.DIAMOND_ORE);
            helper.setBlock(ORIGIN.west(), Blocks.DIAMOND_ORE);
            helper.setBlock(ORIGIN.east(), Blocks.DIAMOND_ORE);
            helper.setBlock(ORIGIN.east(2), Blocks.DIAMOND_ORE);
            interference.runBefore(
                    helper.absolutePos(ORIGIN.west()),
                    () ->
                            helper.getLevel()
                                    .setBlock(
                                            helper.absolutePos(ORIGIN.east()),
                                            Blocks.AIR.defaultBlockState(),
                                            3));
            destroyOrigin(helper, player);
            helper.assertBlockNotPresent(Blocks.DIAMOND_ORE, ORIGIN);
            helper.assertBlockNotPresent(Blocks.DIAMOND_ORE, ORIGIN.west());
            helper.assertBlockNotPresent(Blocks.DIAMOND_ORE, ORIGIN.east());
            helper.assertBlockNotPresent(Blocks.DIAMOND_ORE, ORIGIN.east(2));
        } finally {
            interference.stop();
            snapshot.restore(config);
            resetPlayer(player);
        }
        helper.succeed();
    }

    public static void toolBreakingMidVeinStopsAdditionalBlocks(
            final GameTestHelper helper, final IBreakInterference interference) {
        final VeinMinerConfig config = VeinMinerConfigManager.getConfig();
        final ConfigSnapshot snapshot = new ConfigSnapshot(config);
        final ServerPlayer player = createPlayer(helper, Items.DIAMOND_AXE);
        try {
            configureOreMining(config, 4);
            config.stopBeforeBreakingTool = false;
            config.maxTreeBlocks = 4;
            config.allowedTags.add(VeinMinerConfig.TREE_CATEGORY_TAG.location().toString());

            assertLogsMinedByAxe(helper, player, 1, 1);
            assertLogsMinedByAxe(helper, player, 2, 2);

            for (ItemStack replacement :
                    List.of(
                            ItemStack.EMPTY,
                            new ItemStack(Items.OAK_LOG),
                            new ItemStack(Items.DIAMOND_AXE))) {
                interference.runBefore(
                        helper.absolutePos(ORIGIN.east()),
                        () -> player.setItemInHand(InteractionHand.MAIN_HAND, replacement));
                assertLogsMinedByAxe(helper, player, 100, 2);
            }
            interference.runBefore(
                    helper.absolutePos(ORIGIN.east()),
                    () -> {
                        player.getMainHandItem().setCount(0);
                        player.setItemInHand(
                                InteractionHand.MAIN_HAND, new ItemStack(Items.DIAMOND_AXE));
                    });
            assertLogsMinedByAxe(helper, player, 2, 2);
        } finally {
            interference.stop();
            snapshot.restore(config);
            resetPlayer(player);
        }
        helper.succeed();
    }

    private static void assertLogsMinedByAxe(
            final GameTestHelper helper,
            final ServerPlayer player,
            final int remainingDurability,
            final int expectedLogs) {
        final ItemStack axe = new ItemStack(Items.DIAMOND_AXE);
        axe.setDamageValue(axe.getMaxDamage() - remainingDurability);
        player.setItemInHand(InteractionHand.MAIN_HAND, axe);
        final List<BlockPos> logs =
                List.of(ORIGIN, ORIGIN.east(), ORIGIN.east(2), ORIGIN.east(2).north());
        for (BlockPos log : logs) {
            helper.setBlock(log, Blocks.OAK_LOG);
        }

        destroyOrigin(helper, player);

        for (int index = 0; index < logs.size(); index++) {
            helper.assertValueEqual(
                    helper.getBlockState(logs.get(index)).isAir(),
                    index < expectedLogs,
                    "log " + index + " mined with " + remainingDurability + " durability left");
        }
        helper.assertValueEqual(
                axe.isEmpty(),
                remainingDurability <= expectedLogs,
                "axe broken with " + remainingDurability + " durability left");
    }

    public static void veinSearchLeavesUnloadedChunksUnloaded(final GameTestHelper helper) {
        final VeinMinerConfig config = VeinMinerConfigManager.getConfig();
        final ConfigSnapshot snapshot = new ConfigSnapshot(config);
        final ServerPlayer player = createPlayer(helper, Items.DIAMOND_PICKAXE);
        final ChunkPos testChunk = ChunkPos.containing(helper.absolutePos(ORIGIN));
        try {
            configureOreMining(config, 32);
            assertVeinStopsBeforeChunk(
                    helper, player, testChunk, 0, Direction.EAST, new ChunkPos(2, 0), false);
            assertVeinStopsBeforeChunk(
                    helper, player, testChunk, 1, Direction.SOUTH, new ChunkPos(0, 2), false);
            assertVeinStopsBeforeChunk(
                    helper, player, testChunk, 2, Direction.EAST, new ChunkPos(2, -1), false);
            assertVeinStopsBeforeChunk(
                    helper, player, testChunk, 3, Direction.EAST, new ChunkPos(2, 0), true);
        } finally {
            snapshot.restore(config);
            resetPlayer(player);
        }
        helper.succeed();
    }

    /**
     * Loads, far from every test structure, a base chunk, the next chunk along {@code direction}
     * and every chunk around the two, except {@code missing} (relative to the base). With {@code
     * loading}, {@code missing} then gets a ticket and starts loading, which finishes only when the
     * server thread next runs its tasks. A vein along {@code direction} from the base must mine the
     * base, leave every block of the next chunk and leave {@code missing} unloaded.
     */
    private static void assertVeinStopsBeforeChunk(
            final GameTestHelper helper,
            final ServerPlayer player,
            final ChunkPos testChunk,
            final int caseIndex,
            final Direction direction,
            final ChunkPos missing,
            final boolean loading) {
        final ServerLevel level = helper.getLevel();
        final ServerChunkCache chunks = level.getChunkSource();
        final ChunkPos base =
                new ChunkPos(
                        testChunk.x() + FAR_CHUNK_OFFSET,
                        testChunk.z() + caseIndex * CHUNK_CASE_SPACING);
        final ChunkPos next =
                new ChunkPos(base.x() + direction.getStepX(), base.z() + direction.getStepZ());
        final ChunkPos missingChunk = new ChunkPos(base.x() + missing.x(), base.z() + missing.z());
        final List<ChunkPos> ticketed = new ArrayList<>();
        for (int dx = -1; dx <= 2; dx++) {
            for (int dz = -1; dz <= 2; dz++) {
                final ChunkPos chunk = new ChunkPos(base.x() + dx, base.z() + dz);
                if (!chunk.equals(missingChunk)
                        && (chunk.getChessboardDistance(base) <= 1
                                || chunk.getChessboardDistance(next) <= 1)) {
                    ticketed.add(chunk);
                }
            }
        }
        final String name = "Case " + caseIndex + " (" + direction + ", missing " + missing + "): ";
        // The base's last two blocks along the vein, then every block of the next chunk.
        final int y = helper.absolutePos(ORIGIN).getY();
        final BlockPos origin =
                base.getMiddleBlockPosition(y)
                        .relative(direction, SectionPos.SECTION_HALF_SIZE - 2);
        final int veinLength = 2 + SectionPos.SECTION_SIZE;
        final int quietFlags = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE;
        try {
            for (ChunkPos chunk : ticketed) {
                chunks.addTicketWithRadius(CHUNK_CASE_TICKET, chunk, 0);
                level.getChunk(chunk.x(), chunk.z());
            }
            for (int i = 0; i < veinLength; i++) {
                level.setBlock(
                        origin.relative(direction, i),
                        Blocks.DIAMOND_ORE.defaultBlockState(),
                        quietFlags);
            }
            if (loading) {
                chunks.addTicketAndLoadWithRadius(CHUNK_CASE_TICKET, missingChunk, 0);
                helper.assertTrue(
                        level.hasChunk(missingChunk.x(), missingChunk.z()),
                        name + "the missing chunk must have a ticket.");
            }
            helper.assertTrue(
                    chunks.getChunkNow(missingChunk.x(), missingChunk.z()) == null,
                    name + "the missing chunk must start unloaded.");

            helper.assertTrue(
                    player.gameMode.destroyBlock(origin), name + "expected the origin to break.");

            helper.assertTrue(
                    chunks.getChunkNow(missingChunk.x(), missingChunk.z()) == null,
                    name + "the vein loaded the missing chunk.");
            helper.assertTrue(
                    level.getBlockState(origin.relative(direction)).isAir(),
                    name + "expected the vein to mine the base chunk.");
            for (int i = 2; i < veinLength; i++) {
                helper.assertTrue(
                        level.getBlockState(origin.relative(direction, i)).is(Blocks.DIAMOND_ORE),
                        name + "expected the vein to leave the next chunk.");
            }
        } finally {
            for (int i = 0; i < veinLength; i++) {
                level.setBlock(
                        origin.relative(direction, i), Blocks.AIR.defaultBlockState(), quietFlags);
            }
            final AABB vein =
                    AABB.encapsulatingFullBlocks(origin, origin.relative(direction, veinLength))
                            .inflate(3.0D);
            for (ItemEntity item : level.getEntitiesOfClass(ItemEntity.class, vein)) {
                item.discard();
            }
            for (ChunkPos chunk : ticketed) {
                chunks.removeTicketWithRadius(CHUNK_CASE_TICKET, chunk, 0);
            }
            if (loading) {
                chunks.removeTicketWithRadius(CHUNK_CASE_TICKET, missingChunk, 0);
            }
        }
    }

    public static void additionalBlocksUseConfiguredCostsAndAwardMiningStats(
            final GameTestHelper helper) {
        final VeinMinerConfig config = VeinMinerConfigManager.getConfig();
        final ConfigSnapshot snapshot = new ConfigSnapshot(config);
        final ServerPlayer player = createPlayer(helper, Items.DIAMOND_PICKAXE);
        try {
            configureOreMining(config, 2);
            config.stopBeforeBreakingTool = false;
            config.durabilityCostPerBlock = 3;
            config.exhaustionCostPerBlock = 4.0F;
            helper.setBlock(ORIGIN, Blocks.DIAMOND_ORE);
            helper.setBlock(ORIGIN.east(), Blocks.DIAMOND_ORE);
            final int previousStat =
                    player.getStats().getValue(Stats.BLOCK_MINED, Blocks.DIAMOND_ORE);
            final int previousToolUses =
                    player.getStats().getValue(Stats.ITEM_USED, Items.DIAMOND_PICKAXE);
            final float previousSaturation = player.getFoodData().getSaturationLevel();

            destroyOrigin(helper, player);
            player.getFoodData().tick(player);

            final int minedBlocks =
                    player.getStats().getValue(Stats.BLOCK_MINED, Blocks.DIAMOND_ORE)
                            - previousStat;
            if (minedBlocks != 2) {
                throw new AssertionError(
                        "Expected two diamond-ore mining statistics, found " + minedBlocks + ".");
            }
            final int toolUses =
                    player.getStats().getValue(Stats.ITEM_USED, Items.DIAMOND_PICKAXE)
                            - previousToolUses;
            helper.assertTrue(
                    toolUses == 2, "Expected two diamond-pickaxe uses, found " + toolUses);
            final int toolDamage = player.getMainHandItem().getDamageValue();
            if (toolDamage != 4) {
                throw new AssertionError(
                        "Expected one vanilla and three configured durability damage, found "
                                + toolDamage
                                + ".");
            }
            final float saturationLoss =
                    previousSaturation - player.getFoodData().getSaturationLevel();
            if (Math.abs(saturationLoss - 1.0F) > 0.0001F) {
                throw new AssertionError(
                        "Expected configured exhaustion to consume one saturation point, found "
                                + saturationLoss
                                + ".");
            }
        } finally {
            snapshot.restore(config);
            resetPlayer(player);
        }
        helper.succeed();
    }

    public static void toolProtectionStopsBeforeLastDurabilityPoint(final GameTestHelper helper) {
        final VeinMinerConfig config = VeinMinerConfigManager.getConfig();
        final ConfigSnapshot snapshot = new ConfigSnapshot(config);
        final ServerPlayer player = createPlayer(helper, Items.DIAMOND_PICKAXE);
        try {
            configureOreMining(config, 2);
            config.stopBeforeBreakingTool = true;
            config.minimumRemainingDurability = 1;
            config.durabilityCostPerBlock = 1;
            final ItemStack tool = player.getMainHandItem();
            tool.setDamageValue(tool.getMaxDamage() - 2);
            helper.setBlock(ORIGIN, Blocks.DIAMOND_ORE);
            helper.setBlock(ORIGIN.east(), Blocks.DIAMOND_ORE);

            destroyOrigin(helper, player);

            helper.assertBlockNotPresent(Blocks.DIAMOND_ORE, ORIGIN);
            if (helper.getBlockState(ORIGIN.east()).isAir()) {
                final ItemStack currentTool = player.getMainHandItem();
                throw new AssertionError(
                        "Tool protection mined the extra block; captured damage="
                                + tool.getDamageValue()
                                + ", current damage="
                                + currentTool.getDamageValue()
                                + ", max="
                                + currentTool.getMaxDamage()
                                + ", minimum="
                                + config.minimumRemainingDurability
                                + ", cost="
                                + config.durabilityCostPerBlock
                                + ".");
            }
            if (tool.isEmpty() || tool.getMaxDamage() - tool.getDamageValue() != 1) {
                throw new AssertionError(
                        "Expected the pickaxe to survive with exactly one durability point.");
            }
        } finally {
            snapshot.restore(config);
            resetPlayer(player);
        }
        helper.succeed();
    }

    public static void betterTreeMiningConnectsStrippedWoodFamily(final GameTestHelper helper) {
        final VeinMinerConfig config = VeinMinerConfigManager.getConfig();
        final ConfigSnapshot snapshot = new ConfigSnapshot(config);
        final ServerPlayer player = createPlayer(helper, Items.DIAMOND_AXE);
        try {
            config.enableVeinMining = true;
            config.maxTreeBlocks = 3;
            config.whitelist.clear();
            config.deniedBlocks.clear();
            config.deniedTags.clear();
            config.allowedTags.clear();
            config.allowedTags.add(VeinMinerConfig.TREE_CATEGORY_TAG.location().toString());
            for (final boolean connects : new boolean[] {false, true}) {
                config.betterTreeVeinMining = connects;
                helper.setBlock(ORIGIN, Blocks.OAK_LOG);
                helper.setBlock(ORIGIN.above(), Blocks.OAK_WOOD);
                helper.setBlock(ORIGIN.below(), Blocks.STRIPPED_OAK_LOG);

                destroyOrigin(helper, player);

                helper.assertBlockNotPresent(Blocks.OAK_LOG, ORIGIN);
                if (connects) {
                    helper.assertBlockNotPresent(Blocks.OAK_WOOD, ORIGIN.above());
                    helper.assertBlockNotPresent(Blocks.STRIPPED_OAK_LOG, ORIGIN.below());
                } else {
                    helper.assertBlockPresent(Blocks.OAK_WOOD, ORIGIN.above());
                    helper.assertBlockPresent(Blocks.STRIPPED_OAK_LOG, ORIGIN.below());
                }
            }
        } finally {
            snapshot.restore(config);
            resetPlayer(player);
        }
        helper.succeed();
    }

    public static void betterOreMiningConnectsRawOreBlocks(final GameTestHelper helper) {
        final VeinMinerConfig config = VeinMinerConfigManager.getConfig();
        final ConfigSnapshot snapshot = new ConfigSnapshot(config);
        final ServerPlayer player = createPlayer(helper, Items.DIAMOND_PICKAXE);
        try {
            configureOreMining(config, 8);
            config.whitelist.clear();
            config.allowedTags.add(VeinMinerConfig.ORE_CATEGORY_TAG.location().toString());
            config.betterOreVeinMining = true;

            helper.setBlock(ORIGIN, Blocks.DEEPSLATE_IRON_ORE);
            helper.setBlock(ORIGIN.east(), Blocks.RAW_IRON_BLOCK);
            helper.setBlock(ORIGIN.east(2), Blocks.IRON_ORE);
            helper.setBlock(ORIGIN.north(), Blocks.RAW_COPPER_BLOCK);

            destroyOrigin(helper, player);

            helper.assertBlockNotPresent(Blocks.DEEPSLATE_IRON_ORE, ORIGIN);
            helper.assertBlockNotPresent(Blocks.RAW_IRON_BLOCK, ORIGIN.east());
            helper.assertBlockNotPresent(Blocks.IRON_ORE, ORIGIN.east(2));
            helper.assertBlockPresent(Blocks.RAW_COPPER_BLOCK, ORIGIN.north());
            helper.setBlock(ORIGIN.north(), Blocks.AIR);

            helper.setBlock(ORIGIN, Blocks.RAW_IRON_BLOCK);
            helper.setBlock(ORIGIN.east(), Blocks.DEEPSLATE_IRON_ORE);

            destroyOrigin(helper, player);

            helper.assertBlockNotPresent(Blocks.RAW_IRON_BLOCK, ORIGIN);
            helper.assertBlockNotPresent(Blocks.DEEPSLATE_IRON_ORE, ORIGIN.east());

            helper.setBlock(ORIGIN, Blocks.COPPER_ORE);
            helper.setBlock(ORIGIN.east(), Blocks.RAW_COPPER_BLOCK);
            helper.setBlock(ORIGIN.north(), Blocks.RAW_IRON_BLOCK);

            destroyOrigin(helper, player);

            helper.assertBlockNotPresent(Blocks.COPPER_ORE, ORIGIN);
            helper.assertBlockNotPresent(Blocks.RAW_COPPER_BLOCK, ORIGIN.east());
            helper.assertBlockPresent(Blocks.RAW_IRON_BLOCK, ORIGIN.north());
            helper.setBlock(ORIGIN.north(), Blocks.AIR);

            helper.setBlock(ORIGIN, Blocks.GOLD_ORE);
            helper.setBlock(ORIGIN.east(), Blocks.RAW_GOLD_BLOCK);
            helper.setBlock(ORIGIN.north(), Blocks.DIAMOND_ORE);

            destroyOrigin(helper, player);

            helper.assertBlockNotPresent(Blocks.GOLD_ORE, ORIGIN);
            helper.assertBlockNotPresent(Blocks.RAW_GOLD_BLOCK, ORIGIN.east());
            helper.assertBlockPresent(Blocks.DIAMOND_ORE, ORIGIN.north());
            helper.setBlock(ORIGIN.north(), Blocks.AIR);

            config.betterOreVeinMining = false;
            helper.setBlock(ORIGIN, Blocks.DEEPSLATE_IRON_ORE);
            helper.setBlock(ORIGIN.east(), Blocks.RAW_IRON_BLOCK);

            destroyOrigin(helper, player);

            helper.assertBlockNotPresent(Blocks.DEEPSLATE_IRON_ORE, ORIGIN);
            helper.assertBlockPresent(Blocks.RAW_IRON_BLOCK, ORIGIN.east());
        } finally {
            snapshot.restore(config);
            resetPlayer(player);
        }
        helper.succeed();
    }

    public static void denyTagOverridesAllowedBlock(final GameTestHelper helper) {
        final VeinMinerConfig config = VeinMinerConfigManager.getConfig();
        final ConfigSnapshot snapshot = new ConfigSnapshot(config);
        final ServerPlayer player = createPlayer(helper, Items.DIAMOND_PICKAXE);
        try {
            configureOreMining(config, 2);
            config.deniedTags.add(VeinMinerConfig.ORE_CATEGORY_TAG.location().toString());
            helper.setBlock(ORIGIN, Blocks.DIAMOND_ORE);
            helper.setBlock(ORIGIN.east(), Blocks.DIAMOND_ORE);

            destroyOrigin(helper, player);

            helper.assertBlockNotPresent(Blocks.DIAMOND_ORE, ORIGIN);
            helper.assertBlockPresent(Blocks.DIAMOND_ORE, ORIGIN.east());
        } finally {
            snapshot.restore(config);
            resetPlayer(player);
        }
        helper.succeed();
    }

    public static void personalWhitelistFurtherNarrowsServerSelection(final GameTestHelper helper) {
        final VeinMinerConfig config = VeinMinerConfigManager.getConfig();
        final ConfigSnapshot snapshot = new ConfigSnapshot(config);
        final ServerPlayer player = createPlayer(helper, Items.DIAMOND_PICKAXE);
        try {
            configureOreMining(config, 2);
            config.betterOreVeinMining = true;
            allowBlock(config, Blocks.DEEPSLATE_DIAMOND_ORE);
            VeinMinerPlayerSettings.clearPersonalWhitelist(player);
            if (VeinMinerPlayerSettings.addPersonalBlock(player, Blocks.DIAMOND_ORE)
                    != VeinMinerPlayerSettings.EnumWhitelistAddResult.ADDED) {
                throw new AssertionError("Expected diamond ore to enter the personal whitelist.");
            }
            helper.setBlock(ORIGIN, Blocks.DIAMOND_ORE);
            helper.setBlock(ORIGIN.east(), Blocks.DEEPSLATE_DIAMOND_ORE);

            destroyOrigin(helper, player);

            helper.assertBlockNotPresent(Blocks.DIAMOND_ORE, ORIGIN);
            helper.assertBlockPresent(Blocks.DEEPSLATE_DIAMOND_ORE, ORIGIN.east());
        } finally {
            snapshot.restore(config);
            resetPlayer(player);
        }
        helper.succeed();
    }

    public static void fastLeafDecayHasAnIndependentMasterSwitch(final GameTestHelper helper) {
        final VeinMinerConfig config = VeinMinerConfigManager.getConfig();
        final ConfigSnapshot snapshot = new ConfigSnapshot(config);
        try {
            final BlockState decayingLeaves =
                    Blocks.OAK_LEAVES
                            .defaultBlockState()
                            .setValue(BlockStateProperties.PERSISTENT, false)
                            .setValue(BlockStateProperties.DISTANCE, LeavesBlock.DECAY_DISTANCE);
            config.betterTreeVeinMining = false;
            config.fastLeafDecayEnabled = true;
            config.leafDecaySpeedMultiplier = 100;
            if (!LeafDecayRateHandler.shouldCancelVanillaDecay(decayingLeaves)) {
                throw new AssertionError(
                        "Fast leaf decay should remain active independently of tree-family mining.");
            }
            config.fastLeafDecayEnabled = false;
            if (LeafDecayRateHandler.shouldCancelVanillaDecay(decayingLeaves)) {
                throw new AssertionError("Disabling fast leaf decay should restore vanilla decay.");
            }
        } finally {
            snapshot.restore(config);
        }
        helper.succeed();
    }

    public static void playerToggleIsPersistedInConfigStorage(final GameTestHelper helper) {
        final ServerPlayer player = createPlayer(helper, Items.DIAMOND_PICKAXE);
        try {
            if (!VeinMinerPlayerSettings.setEnabled(player, false)) {
                throw new AssertionError("Expected the player toggle to save.");
            }
            final Path settingsPath = VeinMinerPlayerSettings.configuredFile();
            if (!Files.exists(settingsPath)
                    || !Files.exists(
                            VeinMinerConfigManager.configDirectory()
                                    .resolve(VeinMinerConfigManager.FILE_NAME))) {
                throw new AssertionError(
                        "Expected the player settings beside vein_miner.json in the config"
                                + " directory.");
            }
            if (Files.exists(
                    helper.getLevel()
                            .getServer()
                            .getWorldPath(LevelResource.ROOT)
                            .resolve(VeinMinerPlayerSettings.FILE_NAME))) {
                throw new AssertionError("Player settings must not be kept in the world folder.");
            }
            final JsonObject players =
                    JsonParser.parseString(Files.readString(settingsPath))
                            .getAsJsonObject()
                            .getAsJsonObject("players");
            final JsonObject playerSettings = players.getAsJsonObject(player.getUUID().toString());
            if (playerSettings == null || playerSettings.get("enabled").getAsBoolean()) {
                throw new AssertionError("Expected the disabled player toggle in config storage.");
            }
        } catch (IOException exception) {
            throw new AssertionError("Failed to inspect persisted player settings.", exception);
        } finally {
            resetPlayer(player);
        }
        helper.succeed();
    }

    public static void combinedServerHelpIncludesVeinMiner(final GameTestHelper helper) {
        final boolean registered =
                ServerModHelpRegistry.entries().stream()
                        .anyMatch(
                                entry ->
                                        entry.modId().equals(VeinMiner.MOD_ID)
                                                && entry.helpCommand().equals("/veinminer")
                                                && entry.adminConfigCommand()
                                                        .equals("/veinminer config"));
        if (!registered) {
            throw new AssertionError("Expected VeinMiner in the shared server help registry.");
        }
        helper.succeed();
    }
}
