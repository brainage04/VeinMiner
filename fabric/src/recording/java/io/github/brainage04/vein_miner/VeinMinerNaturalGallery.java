package io.github.brainage04.vein_miner;

import com.mojang.authlib.GameProfile;
import com.mojang.datafixers.util.Pair;
import io.github.brainage04.minecraftmodconventions.ClientGameTestCommands;
import io.github.brainage04.minecraftmodconventions.ClientGameTestServers;
import io.github.brainage04.minecraftmodconventions.ClientGameTestWaits;
import io.github.brainage04.minecraftmodconventions.MinecraftModConventions;
import io.github.brainage04.vein_miner.config.EnumActivationMode;
import io.github.brainage04.vein_miner.config.EnumAdjacencyMode;
import io.github.brainage04.vein_miner.config.VeinMinerConfig;
import io.github.brainage04.vein_miner.config.VeinMinerConfigManager;
import io.github.brainage04.vein_miner.player.VeinMinerPlayerSettings;
import io.github.brainage04.vein_miner.vein.VeinSearch;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.ChannelOutboundHandlerAdapter;
import io.netty.channel.ChannelPromise;
import io.netty.channel.embedded.EmbeddedChannel;
import io.netty.util.ReferenceCountUtil;
import it.unimi.dsi.fastutil.longs.LongArrayList;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Properties;
import java.util.Set;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestDedicatedServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.screenshot.TestScreenshotOptions;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.minecraft.client.CameraType;
import net.minecraft.client.gui.screens.worldselection.WorldCreationUiState;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.core.Registry;
import net.minecraft.core.SectionPos;
import net.minecraft.core.UUIDUtil;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.Connection;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.network.protocol.common.ClientboundKeepAlivePacket;
import net.minecraft.network.protocol.common.ServerboundKeepAlivePacket;
import net.minecraft.network.protocol.game.ServerboundPlayerLoadedPacket;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ClientInformation;
import net.minecraft.server.level.ParticleStatus;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.Mth;
import net.minecraft.world.Difficulty;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.food.FoodConstants;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.SwingAnimation;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.WallTorchBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.presets.WorldPreset;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.minecraft.world.level.storage.LevelData;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * Captures natural-world 1920x1080 before/after gallery screenshots for VeinMiner without recorder
 * or test HUD overlays: a giant jungle tree and a massive deep iron ore vein with raw iron blocks.
 */
@SuppressWarnings("UnstableApiUsage")
public final class VeinMinerNaturalGallery implements FabricClientGameTest {
    private static final String OUTPUT_DIR_PROPERTY = "vein_miner.gallery.outputDir";
    private static final String DEFAULT_OUTPUT_DIR = "build/gallery";
    private static final String GALLERY_SEED = "8675309";

    // ClientGameTestRecordingHud.HUD_ID is private in MinecraftModConventions; removing the element
    // hides the top-right recording and performance panels for clean store gallery captures.
    private static final Identifier RECORDING_HUD_ID =
            Identifier.fromNamespaceAndPath(
                    MinecraftModConventions.MOD_ID, "gametest_recording_feedback");

    private static final int SCREENSHOT_WIDTH = 1920;
    private static final int SCREENSHOT_HEIGHT = 1080;
    private static final int GALLERY_GUI_SCALE = 3;
    private static final int GALLERY_VIEW_DISTANCE = 10;
    private static final int GALLERY_SIMULATION_DISTANCE = 8;
    private static final int GALLERY_FOV = 72;
    private static final int CHUNK_WINDOW_RADIUS = 7;
    private static final int CHUNK_WAIT_TIMEOUT_TICKS = 900;
    private static final int RENDER_STABLE_TICKS = 10;
    private static final int RENDER_WAIT_TIMEOUT_TICKS = 500;
    private static final int SYNC_TIMEOUT_TICKS = 120;
    private static final int SETTLE_TICKS = 6;
    private static final int LIGHT_SETTLE_TICKS = 10;
    private static final int MID_SWING_TICKS = 2;
    private static final int TREE_DROP_SETTLE_TICKS = 68;
    private static final int CAVE_DROP_SETTLE_TICKS = 45;
    private static final int MAX_PLAYERS = 8;
    private static final int MORNING_TIME = 3400;
    private static final int VIEWER_XP_LEVEL = 24;
    private static final int MINING_CRACK_STAGE = 6;
    private static final int CLEAR_CRACK_STAGE = -1;

    private static final int EFFICIENCY_LEVEL = 5;
    private static final int UNBREAKING_LEVEL = 3;

    private static final int TORCH_STACK_COUNT = 48;
    private static final int STEAK_STACK_COUNT = 24;
    private static final int COBBLE_STACK_COUNT = 54;
    private static final int PLANKS_STACK_COUNT = 32;

    private static final int SLOT_SWORD = 0;
    private static final int SLOT_PICKAXE = 1;
    private static final int SLOT_AXE = 2;
    private static final int SLOT_TORCH = 3;
    private static final int SLOT_STEAK = 4;
    private static final int SLOT_COBBLE = 5;
    private static final int SLOT_PLANKS = 6;
    private static final int SLOT_WATER = 7;
    private static final int SLOT_EMPTY = 8;

    private static final double HALF_BLOCK = 0.5D;
    private static final double QUARTER_BLOCK = 0.25D;
    private static final float QUARTER_TURN_DEGREES = 90.0F;
    private static final float HALF_TURN_DEGREES = 180.0F;
    private static final double SYNC_DISTANCE_TOLERANCE = 1.0D;

    private static final int BIOME_SEARCH_RADIUS = 4096;
    private static final int BIOME_HORIZONTAL_STEP = 32;
    private static final int BIOME_VERTICAL_STEP = 64;

    private static final int JUNGLE_SCAN_RADIUS = 96;
    private static final int MIN_MEGA_TREE_HEIGHT = 12;
    private static final int MIN_MEGA_TREE_LOGS = 48;
    private static final int MAX_MEGA_TREE_LOGS = 248;
    private static final int MAX_TRUNK_SCAN_HEIGHT = 36;
    private static final int JUNGLE_AZIMUTH_COUNT = 16;
    private static final double JUNGLE_CAMERA_DISTANCE = 11.5D;
    private static final int JUNGLE_MAX_ELEVATION_DELTA = 3;
    private static final float JUNGLE_CAMERA_PITCH_BEFORE = -5.5F;
    private static final float JUNGLE_CAMERA_PITCH_AFTER = -3.0F;
    private static final double JUNGLE_LOOK_UP_HEIGHT = 13.0D;
    private static final int JUNGLE_MIN_DROP_ITEMS = 40;
    private static final int JUNGLE_MIN_DROP_STACKS = 6;

    private static final int CAVE_SCAN_RADIUS = 144;
    private static final int CAVE_SCAN_STEP = 6;
    private static final int CAVE_MIN_Y = -46;
    private static final int CAVE_MAX_Y = -14;
    private static final int CAVE_Y_STEP = 2;
    private static final int CAVE_MIN_CEILING = 7;
    private static final int CAVE_CAMERA_DISTANCE = 8;
    private static final int CAVE_WALL_HALF_WIDTH = 5;
    private static final int CAVE_WALL_HEIGHT = 6;
    private static final int CAVE_TARGET_ORE_COUNT = 108;
    private static final int CAVE_TARGET_RAW_BLOCKS = 6;
    private static final int CAVE_MIN_ORE_COUNT = 65;
    private static final int CAVE_MIN_RAW_IRON_ITEMS = 45;
    private static final float CAVE_CAMERA_PITCH = -3.0F;

    private static final double JUMP_HEIGHT_LOW = 0.78D;
    private static final double JUMP_HEIGHT_HIGH = 1.06D;
    private static final float CELEBRATE_PITCH_ONE = -14.0F;
    private static final float CELEBRATE_PITCH_TWO = -18.0F;
    private static final double DROP_SCAN_RADIUS = 14.0D;
    private static final double DROP_SCAN_HEIGHT = 12.0D;

    private static final String SHOT_TREE_BEFORE = "01-jungle-tree-before";
    private static final String SHOT_TREE_AFTER = "02-jungle-tree-after";
    private static final String SHOT_VEIN_BEFORE = "03-iron-vein-before";
    private static final String SHOT_VEIN_AFTER = "04-iron-vein-after";

    private static final Direction[] HORIZONTAL_DIRECTIONS = {
        Direction.NORTH, Direction.SOUTH, Direction.EAST, Direction.WEST
    };

    @Override
    public void runTest(final ClientGameTestContext context) {
        final Path outputDir = Path.of(System.getProperty(OUTPUT_DIR_PROPERTY, DEFAULT_OUTPUT_DIR));
        final String playerName = context.computeOnClient(client -> client.getUser().getName());

        context.runOnClient(
                client -> {
                    HudElementRegistry.removeElement(RECORDING_HUD_ID);
                    client.options.guiScale().set(GALLERY_GUI_SCALE);
                    client.options.renderDistance().set(GALLERY_VIEW_DISTANCE);
                    client.options.particles().set(ParticleStatus.ALL);
                    client.options.chunkSectionFadeInTime().set(0.0D);
                    client.options.notificationDisplayTime().set(0.5D);
                    client.options.fov().set(GALLERY_FOV);
                    client.options.setCameraType(CameraType.FIRST_PERSON);
                });

        final Properties serverProperties = naturalServerProperties();
        final JungleScene[] jungleHolder = new JungleScene[1];
        final CaveScene[] caveHolder = new CaveScene[1];

        try (TestDedicatedServerContext server =
                context.worldBuilder()
                        .setUseConsistentSettings(false)
                        .adjustSettings(VeinMinerNaturalGallery::configureNormalWorld)
                        .createServer(serverProperties)) {
            final List<GalleryBot> bots = new ArrayList<>();
            boolean connected = false;
            try {
                server.runOnServer(
                        minecraftServer -> {
                            final ServerLevel level = minecraftServer.overworld();
                            require(
                                    !level.isFlat(),
                                    "Gallery world must be a normal Overworld, not superflat.");
                            configureDaylightAndRules(minecraftServer);
                            configureVeinMinerDefaults();

                            final JungleScene jungle = findAndPrepareJungleScene(level);
                            jungleHolder[0] = jungle;

                            final CaveScene cave = findAndPrepareCaveScene(level);
                            caveHolder[0] = cave;

                            minecraftServer.setRespawnData(
                                    LevelData.RespawnData.of(
                                            level.dimension(),
                                            BlockPos.containing(jungle.cameraPos()),
                                            jungle.cameraYaw(),
                                            JUNGLE_CAMERA_PITCH_BEFORE));

                            bots.add(GalleryBot.join(minecraftServer, level, "Sam"));
                            bots.add(GalleryBot.join(minecraftServer, level, "Kai"));
                            bots.add(GalleryBot.join(minecraftServer, level, "Noor"));
                            bots.add(GalleryBot.join(minecraftServer, level, "Maya"));
                            for (GalleryBot bot : bots) {
                                VeinMinerPlayerSettings.setEnabled(bot.player(), true);
                                VeinMinerPlayerSettings.setActivationMode(
                                        bot.player(), EnumActivationMode.WHILE_SNEAKING);
                                VeinMinerPlayerSettings.setPersonalWhitelistEnabled(
                                        bot.player(), false);
                            }
                        });

                ClientGameTestServers.connectToDedicatedServer(
                        context, server, "VeinMiner Natural Gallery");
                connected = true;
                ClientGameTestServers.assertClientWorldAndPlayerAvailable(context);
                context.runOnClient(
                        client -> {
                            client.options.renderDistance().set(GALLERY_VIEW_DISTANCE);
                            client.options.broadcastOptions();
                            client.options.particles().set(ParticleStatus.ALL);
                            client.options.setCameraType(CameraType.FIRST_PERSON);
                            client.gui.hud.getChat().clearMessages(false);
                            client.gui.hud.setOverlayMessage(Component.empty(), false);
                        });

                captureJungleTreePair(
                        context, server, playerName, bots, jungleHolder[0], outputDir);
                captureIronVeinPair(context, server, playerName, bots, caveHolder[0], outputDir);
            } finally {
                try {
                    if (!bots.isEmpty()) {
                        server.runOnServer(
                                minecraftServer -> {
                                    for (GalleryBot bot : bots) {
                                        bot.close();
                                    }
                                });
                    }
                } finally {
                    if (connected) {
                        ClientGameTestServers.disconnectFromDedicatedServer(context);
                    }
                }
            }
        }
    }

    private static void configureNormalWorld(final WorldCreationUiState uiState) {
        final Holder<WorldPreset> normalPreset =
                uiState.getSettings()
                        .worldgenLoadContext()
                        .lookupOrThrow(Registries.WORLD_PRESET)
                        .getOrThrow(WorldPresets.NORMAL);
        uiState.setWorldType(new WorldCreationUiState.WorldTypeEntry(normalPreset));
        uiState.setSeed(GALLERY_SEED);
        uiState.setGenerateStructures(true);
        uiState.setDifficulty(Difficulty.PEACEFUL);
    }

    private static Properties naturalServerProperties() {
        final Properties properties = new Properties();
        properties.setProperty(
                "server-port", Integer.toString(ClientGameTestServers.findAvailablePort()));
        properties.setProperty("level-type", WorldPresets.NORMAL.identifier().toString());
        properties.setProperty("level-seed", GALLERY_SEED);
        properties.setProperty("generate-structures", "true");
        properties.setProperty("view-distance", Integer.toString(GALLERY_VIEW_DISTANCE));
        properties.setProperty(
                "simulation-distance", Integer.toString(GALLERY_SIMULATION_DISTANCE));
        properties.setProperty("spawn-protection", "0");
        properties.setProperty("difficulty", "peaceful");
        properties.setProperty("spawn-monsters", "false");
        properties.setProperty("max-players", Integer.toString(MAX_PLAYERS));
        properties.setProperty("max-tick-time", "-1");
        return properties;
    }

    private static void configureDaylightAndRules(final MinecraftServer server) {
        server.getCommands()
                .performPrefixedCommand(
                        server.createCommandSourceStack().withSuppressedOutput(),
                        "time set " + MORNING_TIME);
        server.getCommands()
                .performPrefixedCommand(
                        server.createCommandSourceStack().withSuppressedOutput(), "weather clear");
        server.getGameRules().set(GameRules.ADVANCE_TIME, false, server);
        server.getGameRules().set(GameRules.ADVANCE_WEATHER, false, server);
        server.getGameRules().set(GameRules.SPAWN_MOBS, false, server);
        server.getGameRules().set(GameRules.SHOW_ADVANCEMENT_MESSAGES, false, server);
        server.getGameRules().set(GameRules.RESPAWN_RADIUS, 0, server);
    }

    private static void configureVeinMinerDefaults() {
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
        config.allowedTags = new LinkedHashSet<>();
        config.allowedTags.add(VeinMinerConfig.ORE_CATEGORY_TAG.location().toString());
        config.allowedTags.add(VeinMinerConfig.TREE_CATEGORY_TAG.location().toString());
    }

    // -------------------------------------------------------------------------
    // Scene 1: Giant Jungle Tree (Before & After)
    // -------------------------------------------------------------------------

    private static void captureJungleTreePair(
            final ClientGameTestContext context,
            final TestDedicatedServerContext server,
            final String playerName,
            final List<GalleryBot> bots,
            final JungleScene scene,
            final Path outputDir) {
        final Vec3 trunkLookUpTarget = scene.trunkCenter().add(0.0D, JUNGLE_LOOK_UP_HEIGHT, 0.0D);
        final Vec3 originBlockCenter = Vec3.atCenterOf(scene.originLog());

        server.runOnServer(
                minecraftServer -> {
                    final ServerPlayer viewer = player(minecraftServer, playerName);
                    final ServerLevel level = viewer.level();
                    clearItemEntities(level, scene.trunkCenter());

                    viewer.setGameMode(GameType.SURVIVAL);
                    equipViewer(viewer, minecraftServer);
                    teleportPlayer(
                            viewer,
                            scene.cameraPos(),
                            scene.cameraYaw(),
                            JUNGLE_CAMERA_PITCH_BEFORE);

                    final ServerPlayer miner = bots.get(0).player();
                    final ServerPlayer specLeft = bots.get(1).player();
                    final ServerPlayer specRightFront = bots.get(2).player();
                    final ServerPlayer specRightBack = bots.get(3).player();

                    equipMiner(
                            miner, enchantedTool(minecraftServer, Items.DIAMOND_AXE), Items.TORCH);
                    equipSpectator(specLeft, EnumSpectatorKit.IRON_EXPLORER);
                    equipSpectator(specRightFront, EnumSpectatorKit.DIAMOND_SCOUT);
                    equipSpectator(specRightBack, EnumSpectatorKit.FOREST_RANGER);

                    placeBot(
                            miner,
                            scene.minerBeforePos(),
                            yawTowards(scene.minerBeforePos(), originBlockCenter),
                            pitchTowards(scene.minerBeforePos(), originBlockCenter, true),
                            true,
                            true);
                    placeBot(
                            specLeft,
                            scene.spectatorPositions().get(0),
                            yawTowards(scene.spectatorPositions().get(0), trunkLookUpTarget),
                            pitchTowards(
                                    scene.spectatorPositions().get(0), trunkLookUpTarget, false),
                            false,
                            true);
                    placeBot(
                            specRightFront,
                            scene.spectatorPositions().get(1),
                            yawTowards(scene.spectatorPositions().get(1), trunkLookUpTarget),
                            pitchTowards(
                                    scene.spectatorPositions().get(1), trunkLookUpTarget, false),
                            false,
                            true);
                    placeBot(
                            specRightBack,
                            scene.spectatorPositions().get(2),
                            yawTowards(scene.spectatorPositions().get(2), trunkLookUpTarget),
                            pitchTowards(
                                    scene.spectatorPositions().get(2), trunkLookUpTarget, false),
                            false,
                            true);

                    level.destroyBlockProgress(
                            miner.getId(), scene.originLog(), MINING_CRACK_STAGE);
                });

        waitForPlayerAt(context, scene.cameraPos());
        snapClientCamera(context, scene.cameraYaw(), JUNGLE_CAMERA_PITCH_BEFORE);
        verifyBotEquipmentSynced(
                context,
                server,
                List.of(
                        new SyncedItemCheck(bots.get(0).player().getId(), Items.DIAMOND_AXE),
                        new SyncedItemCheck(bots.get(1).player().getId(), Items.IRON_AXE),
                        new SyncedItemCheck(bots.get(2).player().getId(), Items.DIAMOND_PICKAXE),
                        new SyncedItemCheck(bots.get(3).player().getId(), Items.DIAMOND_SWORD)));
        waitForSceneReady(context);
        clearHudNoise(context);

        server.runOnServer(
                minecraftServer -> {
                    final ServerPlayer miner = bots.get(0).player();
                    miner.setShiftKeyDown(true);
                    miner.setPose(Pose.CROUCHING);
                    miner.level()
                            .destroyBlockProgress(
                                    miner.getId(), scene.originLog(), MINING_CRACK_STAGE);
                    miner.swing(InteractionHand.MAIN_HAND, SwingAnimation.DEFAULT, true);
                });
        context.waitTicks(MID_SWING_TICKS);
        clearHudNoise(context);
        captureShot(context, outputDir, SHOT_TREE_BEFORE);

        // Execute genuine VeinMiner tree vein-mining on the giant jungle tree.
        server.runOnServer(
                minecraftServer -> {
                    final ServerPlayer miner = bots.get(0).player();
                    final ServerLevel level = miner.level();
                    level.destroyBlockProgress(miner.getId(), scene.originLog(), CLEAR_CRACK_STAGE);
                    miner.setShiftKeyDown(true);
                    miner.setPose(Pose.CROUCHING);
                    require(
                            miner.getMainHandItem().is(Items.DIAMOND_AXE)
                                    && miner.getMainHandItem().isEnchanted(),
                            "Miner must hold an enchanted diamond axe before vein-mining.");
                    require(
                            miner.gameMode.destroyBlock(scene.originLog()),
                            "Expected survival miner to break the jungle tree origin log.");

                    int remainingLogs = 0;
                    for (BlockPos logPos : scene.connectedLogs()) {
                        if (level.getBlockState(logPos).is(Blocks.JUNGLE_LOG)) {
                            remainingLogs++;
                        }
                    }
                    require(
                            remainingLogs == 0,
                            "Expected VeinMiner to clear all "
                                    + scene.connectedLogs().size()
                                    + " connected jungle logs, but "
                                    + remainingLogs
                                    + " remained.");

                    // Step miner back cleanly before pickup delay expires so drops stay on ground.
                    placeBot(
                            miner,
                            scene.minerAfterPos(),
                            yawTowards(scene.minerAfterPos(), scene.trunkCenter()),
                            38.0F,
                            false,
                            true);
                });

        // Let every dropped jungle log fall from the full height of the tree onto the jungle floor.
        context.waitTicks(TREE_DROP_SETTLE_TICKS);
        waitForDropsToLand(context, server, scene.trunkCenter(), scene.baseMin().getY() + 2.5D);

        server.runOnServer(
                minecraftServer -> {
                    final ServerLevel level = minecraftServer.overworld();
                    final DropSummary drops =
                            summarizeGroundDrops(level, scene.trunkCenter(), Items.JUNGLE_LOG);
                    require(
                            drops.totalCount() >= JUNGLE_MIN_DROP_ITEMS
                                    && drops.stackCount() >= JUNGLE_MIN_DROP_STACKS,
                            "Expected natural jungle log drops on the ground (stacks="
                                    + drops.stackCount()
                                    + ", items="
                                    + drops.totalCount()
                                    + ").");

                    final ServerPlayer viewer = player(minecraftServer, playerName);
                    teleportPlayer(
                            viewer,
                            scene.cameraPos(),
                            scene.cameraYaw(),
                            JUNGLE_CAMERA_PITCH_AFTER);

                    final Vec3 dropFocus = drops.centroid();
                    final ServerPlayer miner = bots.get(0).player();
                    final ServerPlayer specLeft = bots.get(1).player();
                    final ServerPlayer specRightFront = bots.get(2).player();
                    final ServerPlayer specRightBack = bots.get(3).player();

                    // Miner and one spectator look down at the scattered drops.
                    placeBot(
                            miner,
                            scene.minerAfterPos(),
                            yawTowards(scene.minerAfterPos(), dropFocus),
                            pitchTowards(scene.minerAfterPos(), dropFocus, false),
                            false,
                            true);
                    placeBot(
                            specRightFront,
                            scene.spectatorPositions().get(1),
                            yawTowards(scene.spectatorPositions().get(1), dropFocus),
                            pitchTowards(scene.spectatorPositions().get(1), dropFocus, false),
                            false,
                            true);

                    // Two spectators jump in the air celebrating.
                    final Vec3 jumpOne =
                            scene.spectatorPositions().get(0).add(0.0D, JUMP_HEIGHT_LOW, 0.0D);
                    final Vec3 jumpTwo =
                            scene.spectatorPositions().get(2).add(0.0D, JUMP_HEIGHT_HIGH, 0.0D);
                    placeBot(
                            specLeft,
                            jumpOne,
                            yawTowards(jumpOne, dropFocus),
                            CELEBRATE_PITCH_ONE,
                            false,
                            false);
                    placeBot(
                            specRightBack,
                            jumpTwo,
                            yawTowards(jumpTwo, dropFocus),
                            CELEBRATE_PITCH_TWO,
                            false,
                            false);
                });

        snapClientCamera(context, scene.cameraYaw(), JUNGLE_CAMERA_PITCH_AFTER);
        context.waitTicks(SETTLE_TICKS);
        server.runOnServer(
                minecraftServer -> {
                    bots.get(1)
                            .player()
                            .swing(InteractionHand.MAIN_HAND, SwingAnimation.DEFAULT, true);
                    bots.get(3)
                            .player()
                            .swing(InteractionHand.MAIN_HAND, SwingAnimation.DEFAULT, true);
                });
        context.waitTicks(MID_SWING_TICKS);
        clearHudNoise(context);
        captureShot(context, outputDir, SHOT_TREE_AFTER);
    }

    // -------------------------------------------------------------------------
    // Scene 2: Massive Deep Iron Ore Vein (Before & After)
    // -------------------------------------------------------------------------

    private static void captureIronVeinPair(
            final ClientGameTestContext context,
            final TestDedicatedServerContext server,
            final String playerName,
            final List<GalleryBot> bots,
            final CaveScene scene,
            final Path outputDir) {
        final Vec3 veinFocalPoint = scene.veinCenter();
        final Vec3 originBlockCenter = Vec3.atCenterOf(scene.originOre());

        server.runOnServer(
                minecraftServer -> {
                    final ServerPlayer viewer = player(minecraftServer, playerName);
                    final ServerLevel level = viewer.level();
                    clearItemEntities(level, scene.veinCenter());

                    viewer.setGameMode(GameType.SURVIVAL);
                    equipViewer(viewer, minecraftServer);
                    teleportPlayer(viewer, scene.cameraPos(), scene.cameraYaw(), CAVE_CAMERA_PITCH);

                    final ServerPlayer miner = bots.get(0).player();
                    final ServerPlayer specLeft = bots.get(1).player();
                    final ServerPlayer specRightFront = bots.get(2).player();
                    final ServerPlayer specRightBack = bots.get(3).player();

                    equipMiner(
                            miner,
                            enchantedTool(minecraftServer, Items.DIAMOND_PICKAXE),
                            Items.TORCH);
                    equipSpectator(specLeft, EnumSpectatorKit.IRON_EXPLORER);
                    equipSpectator(specRightFront, EnumSpectatorKit.DIAMOND_SCOUT);
                    equipSpectator(specRightBack, EnumSpectatorKit.CAVE_MINER);

                    placeBot(
                            miner,
                            scene.minerBeforePos(),
                            yawTowards(scene.minerBeforePos(), originBlockCenter),
                            pitchTowards(scene.minerBeforePos(), originBlockCenter, true),
                            true,
                            true);
                    placeBot(
                            specLeft,
                            scene.spectatorPositions().get(0),
                            yawTowards(scene.spectatorPositions().get(0), veinFocalPoint),
                            pitchTowards(scene.spectatorPositions().get(0), veinFocalPoint, false),
                            false,
                            true);
                    placeBot(
                            specRightFront,
                            scene.spectatorPositions().get(1),
                            yawTowards(scene.spectatorPositions().get(1), veinFocalPoint),
                            pitchTowards(scene.spectatorPositions().get(1), veinFocalPoint, false),
                            false,
                            true);
                    placeBot(
                            specRightBack,
                            scene.spectatorPositions().get(2),
                            yawTowards(scene.spectatorPositions().get(2), veinFocalPoint),
                            pitchTowards(scene.spectatorPositions().get(2), veinFocalPoint, false),
                            false,
                            true);

                    level.destroyBlockProgress(
                            miner.getId(), scene.originOre(), MINING_CRACK_STAGE);
                });

        waitForPlayerAt(context, scene.cameraPos());
        snapClientCamera(context, scene.cameraYaw(), CAVE_CAMERA_PITCH);
        verifyBotEquipmentSynced(
                context,
                server,
                List.of(
                        new SyncedItemCheck(bots.get(0).player().getId(), Items.DIAMOND_PICKAXE),
                        new SyncedItemCheck(bots.get(1).player().getId(), Items.IRON_AXE),
                        new SyncedItemCheck(bots.get(2).player().getId(), Items.DIAMOND_PICKAXE),
                        new SyncedItemCheck(bots.get(3).player().getId(), Items.IRON_PICKAXE)));
        waitForSceneReady(context);
        context.waitTicks(LIGHT_SETTLE_TICKS);
        clearHudNoise(context);

        server.runOnServer(
                minecraftServer -> {
                    final ServerPlayer miner = bots.get(0).player();
                    miner.setShiftKeyDown(true);
                    miner.setPose(Pose.CROUCHING);
                    miner.level()
                            .destroyBlockProgress(
                                    miner.getId(), scene.originOre(), MINING_CRACK_STAGE);
                    miner.swing(InteractionHand.MAIN_HAND, SwingAnimation.DEFAULT, true);
                });
        context.waitTicks(MID_SWING_TICKS);
        clearHudNoise(context);
        captureShot(context, outputDir, SHOT_VEIN_BEFORE);

        // Execute genuine VeinMiner ore vein-mining on the massive iron ore vein.
        server.runOnServer(
                minecraftServer -> {
                    final ServerPlayer miner = bots.get(0).player();
                    final ServerLevel level = miner.level();
                    level.destroyBlockProgress(miner.getId(), scene.originOre(), CLEAR_CRACK_STAGE);
                    miner.setShiftKeyDown(true);
                    miner.setPose(Pose.CROUCHING);
                    require(
                            miner.getMainHandItem().is(Items.DIAMOND_PICKAXE)
                                    && miner.getMainHandItem().isEnchanted(),
                            "Miner must hold an enchanted diamond pickaxe before vein-mining.");
                    require(
                            miner.gameMode.destroyBlock(scene.originOre()),
                            "Expected survival miner to break the origin deepslate iron ore.");

                    int remainingOre = 0;
                    for (BlockPos orePos : scene.oreBlocks()) {
                        if (level.getBlockState(orePos).is(Blocks.DEEPSLATE_IRON_ORE)) {
                            remainingOre++;
                        }
                    }
                    require(
                            remainingOre == 0,
                            "Expected VeinMiner to clear all "
                                    + scene.oreBlocks().size()
                                    + " connected deepslate iron ore blocks, but "
                                    + remainingOre
                                    + " remained.");

                    // Mine the exposed raw iron blocks embedded in the vein so they drop naturally
                    // instead of floating in the hollow cavity.
                    miner.setShiftKeyDown(false);
                    for (BlockPos rawPos : scene.rawIronBlocks()) {
                        if (level.getBlockState(rawPos).is(Blocks.RAW_IRON_BLOCK)) {
                            require(
                                    miner.gameMode.destroyBlock(rawPos),
                                    "Expected miner to break raw iron block at " + rawPos);
                        }
                    }

                    placeBot(
                            miner,
                            scene.minerAfterPos(),
                            yawTowards(scene.minerAfterPos(), scene.veinCenter()),
                            32.0F,
                            false,
                            true);
                });

        context.waitTicks(CAVE_DROP_SETTLE_TICKS);
        waitForDropsToLand(context, server, scene.veinCenter(), scene.cameraPos().y + 3.5D);

        server.runOnServer(
                minecraftServer -> {
                    final ServerLevel level = minecraftServer.overworld();
                    final DropSummary rawIronDrops =
                            summarizeGroundDrops(level, scene.veinCenter(), Items.RAW_IRON);
                    final DropSummary rawBlockDrops =
                            summarizeGroundDrops(level, scene.veinCenter(), Items.RAW_IRON_BLOCK);
                    require(
                            rawIronDrops.totalCount() >= CAVE_MIN_RAW_IRON_ITEMS,
                            "Expected natural raw iron drops on the cave floor (items="
                                    + rawIronDrops.totalCount()
                                    + ").");
                    require(
                            rawBlockDrops.totalCount() >= 1,
                            "Expected raw iron block drops on the cave floor.");

                    final Vec3 dropFocus = rawIronDrops.centroid();
                    final ServerPlayer miner = bots.get(0).player();
                    final ServerPlayer specLeft = bots.get(1).player();
                    final ServerPlayer specRightFront = bots.get(2).player();
                    final ServerPlayer specRightBack = bots.get(3).player();

                    placeBot(
                            miner,
                            scene.minerAfterPos(),
                            yawTowards(scene.minerAfterPos(), dropFocus),
                            pitchTowards(scene.minerAfterPos(), dropFocus, false),
                            false,
                            true);
                    placeBot(
                            specRightFront,
                            scene.spectatorPositions().get(1),
                            yawTowards(scene.spectatorPositions().get(1), dropFocus),
                            pitchTowards(scene.spectatorPositions().get(1), dropFocus, false),
                            false,
                            true);

                    final Vec3 jumpOne =
                            scene.spectatorPositions().get(0).add(0.0D, JUMP_HEIGHT_LOW, 0.0D);
                    final Vec3 jumpTwo =
                            scene.spectatorPositions().get(2).add(0.0D, JUMP_HEIGHT_HIGH, 0.0D);
                    placeBot(
                            specLeft,
                            jumpOne,
                            yawTowards(jumpOne, dropFocus),
                            CELEBRATE_PITCH_ONE,
                            false,
                            false);
                    placeBot(
                            specRightBack,
                            jumpTwo,
                            yawTowards(jumpTwo, dropFocus),
                            CELEBRATE_PITCH_TWO,
                            false,
                            false);
                });

        snapClientCamera(context, scene.cameraYaw(), CAVE_CAMERA_PITCH);
        context.waitTicks(SETTLE_TICKS);
        server.runOnServer(
                minecraftServer -> {
                    bots.get(1)
                            .player()
                            .swing(InteractionHand.MAIN_HAND, SwingAnimation.DEFAULT, true);
                    bots.get(3)
                            .player()
                            .swing(InteractionHand.MAIN_HAND, SwingAnimation.DEFAULT, true);
                });
        context.waitTicks(MID_SWING_TICKS);
        clearHudNoise(context);
        captureShot(context, outputDir, SHOT_VEIN_AFTER);
    }

    // -------------------------------------------------------------------------
    // Natural Jungle Giant Tree Scouting
    // -------------------------------------------------------------------------

    private static JungleScene findAndPrepareJungleScene(final ServerLevel level) {
        final BlockPos spawn = level.getRespawnData().pos();
        final BlockPos searchCenter = findLargeJungleInterior(level, spawn);

        final List<MegaTreeCandidate> candidates = scanMegaJungleTrees(level, searchCenter);
        require(
                !candidates.isEmpty(),
                "Could not find a naturally generated 2x2 giant jungle tree near " + searchCenter);

        JungleScene bestScene = null;
        int bestScore = Integer.MIN_VALUE;

        for (MegaTreeCandidate tree : candidates) {
            final Vec3 trunkCenter =
                    new Vec3(
                            tree.baseMin().getX() + 1.0D,
                            tree.baseMin().getY(),
                            tree.baseMin().getZ() + 1.0D);
            for (int step = 0; step < JUNGLE_AZIMUTH_COUNT; step++) {
                final double angleRad = (2.0D * Math.PI * step) / JUNGLE_AZIMUTH_COUNT;
                final Vec3 toCamera = new Vec3(Math.cos(angleRad), 0.0D, Math.sin(angleRad));
                final Vec3 screenRight = new Vec3(toCamera.z, 0.0D, -toCamera.x);

                final int camX = Mth.floor(trunkCenter.x + toCamera.x * JUNGLE_CAMERA_DISTANCE);
                final int camZ = Mth.floor(trunkCenter.z + toCamera.z * JUNGLE_CAMERA_DISTANCE);
                final int camY = groundSurfaceY(level, camX, camZ);
                // Prefer camera 0..2 blocks above tree base so foreground ground drops and all
                // four players stay cleanly visible above the hotbar.
                if (camY < tree.baseMin().getY() || camY > tree.baseMin().getY() + 2) {
                    continue;
                }
                final BlockPos camFeet = new BlockPos(camX, camY, camZ);
                if (!isSolidNaturalGround(level.getBlockState(camFeet.below()))) {
                    continue;
                }

                final Vec3 camPos = new Vec3(camX + HALF_BLOCK, camY, camZ + HALF_BLOCK);
                final BlockPos originLog = chooseClosestTrunkBase(tree.baseMin(), camPos);
                final Vec3 minerBefore =
                        resolveJungleStandPos(
                                level,
                                trunkCenter.add(toCamera.scale(2.1D)).add(screenRight.scale(-1.8D)),
                                tree.baseMin().getY());
                final Vec3 minerAfter =
                        resolveJungleStandPos(
                                level,
                                trunkCenter.add(toCamera.scale(2.6D)).add(screenRight.scale(-2.6D)),
                                tree.baseMin().getY());
                final Vec3 specLeft =
                        resolveJungleStandPos(
                                level,
                                trunkCenter.add(toCamera.scale(2.6D)).add(screenRight.scale(-4.3D)),
                                tree.baseMin().getY());
                final Vec3 specRightFront =
                        resolveJungleStandPos(
                                level,
                                trunkCenter.add(toCamera.scale(2.9D)).add(screenRight.scale(2.6D)),
                                tree.baseMin().getY());
                final Vec3 specRightBack =
                        resolveJungleStandPos(
                                level,
                                trunkCenter.add(toCamera.scale(1.6D)).add(screenRight.scale(4.6D)),
                                tree.baseMin().getY());
                if (minerBefore == null
                        || minerAfter == null
                        || specLeft == null
                        || specRightFront == null
                        || specRightBack == null
                        || minerBefore.y < camPos.y - 0.5D
                        || specRightFront.distanceTo(specRightBack) < 2.1D) {
                    continue;
                }

                final Set<BlockPos> ownLogs = new HashSet<>(tree.connectedLogs());
                if (!hasUnobstructedActorSightline(level, camPos, minerBefore, ownLogs)
                        || !hasUnobstructedActorSightline(level, camPos, specLeft, ownLogs)
                        || !hasUnobstructedActorSightline(level, camPos, specRightFront, ownLogs)
                        || !hasUnobstructedActorSightline(level, camPos, specRightBack, ownLogs)) {
                    continue;
                }

                final int score =
                        scoreJungleVantage(level, tree, trunkCenter, camPos, toCamera, screenRight)
                                + (camY - tree.baseMin().getY()) * 14;
                if (score <= bestScore) {
                    continue;
                }

                final float cameraYaw = yawTowards(camPos, trunkCenter);
                bestScore = score;
                bestScene =
                        new JungleScene(
                                tree.baseMin(),
                                trunkCenter,
                                originLog,
                                tree.connectedLogs(),
                                camPos,
                                cameraYaw,
                                minerBefore,
                                minerAfter,
                                List.of(specLeft, specRightFront, specRightBack));
            }
        }

        require(
                bestScene != null,
                "Could not find a scenic camera vantage around a giant jungle tree.");
        trimJungleSightlineBrush(level, bestScene);
        return bestScene;
    }

    private static BlockPos findLargeJungleInterior(final ServerLevel level, final BlockPos spawn) {
        final int[][] searchOffsets = {
            {0, 0},
            {1600, 0},
            {-1600, 0},
            {0, 1600},
            {0, -1600},
            {2400, 2400},
            {-2400, 2400},
            {2400, -2400},
            {-2400, -2400}
        };
        BlockPos bestCenter = null;
        int bestHits = -1;
        for (int[] offset : searchOffsets) {
            final Pair<BlockPos, Holder<Biome>> match =
                    level.findClosestBiome3d(
                            holder -> holder.is(Biomes.JUNGLE),
                            spawn.offset(offset[0], 0, offset[1]),
                            BIOME_SEARCH_RADIUS,
                            BIOME_HORIZONTAL_STEP,
                            BIOME_VERTICAL_STEP);
            if (match == null) {
                continue;
            }
            final BlockPos edgePos = match.getFirst();
            int sumX = 0;
            int sumZ = 0;
            int hits = 0;
            for (int dx = -120; dx <= 120; dx += 24) {
                for (int dz = -120; dz <= 120; dz += 24) {
                    final BlockPos probe = edgePos.offset(dx, 0, dz);
                    if (level.getBiome(probe).is(Biomes.JUNGLE)) {
                        sumX += probe.getX();
                        sumZ += probe.getZ();
                        hits++;
                    }
                }
            }
            if (hits > bestHits) {
                bestHits = hits;
                bestCenter =
                        hits > 0 ? new BlockPos(sumX / hits, edgePos.getY(), sumZ / hits) : edgePos;
                if (bestHits >= 35) {
                    break;
                }
            }
        }
        require(bestCenter != null, "Could not locate a natural Jungle biome in the normal world.");
        return bestCenter;
    }

    private static List<MegaTreeCandidate> scanMegaJungleTrees(
            final ServerLevel level, final BlockPos center) {
        final List<MegaTreeCandidate> found = new ArrayList<>();
        final Set<Long> seenBases = new HashSet<>();
        final int minChunkX = SectionPos.blockToSectionCoord(center.getX() - JUNGLE_SCAN_RADIUS);
        final int maxChunkX = SectionPos.blockToSectionCoord(center.getX() + JUNGLE_SCAN_RADIUS);
        final int minChunkZ = SectionPos.blockToSectionCoord(center.getZ() - JUNGLE_SCAN_RADIUS);
        final int maxChunkZ = SectionPos.blockToSectionCoord(center.getZ() + JUNGLE_SCAN_RADIUS);

        for (int cx = minChunkX; cx <= maxChunkX; cx++) {
            for (int cz = minChunkZ; cz <= maxChunkZ; cz++) {
                level.getChunk(cx, cz);
            }
        }

        int jungleLogsSeen = 0;
        int twoByTwoBasesSeen = 0;
        int rejectedHeight = 0;
        int rejectedSize = 0;
        int maxConnectedSeen = 0;

        for (int x = center.getX() - JUNGLE_SCAN_RADIUS;
                x <= center.getX() + JUNGLE_SCAN_RADIUS;
                x++) {
            for (int z = center.getZ() - JUNGLE_SCAN_RADIUS;
                    z <= center.getZ() + JUNGLE_SCAN_RADIUS;
                    z++) {
                final int top = heightAt(level, Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
                final int minY = Math.max(level.getMinY() + 1, top - MAX_TRUNK_SCAN_HEIGHT);
                for (int y = minY; y <= top; y++) {
                    final BlockPos pos = new BlockPos(x, y, z);
                    if (!level.getBlockState(pos).is(Blocks.JUNGLE_LOG)) {
                        continue;
                    }
                    jungleLogsSeen++;
                    if (!isTwoByTwoJungleLogs(level, pos)) {
                        continue;
                    }
                    // Only consider the lowest 2x2 layer of the trunk.
                    if (isTwoByTwoJungleLogs(level, pos.below())) {
                        continue;
                    }
                    twoByTwoBasesSeen++;
                    final long baseKey = pos.asLong();
                    if (!seenBases.add(baseKey)) {
                        continue;
                    }
                    final int trunkHeight = measureTwoByTwoTrunkHeight(level, pos);
                    if (trunkHeight < MIN_MEGA_TREE_HEIGHT) {
                        rejectedHeight++;
                        continue;
                    }
                    final List<BlockPos> connected = collectConnectedJungleLogs(level, pos);
                    maxConnectedSeen = Math.max(maxConnectedSeen, connected.size());
                    if (connected.size() < MIN_MEGA_TREE_LOGS
                            || connected.size() > MAX_MEGA_TREE_LOGS) {
                        rejectedSize++;
                        continue;
                    }
                    found.add(new MegaTreeCandidate(pos, trunkHeight, connected));
                }
            }
        }

        if (found.isEmpty()) {
            throw new AssertionError(
                    "No 2x2 giant jungle tree near "
                            + center
                            + " (biome="
                            + level.getBiome(center).getRegisteredName()
                            + ", jungleLogs="
                            + jungleLogsSeen
                            + ", twoByTwoBases="
                            + twoByTwoBasesSeen
                            + ", rejectedHeight="
                            + rejectedHeight
                            + ", rejectedSize="
                            + rejectedSize
                            + ", maxConnected="
                            + maxConnectedSeen
                            + ").");
        }
        found.sort(Comparator.comparingInt(MegaTreeCandidate::trunkHeight).reversed());
        return found;
    }

    private static boolean isTwoByTwoJungleLogs(final ServerLevel level, final BlockPos minCorner) {
        return level.getBlockState(minCorner).is(Blocks.JUNGLE_LOG)
                && level.getBlockState(minCorner.east()).is(Blocks.JUNGLE_LOG)
                && level.getBlockState(minCorner.south()).is(Blocks.JUNGLE_LOG)
                && level.getBlockState(minCorner.east().south()).is(Blocks.JUNGLE_LOG);
    }

    private static boolean hasNaturalTrunkSoil(final ServerLevel level, final BlockPos minCorner) {
        int soilCount = 0;
        for (int dx = 0; dx <= 1; dx++) {
            for (int dz = 0; dz <= 1; dz++) {
                final BlockState below = level.getBlockState(minCorner.offset(dx, -1, dz));
                if (below.is(BlockTags.DIRT)) {
                    soilCount++;
                }
            }
        }
        return soilCount >= 3;
    }

    private static int measureTwoByTwoTrunkHeight(
            final ServerLevel level, final BlockPos minCorner) {
        int height = 0;
        while (height < MAX_TRUNK_SCAN_HEIGHT
                && isTwoByTwoJungleLogs(level, minCorner.above(height))) {
            height++;
        }
        return height;
    }

    private static List<BlockPos> collectConnectedJungleLogs(
            final ServerLevel level, final BlockPos origin) {
        final LongArrayList extra =
                VeinSearch.connectedBlocks(
                        origin,
                        VeinMinerConfig.DEFAULT_MAX_TREE_BLOCKS,
                        EnumAdjacencyMode.FACES_EDGES_CORNERS,
                        (cx, cz) -> true,
                        pos -> level.getBlockState(pos).is(Blocks.JUNGLE_LOG));
        final List<BlockPos> all = new ArrayList<>(extra.size() + 1);
        all.add(origin);
        for (long packed : extra) {
            all.add(BlockPos.of(packed));
        }
        return all;
    }

    private static int scoreJungleVantage(
            final ServerLevel level,
            final MegaTreeCandidate tree,
            final Vec3 trunkCenter,
            final Vec3 camPos,
            final Vec3 toCamera,
            final Vec3 right) {
        int score = tree.trunkHeight() * 6;
        final Set<BlockPos> ownLogs = new HashSet<>(tree.connectedLogs());

        // Penalize blocking trees, leaves, or terrain between camera and trunk.
        final Vec3 camEye = camPos.add(0.0D, 1.6D, 0.0D);
        for (int heightSample = 1; heightSample <= 15; heightSample += 3) {
            final Vec3 target = trunkCenter.add(0.0D, heightSample, 0.0D);
            for (double frac = 0.12D; frac <= 0.85D; frac += 0.08D) {
                final Vec3 point = camEye.lerp(target, frac);
                final BlockPos check = BlockPos.containing(point);
                if (ownLogs.contains(check)) {
                    continue;
                }
                final BlockState state = level.getBlockState(check);
                if (state.is(BlockTags.LOGS)) {
                    score -= 40;
                } else if (state.is(BlockTags.LEAVES)) {
                    score -= 8;
                } else if (!isPassable(state) && !state.is(Blocks.VINE)) {
                    score -= 30;
                }
            }
        }

        // Reward gentle ground across the foreground clearing.
        for (int lat = -5; lat <= 5; lat += 2) {
            for (int depth = 2; depth <= 6; depth += 2) {
                final int sx = Mth.floor(trunkCenter.x + toCamera.x * depth + right.x * lat);
                final int sz = Mth.floor(trunkCenter.z + toCamera.z * depth + right.z * lat);
                final int sy = groundSurfaceY(level, sx, sz);
                final int delta = Math.abs(sy - tree.baseMin().getY());
                if (delta <= 1) {
                    score += 4;
                } else if (delta > 3) {
                    score -= 10;
                }
            }
        }
        return score;
    }

    private static BlockPos chooseClosestTrunkBase(final BlockPos minCorner, final Vec3 camPos) {
        final List<BlockPos> corners =
                List.of(minCorner, minCorner.east(), minCorner.south(), minCorner.east().south());
        return corners.stream()
                .min(Comparator.comparingDouble(pos -> Vec3.atCenterOf(pos).distanceToSqr(camPos)))
                .orElse(minCorner);
    }

    private static Vec3 resolveJungleStandPos(
            final ServerLevel level, final Vec3 approx, final int baseY) {
        final int x = Mth.floor(approx.x);
        final int z = Mth.floor(approx.z);
        final int y = groundSurfaceY(level, x, z);
        if (Math.abs(y - baseY) > JUNGLE_MAX_ELEVATION_DELTA) {
            return null;
        }
        final BlockPos feet = new BlockPos(x, y, z);
        if (!isSolidNaturalGround(level.getBlockState(feet.below()))) {
            return null;
        }
        return new Vec3(x + HALF_BLOCK, y, z + HALF_BLOCK);
    }

    private static int groundSurfaceY(final ServerLevel level, final int x, final int z) {
        int y = heightAt(level, Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
        while (y > level.getMinY() + 1) {
            final BlockState below = level.getBlockState(new BlockPos(x, y - 1, z));
            if (below.is(BlockTags.LOGS) || below.is(BlockTags.LEAVES) || isPassable(below)) {
                y--;
            } else {
                break;
            }
        }
        return y;
    }

    private static int heightAt(
            final ServerLevel level, final Heightmap.Types type, final int x, final int z) {
        return level.getChunk(SectionPos.blockToSectionCoord(x), SectionPos.blockToSectionCoord(z))
                        .getHeight(
                                type, SectionPos.sectionRelative(x), SectionPos.sectionRelative(z))
                + 1;
    }

    private static boolean isSolidNaturalGround(final BlockState state) {
        return !isPassable(state)
                && state.getFluidState().isEmpty()
                && !state.is(BlockTags.LEAVES)
                && !state.is(BlockTags.LOGS);
    }

    private static boolean hasUnobstructedActorSightline(
            final ServerLevel level,
            final Vec3 camPos,
            final Vec3 actorPos,
            final Set<BlockPos> ownLogs) {
        final Vec3 camEye = camPos.add(0.0D, 1.6D, 0.0D);
        final Vec3 actorChest = actorPos.add(0.0D, 1.2D, 0.0D);
        for (double frac = 0.08D; frac <= 0.90D; frac += 0.05D) {
            final BlockPos check = BlockPos.containing(camEye.lerp(actorChest, frac));
            if (ownLogs.contains(check)) {
                return false;
            }
            final BlockState state = level.getBlockState(check);
            if (state.is(BlockTags.LOGS)
                    || (!isPassable(state)
                            && !state.is(BlockTags.LEAVES)
                            && !state.is(Blocks.VINE))) {
                return false;
            }
        }
        return true;
    }

    /**
     * Gently trims only obstructing jungle undergrowth/bushes inside the narrow camera-to-trunk
     * sightline, player sightlines, and stump clearing while keeping the giant tree and surrounding
     * jungle untouched.
     */
    private static void trimJungleSightlineBrush(final ServerLevel level, final JungleScene scene) {
        final Set<BlockPos> protectedLogs = new HashSet<>(scene.connectedLogs());
        final Vec3 camEye = scene.cameraPos().add(0.0D, 1.6D, 0.0D);

        final List<Vec3> sightTargets = new ArrayList<>();
        for (int targetHeight = 0; targetHeight <= 14; targetHeight += 2) {
            sightTargets.add(scene.trunkCenter().add(0.0D, targetHeight, 0.0D));
        }
        sightTargets.add(scene.minerBeforePos().add(0.0D, 1.1D, 0.0D));
        sightTargets.add(scene.minerAfterPos().add(0.0D, 1.1D, 0.0D));
        for (Vec3 spec : scene.spectatorPositions()) {
            sightTargets.add(spec.add(0.0D, 1.1D, 0.0D));
            sightTargets.add(spec.add(0.0D, 2.2D, 0.0D));
        }

        for (Vec3 target : sightTargets) {
            for (double frac = 0.05D; frac <= 0.90D; frac += 0.04D) {
                final Vec3 point = camEye.lerp(target, frac);
                final BlockPos center = BlockPos.containing(point);
                for (int dx = -1; dx <= 1; dx++) {
                    for (int dy = -1; dy <= 1; dy++) {
                        for (int dz = -1; dz <= 1; dz++) {
                            final BlockPos pos = center.offset(dx, dy, dz);
                            if (protectedLogs.contains(pos)) {
                                continue;
                            }
                            // Never touch the giant tree's upper canopy leaves.
                            if (pos.getY() >= scene.baseMin().getY() + 12
                                    && pos.distSqr(scene.baseMin()) < 81.0D) {
                                continue;
                            }
                            final BlockState state = level.getBlockState(pos);
                            if (state.is(BlockTags.LEAVES)
                                    || state.is(Blocks.VINE)
                                    || state.is(Blocks.BAMBOO)
                                    || state.is(Blocks.LARGE_FERN)
                                    || state.is(Blocks.FERN)
                                    || state.is(Blocks.SHORT_GRASS)
                                    || state.is(Blocks.TALL_GRASS)) {
                                level.setBlock(
                                        pos, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
                            }
                        }
                    }
                }
            }
        }

        // Clear low grass/ferns in a small natural clearing right around the tree stump so dropped
        // jungle logs sit cleanly visible on the jungle floor.
        final BlockPos stumpCenter = BlockPos.containing(scene.trunkCenter());
        for (int dx = -5; dx <= 5; dx++) {
            for (int dz = -5; dz <= 5; dz++) {
                if (dx * dx + dz * dz > 27) {
                    continue;
                }
                for (int dy = -1; dy <= 3; dy++) {
                    final BlockPos pos = stumpCenter.offset(dx, dy, dz);
                    if (protectedLogs.contains(pos)) {
                        continue;
                    }
                    final BlockState state = level.getBlockState(pos);
                    if (state.is(Blocks.SHORT_GRASS)
                            || state.is(Blocks.TALL_GRASS)
                            || state.is(Blocks.FERN)
                            || state.is(Blocks.LARGE_FERN)
                            || state.is(Blocks.VINE)
                            || state.is(Blocks.BAMBOO)) {
                        level.setBlock(pos, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
                    }
                }
            }
        }

        // Clear standing headroom for camera and actors.
        final List<Vec3> pads = new ArrayList<>();
        pads.add(scene.cameraPos());
        pads.add(scene.minerBeforePos());
        pads.add(scene.minerAfterPos());
        pads.addAll(scene.spectatorPositions());
        for (Vec3 pad : pads) {
            final BlockPos feet = BlockPos.containing(pad);
            for (int dy = 0; dy <= 3; dy++) {
                final BlockPos pos = feet.above(dy);
                if (!protectedLogs.contains(pos)) {
                    final BlockState state = level.getBlockState(pos);
                    if (!state.isAir()) {
                        level.setBlock(pos, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
                    }
                }
            }
        }
    }

    // -------------------------------------------------------------------------
    // Natural Deep Cave & Massive Iron Ore Vein Scouting
    // -------------------------------------------------------------------------

    private static CaveScene findAndPrepareCaveScene(final ServerLevel level) {
        final BlockPos spawn = level.getRespawnData().pos();
        final int minChunkX = SectionPos.blockToSectionCoord(spawn.getX() - CAVE_SCAN_RADIUS);
        final int maxChunkX = SectionPos.blockToSectionCoord(spawn.getX() + CAVE_SCAN_RADIUS);
        final int minChunkZ = SectionPos.blockToSectionCoord(spawn.getZ() - CAVE_SCAN_RADIUS);
        final int maxChunkZ = SectionPos.blockToSectionCoord(spawn.getZ() + CAVE_SCAN_RADIUS);
        for (int cx = minChunkX; cx <= maxChunkX; cx++) {
            for (int cz = minChunkZ; cz <= maxChunkZ; cz++) {
                level.getChunk(cx, cz);
            }
        }

        CaveCandidate best = null;
        int bestScore = Integer.MIN_VALUE;

        for (int x = spawn.getX() - CAVE_SCAN_RADIUS;
                x <= spawn.getX() + CAVE_SCAN_RADIUS;
                x += CAVE_SCAN_STEP) {
            for (int z = spawn.getZ() - CAVE_SCAN_RADIUS;
                    z <= spawn.getZ() + CAVE_SCAN_RADIUS;
                    z += CAVE_SCAN_STEP) {
                for (int y = CAVE_MIN_Y; y <= CAVE_MAX_Y; y += CAVE_Y_STEP) {
                    final BlockPos floorPos = new BlockPos(x, y - 1, z);
                    if (!isDeepCaveRock(level.getBlockState(floorPos))) {
                        continue;
                    }
                    final BlockPos camFeet = new BlockPos(x, y, z);
                    if (!hasCaveAirColumn(level, camFeet, CAVE_MIN_CEILING)) {
                        continue;
                    }
                    for (Direction wallDir : HORIZONTAL_DIRECTIONS) {
                        final CaveCandidate candidate = evaluateCaveWall(level, camFeet, wallDir);
                        if (candidate != null && candidate.score() > bestScore) {
                            bestScore = candidate.score();
                            best = candidate;
                        }
                    }
                }
            }
        }

        require(
                best != null,
                "Could not locate a naturally generated deep deepslate cave chamber.");
        return buildIronVeinInNaturalCave(level, best);
    }

    private static CaveCandidate evaluateCaveWall(
            final ServerLevel level, final BlockPos camFeet, final Direction wallDir) {
        final Direction rightDir = wallDir.getClockWise();
        // Require clear open cavern air from camera to 1 block before wall.
        int wallDistance = -1;
        for (int dist = 5; dist <= CAVE_CAMERA_DISTANCE + 3; dist++) {
            final BlockPos probe = camFeet.relative(wallDir, dist).above(1);
            if (!level.getBlockState(probe).isAir()) {
                if (dist >= CAVE_CAMERA_DISTANCE - 1
                        && isDeepCaveRock(level.getBlockState(probe))) {
                    wallDistance = dist;
                }
                break;
            }
        }
        if (wallDistance < 0) {
            return null;
        }

        // Verify wide open air across the cavern between camera and wall (no water/lava flooding).
        int openAirCount = 0;
        for (int dist = 1; dist < wallDistance - 1; dist++) {
            for (int lat = -3; lat <= 3; lat++) {
                for (int dy = 0; dy <= 4; dy++) {
                    final BlockPos pos =
                            camFeet.relative(wallDir, dist).relative(rightDir, lat).above(dy);
                    final BlockState state = level.getBlockState(pos);
                    if (!state.getFluidState().isEmpty()) {
                        return null;
                    }
                    if (state.isAir()) {
                        openAirCount++;
                    }
                }
            }
        }
        if (openAirCount < 140) {
            return null;
        }

        // Count solid natural wall blocks available to hold a dramatic massive iron ore vein,
        // rewarding directly exposed vertical cave faces rather than shadowed recessed overhangs.
        final BlockPos wallCenter = camFeet.relative(wallDir, wallDistance).above(2);
        int solidWallCount = 0;
        int exposedFaceCount = 0;
        int tuffCount = 0;
        int naturalOreCount = 0;
        for (int lat = -CAVE_WALL_HALF_WIDTH; lat <= CAVE_WALL_HALF_WIDTH; lat++) {
            for (int dy = -2; dy <= CAVE_WALL_HEIGHT - 2; dy++) {
                final BlockPos front = wallCenter.relative(rightDir, lat).above(dy);
                if (isDeepCaveRock(level.getBlockState(front))
                        && level.getBlockState(front.relative(wallDir.getOpposite())).isAir()) {
                    exposedFaceCount++;
                }
                for (int depth = 0; depth <= 2; depth++) {
                    final BlockPos pos =
                            wallCenter.relative(rightDir, lat).above(dy).relative(wallDir, depth);
                    final BlockState state = level.getBlockState(pos);
                    if (!state.getFluidState().isEmpty()) {
                        return null;
                    }
                    if (isDeepCaveRock(state)) {
                        solidWallCount++;
                        if (state.is(Blocks.TUFF)) {
                            tuffCount++;
                        } else if (state.is(Blocks.DEEPSLATE_IRON_ORE)) {
                            naturalOreCount++;
                        }
                    }
                }
            }
        }
        if (solidWallCount < 160 || exposedFaceCount < 28) {
            return null;
        }

        // Ensure solid walkable cave floor between camera and vein, preferring level floor so
        // mined drops spill cleanly onto the cave floor in full view.
        int floorSupport = 0;
        int flatFloorBonus = 0;
        for (int dist = 0; dist < wallDistance; dist++) {
            for (int lat = -3; lat <= 3; lat++) {
                final BlockPos ground =
                        findCaveFloor(
                                level, camFeet.relative(wallDir, dist).relative(rightDir, lat));
                if (ground != null && Math.abs(ground.getY() - camFeet.getY()) <= 2) {
                    floorSupport++;
                    if (ground.getY() <= camFeet.getY()) {
                        flatFloorBonus += 4;
                    }
                }
            }
        }
        if (floorSupport < 30) {
            return null;
        }

        final int score =
                openAirCount
                        + solidWallCount * 2
                        + exposedFaceCount * 12
                        + flatFloorBonus
                        + tuffCount * 6
                        + naturalOreCount * 15;
        return new CaveCandidate(camFeet, wallDir, rightDir, wallDistance, wallCenter, score);
    }

    private static CaveScene buildIronVeinInNaturalCave(
            final ServerLevel level, final CaveCandidate candidate) {
        final BlockPos wallCenter = candidate.wallCenter();
        final Direction intoWall = candidate.wallDir();
        final Direction towardCam = intoWall.getOpposite();
        final Direction rightDir = candidate.rightDir();

        // Collect natural solid cave wall blocks in an organic multi-lobe volume (never placing
        // blocks into open cave air so the natural cave wall contour stays completely authentic).
        final List<BlockPos> veinShell = new ArrayList<>();
        final List<BlockPos> veinCore = new ArrayList<>();

        for (int lat = -6; lat <= 6; lat++) {
            for (int dy = -2; dy <= 5; dy++) {
                for (int depth = -1; depth <= 3; depth++) {
                    final BlockPos pos =
                            wallCenter.relative(rightDir, lat).above(dy).relative(intoWall, depth);
                    final BlockState state = level.getBlockState(pos);
                    if (!isDeepCaveRock(state)) {
                        continue;
                    }
                    // Organic sweeping double-lobe vein shape (classic vanilla tuff iron vein).
                    final double lobe1 =
                            ((lat + 1.8D) / 3.9D) * ((lat + 1.8D) / 3.9D)
                                    + ((dy - 1.1D) / 2.8D) * ((dy - 1.1D) / 2.8D)
                                    + ((depth - 0.7D) / 2.2D) * ((depth - 0.7D) / 2.2D);
                    final double lobe2 =
                            ((lat - 2.1D) / 3.7D) * ((lat - 2.1D) / 3.7D)
                                    + ((dy + 0.4D) / 2.7D) * ((dy + 0.4D) / 2.7D)
                                    + ((depth - 0.7D) / 2.2D) * ((depth - 0.7D) / 2.2D);
                    final double metric = Math.min(lobe1, lobe2);
                    if (metric <= 1.60D) {
                        veinShell.add(pos);
                    }
                    if (metric <= 1.12D) {
                        veinCore.add(pos);
                    }
                }
            }
        }

        // First paint the surrounding organic tuff ribbon around the vein.
        for (BlockPos pos : veinShell) {
            if (isExposedToAir(level, pos)
                    || ((pos.getX() * 31 + pos.getY() * 17 + pos.getZ() * 13) & 3) != 0) {
                level.setBlock(pos, Blocks.TUFF.defaultBlockState(), Block.UPDATE_ALL);
            }
        }

        // Pick an exposed anchor block near the lower-left of the vein as the mining origin,
        // then grow a guaranteed 100% connected cluster of ~88 DEEPSLATE_IRON_ORE blocks!
        final Set<BlockPos> coreSet = new HashSet<>(veinCore);
        veinCore.sort(
                Comparator.comparingInt((BlockPos pos) -> isExposedToAir(level, pos) ? 0 : 1)
                        .thenComparingDouble(pos -> pos.distSqr(wallCenter)));
        require(!veinCore.isEmpty(), "Natural cave wall did not contain enough solid blocks.");

        final BlockPos seed = veinCore.getFirst();
        final List<BlockPos> oreBlocks = new ArrayList<>();
        final Set<BlockPos> oreSet = new HashSet<>();
        final List<BlockPos> frontier = new ArrayList<>();
        frontier.add(seed);
        oreSet.add(seed);

        int cursor = 0;
        while (cursor < frontier.size() && oreBlocks.size() < CAVE_TARGET_ORE_COUNT) {
            final BlockPos current = frontier.get(cursor++);
            oreBlocks.add(current);
            final List<BlockPos> neighbors = new ArrayList<>();
            for (int dx = -1; dx <= 1; dx++) {
                for (int dy = -1; dy <= 1; dy++) {
                    for (int dz = -1; dz <= 1; dz++) {
                        if (dx == 0 && dy == 0 && dz == 0) {
                            continue;
                        }
                        final BlockPos next = current.offset(dx, dy, dz);
                        if (coreSet.contains(next) && oreSet.add(next)) {
                            neighbors.add(next);
                        }
                    }
                }
            }
            // Prefer exposed face blocks so the massive vein looks unmistakably huge from the cave!
            neighbors.sort(
                    Comparator.comparingInt((BlockPos pos) -> isExposedToAir(level, pos) ? 0 : 1)
                            .thenComparingDouble(pos -> pos.distSqr(wallCenter)));
            frontier.addAll(neighbors);
        }

        require(
                oreBlocks.size() >= CAVE_MIN_ORE_COUNT,
                "Expected at least "
                        + CAVE_MIN_ORE_COUNT
                        + " connected iron ore blocks, built "
                        + oreBlocks.size());

        for (BlockPos pos : oreBlocks) {
            level.setBlock(pos, Blocks.DEEPSLATE_IRON_ORE.defaultBlockState(), Block.UPDATE_ALL);
        }

        // Embed 5-6 exposed RAW_IRON_BLOCK pockets organically across the massive vein without
        // disconnecting the DEEPSLATE_IRON_ORE graph.
        final List<BlockPos> rawIronBlocks = new ArrayList<>();
        final List<BlockPos> exposedCandidates =
                oreBlocks.stream()
                        .filter(pos -> isExposedToAir(level, pos))
                        .sorted(
                                Comparator.comparingInt(
                                        pos ->
                                                Integer.hashCode(
                                                        pos.getX() * 73856093
                                                                ^ pos.getY() * 19349663
                                                                ^ pos.getZ() * 83492791)))
                        .toList();

        for (BlockPos candidateRaw : exposedCandidates) {
            if (rawIronBlocks.size() >= CAVE_TARGET_RAW_BLOCKS) {
                break;
            }
            // Space raw iron blocks out naturally across the vein.
            boolean tooClose = false;
            for (BlockPos existing : rawIronBlocks) {
                if (existing.distSqr(candidateRaw) < 6.0D) {
                    tooClose = true;
                    break;
                }
            }
            if (tooClose) {
                continue;
            }
            level.setBlock(
                    candidateRaw, Blocks.RAW_IRON_BLOCK.defaultBlockState(), Block.UPDATE_ALL);
            if (remainsFullyConnected(level, oreBlocks, candidateRaw, rawIronBlocks)) {
                rawIronBlocks.add(candidateRaw);
            } else {
                level.setBlock(
                        candidateRaw,
                        Blocks.DEEPSLATE_IRON_ORE.defaultBlockState(),
                        Block.UPDATE_ALL);
            }
        }

        final Set<BlockPos> rawSet = new HashSet<>(rawIronBlocks);
        final List<BlockPos> finalOreBlocks =
                oreBlocks.stream().filter(pos -> !rawSet.contains(pos)).toList();

        // Pick a lower-front exposed DEEPSLATE_IRON_ORE block as the miner's target block.
        final BlockPos originOre =
                finalOreBlocks.stream()
                        .filter(pos -> isExposedToAir(level, pos))
                        .min(
                                Comparator.comparingInt((BlockPos pos) -> pos.getY())
                                        .thenComparingDouble(
                                                pos ->
                                                        pos.distSqr(
                                                                candidate
                                                                        .camFeet()
                                                                        .relative(
                                                                                intoWall,
                                                                                candidate
                                                                                                .wallDistance()
                                                                                        - 1)
                                                                        .relative(
                                                                                rightDir
                                                                                        .getOpposite(),
                                                                                1))))
                        .orElse(finalOreBlocks.getFirst());

        // Compute realistic walkable cave floor positions for camera, miner, and 3 spectators.
        final Vec3 camPos =
                new Vec3(
                        candidate.camFeet().getX() + HALF_BLOCK,
                        candidate.camFeet().getY(),
                        candidate.camFeet().getZ() + HALF_BLOCK);
        final Vec3 veinCenter = Vec3.atCenterOf(wallCenter);

        final Vec3 minerBefore =
                resolveCaveStandPos(
                        level,
                        originOre.relative(towardCam, 2).relative(rightDir.getOpposite(), 1),
                        candidate.camFeet().getY());
        final Vec3 minerAfter =
                resolveCaveStandPos(
                        level,
                        wallCenter.relative(towardCam, 3).relative(rightDir.getOpposite(), 2),
                        candidate.camFeet().getY());
        final Vec3 specLeft =
                resolveCaveStandPos(
                        level,
                        wallCenter.relative(towardCam, 2).relative(rightDir.getOpposite(), 3),
                        candidate.camFeet().getY());
        final Vec3 specRightFront =
                resolveCaveStandPos(
                        level,
                        wallCenter.relative(towardCam, 3).relative(rightDir, 2),
                        candidate.camFeet().getY());
        final Vec3 specRightBack =
                resolveCaveStandPos(
                        level,
                        wallCenter.relative(towardCam, 3).relative(rightDir, 3),
                        candidate.camFeet().getY());

        // Ensure clear headroom above standing spots and place warm natural survival torches
        // across the cave floor and walls (never attached to ore blocks that will be mined!).
        final Set<BlockPos> veinAll = new HashSet<>(finalOreBlocks);
        veinAll.addAll(rawIronBlocks);
        placeCaveTorches(level, candidate, veinAll);

        final float cameraYaw = yawTowards(camPos, veinCenter);
        return new CaveScene(
                veinCenter,
                originOre,
                finalOreBlocks,
                rawIronBlocks,
                camPos,
                cameraYaw,
                minerBefore,
                minerAfter,
                List.of(specLeft, specRightFront, specRightBack));
    }

    private static boolean remainsFullyConnected(
            final ServerLevel level,
            final List<BlockPos> allOrePositions,
            final BlockPos removed,
            final List<BlockPos> alreadyRemoved) {
        final Set<BlockPos> excluded = new HashSet<>(alreadyRemoved);
        excluded.add(removed);
        BlockPos start = null;
        int expectedCount = 0;
        for (BlockPos pos : allOrePositions) {
            if (!excluded.contains(pos)) {
                expectedCount++;
                if (start == null) {
                    start = pos;
                }
            }
        }
        if (start == null) {
            return false;
        }
        final LongArrayList reached =
                VeinSearch.connectedBlocks(
                        start,
                        VeinMinerConfig.DEFAULT_MAX_ORE_BLOCKS,
                        EnumAdjacencyMode.FACES_EDGES_CORNERS,
                        (cx, cz) -> true,
                        pos -> level.getBlockState(pos).is(Blocks.DEEPSLATE_IRON_ORE));
        return reached.size() + 1 >= expectedCount;
    }

    private static void placeCaveTorches(
            final ServerLevel level,
            final CaveCandidate candidate,
            final Set<BlockPos> veinBlocks) {
        final Direction intoWall = candidate.wallDir();
        final Direction rightDir = candidate.rightDir();
        final BlockPos cam = candidate.camFeet();

        // Floor torches scattered naturally across the caving chamber and right in front of the
        // vein for warm, bright survival caving lighting (both before and inside the hollow
        // cavity).
        final int[][] floorOffsets = {
            {2, -3},
            {2, 3},
            {4, -3},
            {4, 3},
            {5, -4},
            {5, 0},
            {5, 4},
            {candidate.wallDistance() - 2, -4},
            {candidate.wallDistance() - 2, -1},
            {candidate.wallDistance() - 2, 2},
            {candidate.wallDistance() - 2, 4},
            {candidate.wallDistance() - 1, -3},
            {candidate.wallDistance() - 1, 0},
            {candidate.wallDistance() - 1, 3}
        };
        for (int[] offset : floorOffsets) {
            final BlockPos targetCol =
                    cam.relative(intoWall, offset[0]).relative(rightDir, offset[1]);
            final BlockPos floorAir = findCaveFloor(level, targetCol);
            if (floorAir == null) {
                continue;
            }
            final BlockPos support = floorAir.below();
            if (veinBlocks.contains(support) || !level.getBlockState(floorAir).isAir()) {
                continue;
            }
            if (level.getBlockState(support).isFaceSturdy(level, support, Direction.UP)) {
                level.setBlock(floorAir, Blocks.TORCH.defaultBlockState(), Block.UPDATE_ALL);
            }
        }

        // Wall torches flanking the sides and upper tuff rim of the massive vein so the cave wall
        // and hollowed-out cavity are warmly lit with zero muddy shadows.
        final int[] wallLats = {-6, -5, -3, 0, 3, 5, 6};
        final int[] wallHeights = {2, 4, 5, 5, 5, 4, 2};
        for (int i = 0; i < wallLats.length; i++) {
            for (int depth = -1; depth <= 1; depth++) {
                final BlockPos wallBlock =
                        candidate
                                .wallCenter()
                                .relative(rightDir, wallLats[i])
                                .above(wallHeights[i] - 2)
                                .relative(intoWall, depth);
                final BlockPos frontAir = wallBlock.relative(intoWall.getOpposite());
                if (!veinBlocks.contains(wallBlock)
                        && level.getBlockState(frontAir).isAir()
                        && level.getBlockState(wallBlock)
                                .isFaceSturdy(level, wallBlock, intoWall.getOpposite())) {
                    level.setBlock(
                            frontAir,
                            Blocks.WALL_TORCH
                                    .defaultBlockState()
                                    .setValue(WallTorchBlock.FACING, intoWall.getOpposite()),
                            Block.UPDATE_ALL);
                    break;
                }
            }
        }
    }

    private static Vec3 resolveCaveStandPos(
            final ServerLevel level, final BlockPos hint, final int referenceY) {
        final BlockPos exact =
                findCaveFloor(level, new BlockPos(hint.getX(), referenceY, hint.getZ()));
        if (exact != null && Math.abs(exact.getY() - referenceY) <= 2) {
            return new Vec3(exact.getX() + HALF_BLOCK, exact.getY(), exact.getZ() + HALF_BLOCK);
        }
        // Fallback: search adjacent 1-block ring for natural cave floor.
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                final BlockPos nearby =
                        findCaveFloor(
                                level,
                                new BlockPos(hint.getX() + dx, referenceY, hint.getZ() + dz));
                if (nearby != null && Math.abs(nearby.getY() - referenceY) <= 2) {
                    return new Vec3(
                            nearby.getX() + HALF_BLOCK, nearby.getY(), nearby.getZ() + HALF_BLOCK);
                }
            }
        }
        // Ensure solid deepslate footing if the natural floor dips slightly.
        final BlockPos feet = new BlockPos(hint.getX(), referenceY, hint.getZ());
        if (level.getBlockState(feet.below()).isAir()) {
            level.setBlock(feet.below(), Blocks.DEEPSLATE.defaultBlockState(), Block.UPDATE_ALL);
        }
        for (int dy = 0; dy <= 2; dy++) {
            if (!level.getBlockState(feet.above(dy)).isAir()) {
                level.setBlock(feet.above(dy), Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
            }
        }
        return new Vec3(feet.getX() + HALF_BLOCK, feet.getY(), feet.getZ() + HALF_BLOCK);
    }

    private static BlockPos findCaveFloor(final ServerLevel level, final BlockPos around) {
        for (int dy = 2; dy >= -3; dy--) {
            final BlockPos feet = around.above(dy);
            if (level.getBlockState(feet).isAir()
                    && level.getBlockState(feet.above()).isAir()
                    && level.getBlockState(feet.above(2)).isAir()
                    && isDeepCaveRock(level.getBlockState(feet.below()))) {
                return feet;
            }
        }
        return null;
    }

    private static boolean hasCaveAirColumn(
            final ServerLevel level, final BlockPos start, final int height) {
        for (int dy = 0; dy < height; dy++) {
            if (!level.getBlockState(start.above(dy)).isAir()) {
                return false;
            }
        }
        return true;
    }

    private static boolean isDeepCaveRock(final BlockState state) {
        return state.is(Blocks.DEEPSLATE)
                || state.is(Blocks.TUFF)
                || state.is(Blocks.STONE)
                || state.is(Blocks.ANDESITE)
                || state.is(Blocks.DIORITE)
                || state.is(Blocks.GRANITE)
                || state.is(Blocks.DEEPSLATE_IRON_ORE)
                || state.is(Blocks.DEEPSLATE_COAL_ORE)
                || state.is(Blocks.DEEPSLATE_COPPER_ORE)
                || state.is(Blocks.DEEPSLATE_REDSTONE_ORE)
                || state.is(Blocks.DEEPSLATE_GOLD_ORE)
                || state.is(Blocks.DEEPSLATE_LAPIS_ORE)
                || state.is(Blocks.DEEPSLATE_DIAMOND_ORE);
    }

    private static boolean isExposedToAir(final ServerLevel level, final BlockPos pos) {
        for (Direction direction : Direction.values()) {
            if (level.getBlockState(pos.relative(direction)).isAir()) {
                return true;
            }
        }
        return false;
    }

    // -------------------------------------------------------------------------
    // Player Gear, Posing, Sync & Screenshot Helpers
    // -------------------------------------------------------------------------

    private static void equipViewer(final ServerPlayer viewer, final MinecraftServer server) {
        viewer.getInventory().clearContent();
        viewer.getInventory().setItem(SLOT_SWORD, new ItemStack(Items.DIAMOND_SWORD));
        viewer.getInventory().setItem(SLOT_PICKAXE, enchantedTool(server, Items.DIAMOND_PICKAXE));
        viewer.getInventory().setItem(SLOT_AXE, new ItemStack(Items.DIAMOND_AXE));
        viewer.getInventory().setItem(SLOT_TORCH, new ItemStack(Items.TORCH, TORCH_STACK_COUNT));
        viewer.getInventory()
                .setItem(SLOT_STEAK, new ItemStack(Items.COOKED_BEEF, STEAK_STACK_COUNT));
        viewer.getInventory()
                .setItem(SLOT_COBBLE, new ItemStack(Items.COBBLESTONE, COBBLE_STACK_COUNT));
        viewer.getInventory()
                .setItem(SLOT_PLANKS, new ItemStack(Items.JUNGLE_PLANKS, PLANKS_STACK_COUNT));
        viewer.getInventory().setItem(SLOT_WATER, new ItemStack(Items.WATER_BUCKET));
        viewer.getInventory().setSelectedSlot(SLOT_EMPTY);
        viewer.setItemSlot(EquipmentSlot.HEAD, new ItemStack(Items.IRON_HELMET));
        viewer.setItemSlot(EquipmentSlot.CHEST, new ItemStack(Items.DIAMOND_CHESTPLATE));
        viewer.setItemSlot(EquipmentSlot.LEGS, new ItemStack(Items.IRON_LEGGINGS));
        viewer.setItemSlot(EquipmentSlot.FEET, new ItemStack(Items.IRON_BOOTS));
        viewer.setItemSlot(EquipmentSlot.OFFHAND, ItemStack.EMPTY);
        viewer.experienceLevel = VIEWER_XP_LEVEL;
        viewer.experienceProgress = 0.65F;
        restoreVitals(viewer);
    }

    private static void equipMiner(
            final ServerPlayer miner, final ItemStack mainHand, final Item offHandItem) {
        miner.getInventory().clearContent();
        fillSurvivalBackpack(miner);
        miner.setItemSlot(EquipmentSlot.HEAD, ItemStack.EMPTY);
        miner.setItemSlot(EquipmentSlot.CHEST, new ItemStack(Items.DIAMOND_CHESTPLATE));
        miner.setItemSlot(EquipmentSlot.LEGS, new ItemStack(Items.IRON_LEGGINGS));
        miner.setItemSlot(EquipmentSlot.FEET, new ItemStack(Items.DIAMOND_BOOTS));
        miner.setItemSlot(EquipmentSlot.MAINHAND, mainHand);
        miner.setItemSlot(EquipmentSlot.OFFHAND, new ItemStack(offHandItem));
        restoreVitals(miner);
    }

    private static void equipSpectator(final ServerPlayer bot, final EnumSpectatorKit kit) {
        bot.getInventory().clearContent();
        fillSurvivalBackpack(bot);
        switch (kit) {
            case IRON_EXPLORER -> {
                bot.setItemSlot(EquipmentSlot.HEAD, ItemStack.EMPTY);
                bot.setItemSlot(EquipmentSlot.CHEST, new ItemStack(Items.IRON_CHESTPLATE));
                bot.setItemSlot(EquipmentSlot.LEGS, new ItemStack(Items.IRON_LEGGINGS));
                bot.setItemSlot(EquipmentSlot.FEET, new ItemStack(Items.GOLDEN_BOOTS));
                bot.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.IRON_AXE));
                bot.setItemSlot(EquipmentSlot.OFFHAND, new ItemStack(Items.TORCH));
            }
            case DIAMOND_SCOUT -> {
                bot.setItemSlot(EquipmentSlot.HEAD, ItemStack.EMPTY);
                bot.setItemSlot(EquipmentSlot.CHEST, new ItemStack(Items.DIAMOND_CHESTPLATE));
                bot.setItemSlot(EquipmentSlot.LEGS, new ItemStack(Items.IRON_LEGGINGS));
                bot.setItemSlot(EquipmentSlot.FEET, new ItemStack(Items.IRON_BOOTS));
                bot.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.DIAMOND_PICKAXE));
                bot.setItemSlot(EquipmentSlot.OFFHAND, new ItemStack(Items.TORCH));
            }
            case FOREST_RANGER -> {
                bot.setItemSlot(EquipmentSlot.HEAD, ItemStack.EMPTY);
                bot.setItemSlot(EquipmentSlot.CHEST, new ItemStack(Items.NETHERITE_CHESTPLATE));
                bot.setItemSlot(EquipmentSlot.LEGS, new ItemStack(Items.DIAMOND_LEGGINGS));
                bot.setItemSlot(EquipmentSlot.FEET, new ItemStack(Items.IRON_BOOTS));
                bot.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.DIAMOND_SWORD));
                bot.setItemSlot(EquipmentSlot.OFFHAND, new ItemStack(Items.TORCH));
            }
            case CAVE_MINER -> {
                bot.setItemSlot(EquipmentSlot.HEAD, new ItemStack(Items.GOLDEN_HELMET));
                bot.setItemSlot(EquipmentSlot.CHEST, new ItemStack(Items.IRON_CHESTPLATE));
                bot.setItemSlot(EquipmentSlot.LEGS, new ItemStack(Items.DIAMOND_LEGGINGS));
                bot.setItemSlot(EquipmentSlot.FEET, new ItemStack(Items.DIAMOND_BOOTS));
                bot.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.IRON_PICKAXE));
                bot.setItemSlot(EquipmentSlot.OFFHAND, new ItemStack(Items.TORCH));
            }
        }
        restoreVitals(bot);
    }

    private static ItemStack enchantedTool(final MinecraftServer server, final Item tool) {
        final ItemStack stack = new ItemStack(tool);
        final Registry<Enchantment> enchantments =
                server.registryAccess().lookupOrThrow(Registries.ENCHANTMENT);
        stack.enchant(enchantments.getOrThrow(Enchantments.EFFICIENCY), EFFICIENCY_LEVEL);
        stack.enchant(enchantments.getOrThrow(Enchantments.UNBREAKING), UNBREAKING_LEVEL);
        return stack;
    }

    private static void fillSurvivalBackpack(final ServerPlayer bot) {
        // Fill non-selected inventory slots with full stacks of cobble/torches so bots never
        // vacuum up newly dropped logs or ore items while posing for after shots.
        final int size = bot.getInventory().getNonEquipmentItems().size();
        for (int slot = 0; slot < size; slot++) {
            bot.getInventory()
                    .setItem(
                            slot,
                            new ItemStack(
                                    Items.COBBLESTONE, Items.COBBLESTONE.getDefaultMaxStackSize()));
        }
        bot.getInventory().setSelectedSlot(0);
    }

    private static void waitForDropsToLand(
            final ClientGameTestContext context,
            final TestDedicatedServerContext server,
            final Vec3 center,
            final double maxAirY) {
        final AABB box =
                new AABB(center, center)
                        .inflate(DROP_SCAN_RADIUS, DROP_SCAN_HEIGHT * 2.0D, DROP_SCAN_RADIUS);
        ClientGameTestWaits.waitForServer(
                context,
                server,
                minecraftServer -> {
                    final ServerLevel level = minecraftServer.overworld();
                    for (ItemEntity item : level.getEntitiesOfClass(ItemEntity.class, box)) {
                        if (!item.onGround() && item.getY() > maxAirY) {
                            return false;
                        }
                    }
                    return true;
                },
                80,
                "dropped items settle onto the ground");
    }

    private static void restoreVitals(final ServerPlayer player) {
        player.setHealth(player.getMaxHealth());
        player.getFoodData().setFoodLevel(FoodConstants.MAX_FOOD);
    }

    private static void placeBot(
            final ServerPlayer bot,
            final Vec3 pos,
            final float yaw,
            final float pitch,
            final boolean crouching,
            final boolean onGround) {
        bot.setGameMode(GameType.SURVIVAL);
        bot.setShiftKeyDown(crouching);
        bot.setPose(crouching ? Pose.CROUCHING : Pose.STANDING);
        bot.setOnGround(onGround);
        teleportPlayer(bot, pos, yaw, pitch);
        bot.setOnGround(onGround);
    }

    private static void teleportPlayer(
            final ServerPlayer player, final Vec3 pos, final float yaw, final float pitch) {
        player.teleportTo(player.level(), pos.x, pos.y, pos.z, Set.of(), yaw, pitch, true);
        player.setYHeadRot(yaw);
        player.setYBodyRot(yaw);
        player.setDeltaMovement(Vec3.ZERO);
    }

    private static void snapClientCamera(
            final ClientGameTestContext context, final float yaw, final float pitch) {
        context.runOnClient(
                client -> {
                    if (client.player != null) {
                        client.player.getInventory().setSelectedSlot(SLOT_EMPTY);
                        client.player.setYRot(yaw);
                        client.player.setXRot(pitch);
                        client.player.yRotO = yaw;
                        client.player.xRotO = pitch;
                    }
                });
    }

    private static void waitForPlayerAt(final ClientGameTestContext context, final Vec3 target) {
        context.waitFor(
                client ->
                        client.player != null
                                && client.player.position().distanceTo(target)
                                        < SYNC_DISTANCE_TOLERANCE,
                SYNC_TIMEOUT_TICKS);
    }

    private static void verifyBotEquipmentSynced(
            final ClientGameTestContext context,
            final TestDedicatedServerContext server,
            final List<SyncedItemCheck> checks) {
        context.waitFor(
                client -> {
                    if (client.level == null) {
                        return false;
                    }
                    for (SyncedItemCheck check : checks) {
                        final Entity entity = client.level.getEntity(check.entityId());
                        if (!(entity instanceof Player remote)
                                || !remote.getMainHandItem().is(check.expectedItem())) {
                            return false;
                        }
                    }
                    return true;
                },
                SYNC_TIMEOUT_TICKS);
    }

    private static void waitForSceneReady(final ClientGameTestContext context) {
        ClientGameTestWaits.waitForChunkWindow(
                context, CHUNK_WINDOW_RADIUS, CHUNK_WAIT_TIMEOUT_TICKS);
        ClientGameTestWaits.waitForRenderSettled(
                context, RENDER_STABLE_TICKS, RENDER_WAIT_TIMEOUT_TICKS);
        context.waitTicks(SETTLE_TICKS);
    }

    private static void clearHudNoise(final ClientGameTestContext context) {
        ClientGameTestCommands.clearChat(context);
        context.runOnClient(
                client -> {
                    client.gui.hud.getChat().clearMessages(false);
                    client.gui.hud.setOverlayMessage(Component.empty(), false);
                });
        context.waitTick();
    }

    private static void captureShot(
            final ClientGameTestContext context, final Path outputDir, final String name) {
        context.takeScreenshot(
                TestScreenshotOptions.of(name)
                        .disableCounterPrefix()
                        .withSize(SCREENSHOT_WIDTH, SCREENSHOT_HEIGHT)
                        .withDestinationDir(outputDir));
    }

    private static void clearItemEntities(final ServerLevel level, final Vec3 center) {
        final AABB box =
                new AABB(center, center)
                        .inflate(DROP_SCAN_RADIUS, DROP_SCAN_HEIGHT, DROP_SCAN_RADIUS);
        level.getEntitiesOfClass(ItemEntity.class, box).forEach(Entity::discard);
    }

    private static DropSummary summarizeGroundDrops(
            final ServerLevel level, final Vec3 center, final Item expectedItem) {
        final AABB box =
                new AABB(center, center)
                        .inflate(DROP_SCAN_RADIUS, DROP_SCAN_HEIGHT, DROP_SCAN_RADIUS);
        int stacks = 0;
        int total = 0;
        double sumX = 0.0D;
        double sumY = 0.0D;
        double sumZ = 0.0D;
        for (ItemEntity entity : level.getEntitiesOfClass(ItemEntity.class, box)) {
            if (!entity.getItem().is(expectedItem)) {
                continue;
            }
            stacks++;
            total += entity.getItem().getCount();
            sumX += entity.getX();
            sumY += entity.getY();
            sumZ += entity.getZ();
        }
        final Vec3 centroid =
                stacks > 0
                        ? new Vec3(sumX / stacks, sumY / stacks + QUARTER_BLOCK, sumZ / stacks)
                        : center;
        return new DropSummary(stacks, total, centroid);
    }

    private static boolean isPassable(final BlockState state) {
        return state.isAir() || state.canBeReplaced();
    }

    private static float yawTowards(final Vec3 from, final Vec3 to) {
        final Vec3 delta = to.subtract(from);
        return (float) Math.toDegrees(Math.atan2(delta.z, delta.x)) - QUARTER_TURN_DEGREES;
    }

    private static float pitchTowards(final Vec3 from, final Vec3 to, final boolean crouching) {
        final double eyeHeight =
                crouching
                        ? EntityTypes.PLAYER.getDimensions().eyeHeight() - 0.35D
                        : EntityTypes.PLAYER.getDimensions().eyeHeight();
        final Vec3 delta = to.subtract(from.add(0.0D, eyeHeight, 0.0D));
        final double horizontal = Math.hypot(delta.x, delta.z);
        return Mth.clamp(
                (float) -Math.toDegrees(Math.atan2(delta.y, horizontal)),
                -HALF_TURN_DEGREES / 2.0F,
                HALF_TURN_DEGREES / 2.0F);
    }

    private static ServerPlayer player(final MinecraftServer server, final String name) {
        final ServerPlayer player = server.getPlayerList().getPlayerByName(name);
        require(player != null, "Expected player " + name + " to remain connected.");
        return player;
    }

    private static void require(final boolean condition, final String message) {
        if (!condition) {
            throw new AssertionError(message);
        }
    }

    private enum EnumSpectatorKit {
        IRON_EXPLORER,
        DIAMOND_SCOUT,
        FOREST_RANGER,
        CAVE_MINER
    }

    private record MegaTreeCandidate(
            BlockPos baseMin, int trunkHeight, List<BlockPos> connectedLogs) {}

    private record JungleScene(
            BlockPos baseMin,
            Vec3 trunkCenter,
            BlockPos originLog,
            List<BlockPos> connectedLogs,
            Vec3 cameraPos,
            float cameraYaw,
            Vec3 minerBeforePos,
            Vec3 minerAfterPos,
            List<Vec3> spectatorPositions) {}

    private record CaveCandidate(
            BlockPos camFeet,
            Direction wallDir,
            Direction rightDir,
            int wallDistance,
            BlockPos wallCenter,
            int score) {}

    private record CaveScene(
            Vec3 veinCenter,
            BlockPos originOre,
            List<BlockPos> oreBlocks,
            List<BlockPos> rawIronBlocks,
            Vec3 cameraPos,
            float cameraYaw,
            Vec3 minerBeforePos,
            Vec3 minerAfterPos,
            List<Vec3> spectatorPositions) {}

    private record SyncedItemCheck(int entityId, Item expectedItem) {}

    private record DropSummary(int stackCount, int totalCount, Vec3 centroid) {}

    private static final class GalleryBot implements AutoCloseable {
        private final MinecraftServer server;
        private final ServerPlayer player;
        private final Connection connection;
        private final EmbeddedChannel channel;

        private GalleryBot(
                final MinecraftServer server,
                final ServerPlayer player,
                final Connection connection,
                final EmbeddedChannel channel) {
            this.server = server;
            this.player = player;
            this.connection = connection;
            this.channel = channel;
        }

        private static GalleryBot join(
                final MinecraftServer server, final ServerLevel level, final String name) {
            final GameProfile profile = UUIDUtil.createOfflineProfile(name);
            final ServerPlayer player =
                    new ServerPlayer(server, level, profile, ClientInformation.createDefault());
            final ServerPlayer[] playerRef = new ServerPlayer[] {player};
            final Connection connection = new Connection(PacketFlow.SERVERBOUND);
            final EmbeddedChannel channel =
                    new EmbeddedChannel(
                            new ChannelOutboundHandlerAdapter() {
                                @Override
                                public void write(
                                        final ChannelHandlerContext ctx,
                                        final Object msg,
                                        final ChannelPromise promise) {
                                    if (msg instanceof ClientboundKeepAlivePacket keepAlive) {
                                        final ServerPlayer target = playerRef[0];
                                        if (target != null && target.connection != null) {
                                            server.execute(
                                                    () ->
                                                            target.connection.handleKeepAlive(
                                                                    new ServerboundKeepAlivePacket(
                                                                            keepAlive.getId())));
                                        }
                                    }
                                    // Swallow outbound packets after Connection records
                                    // packetListener (Connection.java:194-210 in 26.3).
                                    ReferenceCountUtil.release(msg);
                                    promise.setSuccess();
                                }
                            },
                            connection);
            server.getPlayerList()
                    .placeNewPlayer(
                            connection, player, CommonListenerCookie.createInitial(profile, false));
            player.connection.handleAcceptPlayerLoad(new ServerboundPlayerLoadedPacket());
            player.setGameMode(GameType.SURVIVAL);
            // ServerConnectionListener.tick() drives Connection.tick() -> ServerPlayer.doTick(),
            // which syncs equipment changes, poses and animations to tracking clients
            // (ServerConnectionListener.java:168-178, ServerPlayer.java:657-660 in 26.3).
            final List<Connection> connections = server.getConnection().getConnections();
            synchronized (connections) {
                connections.add(connection);
            }
            return new GalleryBot(server, player, connection, channel);
        }

        private ServerPlayer player() {
            return this.player;
        }

        @Override
        public void close() {
            final List<Connection> connections = this.server.getConnection().getConnections();
            synchronized (connections) {
                connections.remove(this.connection);
            }
            try {
                this.player.stopUsingItem();
                this.player.stopRiding();
                this.server.getPlayerList().remove(this.player);
            } finally {
                this.channel.close();
            }
        }
    }
}
