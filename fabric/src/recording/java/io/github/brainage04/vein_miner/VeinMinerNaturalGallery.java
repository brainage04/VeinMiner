package io.github.brainage04.vein_miner;

import com.google.common.collect.ImmutableMultimap;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.authlib.GameProfile;
import com.mojang.authlib.properties.Property;
import com.mojang.authlib.properties.PropertyMap;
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
import java.io.IOException;
import java.lang.reflect.Field;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.PriorityQueue;
import java.util.Properties;
import java.util.Set;
import java.util.UUID;
import java.util.function.Supplier;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestDedicatedServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.screenshot.TestScreenshotOptions;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.minecraft.client.CameraType;
import net.minecraft.client.gui.screens.worldselection.WorldCreationUiState;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.client.resources.DefaultPlayerSkin;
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
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Avatar;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.player.PlayerModelType;
import net.minecraft.world.entity.player.PlayerSkin;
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
    private static final String ROSTER_PROPERTY = "vein_miner.gallery.roster";
    private static final String GALLERY_SEED = requireProperty("gallery.seed");
    private static final int BOT_COUNT = 4;
    private static final String DELUXE_DAVE_NAME = "Deluxe_Dave";
    private static final List<String> DEFAULT_BOT_NAMES = List.of("Sam", "Kai", "Noor", "Maya");

    // ClientGameTestRecordingHud.HUD_ID (ClientGameTestRecordingHud.java:20) is private with no
    // public hide API; removing the element hides the top-right recording and performance panels
    // for clean store gallery captures.
    private static final Identifier RECORDING_HUD_ID =
            Identifier.fromNamespaceAndPath(
                    MinecraftModConventions.MOD_ID, "gametest_recording_feedback");

    private static final int SCREENSHOT_WIDTH = 1920;
    private static final int SCREENSHOT_HEIGHT = 1080;
    private static final int GALLERY_GUI_SCALE = 3;
    private static final int GALLERY_SIMULATION_DISTANCE = 8;
    private static final int GALLERY_FOV = 70;
    private static final int GALLERY_DISTANCE_CHUNKS = 32;
    private static final int CHUNK_WINDOW_RADIUS = 7;
    private static final int CHUNK_WAIT_TIMEOUT_TICKS = 900;
    private static final int RENDER_STABLE_TICKS = 10;
    private static final int RENDER_WAIT_TIMEOUT_TICKS = 500;
    private static final int SYNC_TIMEOUT_TICKS = 120;
    private static final int SKIN_LOAD_TIMEOUT_TICKS = 200;
    private static final int DROP_LAND_TIMEOUT_TICKS = 80;
    private static final int SETTLE_TICKS = 6;
    private static final int LIGHT_SETTLE_TICKS = 10;
    private static final int MID_SWING_TICKS = 2;
    private static final int TREE_DROP_SETTLE_TICKS = 68;
    private static final int CAVE_DROP_SETTLE_TICKS = 45;
    private static final int MAX_PLAYERS = 8;
    private static final int DAYTIME_TICKS = 6000;
    private static final int ABSORPTION_DURATION_TICKS = 2400;
    private static final int MINING_CRACK_STAGE = 6;
    private static final int CLEAR_CRACK_STAGE = -1;

    private static final int EFFICIENCY_LEVEL = 5;
    private static final int SHARPNESS_LEVEL = 4;
    private static final int UNBREAKING_LEVEL = 3;

    private static final int JUNGLE_VIEWER_XP_LEVEL = 14;
    private static final float JUNGLE_VIEWER_XP_PROGRESS = 0.42F;
    private static final float JUNGLE_VIEWER_HEALTH = 18.0F;
    private static final int JUNGLE_VIEWER_FOOD = 17;
    private static final int JUNGLE_STEAK_COUNT = 19;
    private static final int JUNGLE_GAPPLE_COUNT = 3;
    private static final int JUNGLE_COBBLE_COUNT = 43;
    private static final int JUNGLE_ARROW_COUNT = 28;
    private static final int JUNGLE_TORCH_COUNT = 37;
    private static final int JUNGLE_PLANKS_COUNT = 24;
    private static final int JUNGLE_SWORD_DAMAGE = 42;
    private static final int JUNGLE_AXE_DAMAGE = 29;
    private static final int JUNGLE_SHOVEL_DAMAGE = 15;
    private static final int JUNGLE_PICKAXE_DAMAGE = 61;

    private static final int CAVE_VIEWER_XP_LEVEL = 31;
    private static final float CAVE_VIEWER_XP_PROGRESS = 0.76F;
    private static final float CAVE_VIEWER_HEALTH = 20.0F;
    private static final int CAVE_VIEWER_FOOD = 19;
    private static final int CAVE_CARROT_COUNT = 34;
    private static final int CAVE_GAPPLE_COUNT = 7;
    private static final int CAVE_DEEPSLATE_COUNT = 52;
    private static final int CAVE_ARROW_COUNT = 51;
    private static final int CAVE_TORCH_COUNT = 46;
    private static final int CAVE_SWORD_DAMAGE = 88;
    private static final int CAVE_PICKAXE_DAMAGE = 143;

    private static final int SLOT_SWORD = 0;
    private static final int SLOT_AXE_OR_ROD = 1;
    private static final int SLOT_SHOVEL_OR_BOW = 2;
    private static final int SLOT_PICKAXE = 3;
    private static final int SLOT_REGULAR_FOOD = 4;
    private static final int SLOT_GOLDEN_APPLE = 5;
    private static final int SLOT_LAVA = 6;
    private static final int SLOT_BLOCKS = 7;
    private static final int SLOT_WATER = 8;
    private static final int BACKPACK_SLOT_FIRST = 9;

    private static final double HALF_BLOCK = 0.5D;
    private static final double QUARTER_BLOCK = 0.25D;
    private static final float QUARTER_TURN_DEGREES = 90.0F;
    private static final float HALF_TURN_DEGREES = 180.0F;
    private static final double SYNC_DISTANCE_TOLERANCE = 1.0D;
    private static final double CAMERA_LOCK_POS_TOLERANCE = 0.01D;
    private static final float CAMERA_LOCK_ANGLE_TOLERANCE = 0.05F;

    private static final int BIOME_SEARCH_RADIUS = 4096;
    private static final int BIOME_HORIZONTAL_STEP = 32;
    private static final int BIOME_VERTICAL_STEP = 64;
    private static final int JUNGLE_INTERIOR_RADIUS = 120;
    private static final int JUNGLE_INTERIOR_STEP = 24;
    private static final int JUNGLE_INTERIOR_HIT_TARGET = 35;

    private static final int JUNGLE_SCAN_RADIUS = 96;
    private static final int MIN_MEGA_TREE_HEIGHT = 12;
    private static final int MIN_MEGA_TREE_LOGS = 48;
    private static final int MAX_MEGA_TREE_LOGS = 248;
    private static final int MAX_TRUNK_SCAN_HEIGHT = 36;
    private static final int JUNGLE_AZIMUTH_COUNT = 16;
    private static final double JUNGLE_CAMERA_DISTANCE = 11.5D;
    private static final int JUNGLE_MAX_ELEVATION_DELTA = 3;
    private static final int JUNGLE_MAX_CAMERA_RISE = 2;
    private static final int CANOPY_PROTECT_MIN_HEIGHT = 12;
    private static final int CANOPY_PROTECT_RADIUS_SQ = 81;
    private static final int STUMP_CLEAR_RADIUS = 5;
    private static final int STUMP_CLEAR_RADIUS_SQ = 27;
    private static final float JUNGLE_CAMERA_PITCH = -5.0F;
    private static final float MINER_AFTER_TREE_PITCH = 38.0F;
    private static final double JUNGLE_LOOK_UP_HEIGHT = 13.0D;
    private static final double TREE_GROUND_MARGIN = 2.5D;
    private static final int JUNGLE_MIN_DROP_ITEMS = 40;
    private static final int JUNGLE_MIN_DROP_STACKS = 6;

    private static final int CAVE_SCAN_RADIUS = 160;
    private static final int CAVE_SCAN_STEP = 6;
    private static final int CAVE_MIN_Y = -46;
    private static final int CAVE_MAX_Y = -14;
    private static final int CAVE_Y_STEP = 2;
    private static final int CAVE_MIN_CEILING = 7;
    private static final int CAVE_MIN_ACTOR_HEADROOM = 4;
    private static final int CAVE_CAMERA_DISTANCE = 8;
    private static final int CAVE_WALL_HALF_WIDTH = 5;
    private static final int CAVE_WALL_HEIGHT = 6;
    private static final int CAVE_MIN_OPEN_AIR = 140;
    private static final int CAVE_MIN_SOLID_WALL = 160;
    private static final int CAVE_MIN_EXPOSED_FACE = 28;
    private static final int CAVE_MIN_FLOOR_SUPPORT = 30;
    private static final int CAVE_TARGET_ORE_COUNT = 48;
    private static final int CAVE_TARGET_RAW_BLOCKS = 4;
    private static final int CAVE_MIN_ORE_COUNT = 34;
    private static final int CAVE_MIN_RAW_IRON_ITEMS = 28;
    private static final int CAVE_MIN_RAW_IRON_BLOCKS = 3;
    private static final double RAW_IRON_MIN_SPACING_SQ = 7.0D;
    private static final float CAVE_CAMERA_PITCH = -3.0F;
    private static final float MINER_AFTER_CAVE_PITCH = 32.0F;
    private static final double CAVE_GROUND_MARGIN = 3.5D;

    private static final double JUMP_HEIGHT_LOW = 0.78D;
    private static final double JUMP_HEIGHT_HIGH = 1.06D;
    private static final double JUNGLE_DROP_FOCUS_Y_OFFSET = 0.35D;
    private static final double JUNGLE_DROP_MIN_SAME_ITEM_SPACING_SQ = 0.68D;
    private static final double JUNGLE_DROP_MIN_ACTOR_CLEARANCE_SQ = 0.45D;
    private static final double JUNGLE_DROP_SPAWN_Y_OFFSET = 0.12D;
    private static final int JUNGLE_SCATTER_LOG_STACK_TARGET = 32;
    private static final int JUNGLE_SCATTER_SAPLING_STACKS = 10;
    private static final int JUNGLE_SCATTER_STICK_STACKS = 8;
    private static final int JUNGLE_SAPLING_STACK_MIN = 1;
    private static final int JUNGLE_SAPLING_STACK_VARIATION = 2;
    private static final int JUNGLE_STICK_STACK_MIN = 2;
    private static final int JUNGLE_STICK_STACK_VARIATION = 2;
    private static final int JUNGLE_SAPLING_PREFERRED_STRIDE = 5;
    private static final int JUNGLE_STICK_PREFERRED_STRIDE = 7;
    private static final double JUNGLE_SAPLING_OFFSET_LAT = 0.32D;
    private static final double JUNGLE_SAPLING_OFFSET_FWD = -0.26D;
    private static final double JUNGLE_STICK_OFFSET_LAT = -0.28D;
    private static final double JUNGLE_STICK_OFFSET_FWD = 0.30D;
    private static final double JUNGLE_GRID_FWD_MIN = -1.6D;
    private static final double JUNGLE_GRID_FWD_MAX = 4.4D;
    private static final double JUNGLE_GRID_LAT_MIN = -4.2D;
    private static final double JUNGLE_GRID_LAT_MAX = 4.2D;
    private static final double JUNGLE_GRID_STEP = 0.95D;
    private static final double JUNGLE_GRID_ODD_ROW_SHIFT = 0.45D;
    private static final int JUNGLE_JITTER_LAT_PRIME = 37;
    private static final int JUNGLE_JITTER_FWD_PRIME = 53;
    private static final int JUNGLE_JITTER_BUCKETS = 11;
    private static final int JUNGLE_JITTER_CENTER = 5;
    private static final double JUNGLE_JITTER_SCALE = 0.035D;
    private static final double JUNGLE_ELLIPSE_LAT_RADIUS = 4.6D;
    private static final double JUNGLE_ELLIPSE_FWD_CENTER = 1.3D;
    private static final double JUNGLE_ELLIPSE_FWD_RADIUS = 3.3D;
    private static final double JUNGLE_CLEARING_HEART_FWD = 1.4D;
    private static final int JUNGLE_SAPLING_START_OFFSET = 3;
    private static final int JUNGLE_STICK_START_OFFSET = 5;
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
        final Path outputDir = Path.of(requireProperty(OUTPUT_DIR_PROPERTY));
        final int chunkWindowRadius = CHUNK_WINDOW_RADIUS;
        final String playerName = context.computeOnClient(client -> client.getUser().getName());
        final GalleryRoster roster = loadGalleryRoster(playerName);

        context.runOnClient(
                client -> {
                    HudElementRegistry.removeElement(RECORDING_HUD_ID);
                    client.options.guiScale().set(GALLERY_GUI_SCALE);
                    client.options.renderDistance().set(GALLERY_DISTANCE_CHUNKS);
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
                                    level.getSeed() == Long.parseLong(GALLERY_SEED),
                                    "Wrong gallery world seed: " + level.getSeed());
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
                                            JUNGLE_CAMERA_PITCH));

                            joinBots(minecraftServer, level, roster.jungleBots(), bots);
                        });

                ClientGameTestServers.connectToDedicatedServer(
                        context, server, "VeinMiner Natural Gallery");
                connected = true;
                ClientGameTestServers.assertClientWorldAndPlayerAvailable(context);
                java.util.ServiceLoader.load(FabricClientGameTest.class).stream()
                        .filter(
                                provider ->
                                        provider.type()
                                                .getName()
                                                .equals(
                                                        "io.github.brainage04.gallery.GalleryTerrain"))
                        .findFirst()
                        .orElseThrow(
                                () ->
                                        new IllegalStateException(
                                                "Missing GalleryTerrain: run with MMC gallery.init.gradle"))
                        .get()
                        .runTest(context);
                waitForBotSkins(context, roster.jungleBots());
                applySlimArmOverrideIfPresent(
                        context, roster.jungleBots(), playerName, DELUXE_DAVE_NAME);
                context.runOnClient(
                        client -> {
                            client.options.renderDistance().set(GALLERY_DISTANCE_CHUNKS);
                            client.options.broadcastOptions();
                            client.options.particles().set(ParticleStatus.ALL);
                            client.options.setCameraType(CameraType.FIRST_PERSON);
                            client.gui.hud.getChat().clearMessages(false);
                            client.gui.hud.setOverlayMessage(Component.empty(), false);
                        });

                captureJungleTreePair(
                        context,
                        server,
                        playerName,
                        bots,
                        jungleHolder[0],
                        chunkWindowRadius,
                        outputDir);

                if (!roster.caveBots().equals(roster.jungleBots())) {
                    server.runOnServer(
                            minecraftServer -> {
                                closeAllBots(bots);
                                bots.clear();
                                joinBots(
                                        minecraftServer,
                                        minecraftServer.overworld(),
                                        roster.caveBots(),
                                        bots);
                            });
                    waitForBotSkins(context, roster.caveBots());
                    applySlimArmOverrideIfPresent(
                            context, roster.caveBots(), playerName, DELUXE_DAVE_NAME);
                }

                captureIronVeinPair(
                        context,
                        server,
                        playerName,
                        bots,
                        caveHolder[0],
                        chunkWindowRadius,
                        outputDir);
            } finally {
                try {
                    if (!bots.isEmpty()) {
                        server.runOnServer(minecraftServer -> closeAllBots(bots));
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
        properties.setProperty("view-distance", Integer.toString(GALLERY_DISTANCE_CHUNKS));
        properties.setProperty(
                "simulation-distance", Integer.toString(GALLERY_SIMULATION_DISTANCE));
        properties.setProperty("spawn-protection", "0");
        properties.setProperty("difficulty", "peaceful");
        properties.setProperty("white-list", "false");
        properties.setProperty("max-players", Integer.toString(MAX_PLAYERS));
        properties.setProperty("max-tick-time", "-1");
        return properties;
    }

    private static void configureDaylightAndRules(final MinecraftServer server) {
        server.getCommands()
                .performPrefixedCommand(
                        server.createCommandSourceStack().withSuppressedOutput(),
                        "time set " + DAYTIME_TICKS);
        server.getCommands()
                .performPrefixedCommand(
                        server.createCommandSourceStack().withSuppressedOutput(), "weather clear");
        server.getGameRules().set(GameRules.ADVANCE_TIME, false, server);
        server.getGameRules().set(GameRules.ADVANCE_WEATHER, false, server);
        server.getGameRules().set(GameRules.SPAWN_MOBS, false, server);
        server.getGameRules().set(GameRules.SHOW_ADVANCEMENT_MESSAGES, false, server);
        server.getGameRules().set(GameRules.RESPAWN_RADIUS, 0, server);
        server.getGameRules().set(GameRules.LOCATOR_BAR, false, server);
        server.getGameRules().set(GameRules.NATURAL_HEALTH_REGENERATION, false, server);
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

    private static void captureJungleTreePair(
            final ClientGameTestContext context,
            final TestDedicatedServerContext server,
            final String playerName,
            final List<GalleryBot> bots,
            final JungleScene scene,
            final int chunkWindowRadius,
            final Path outputDir) {
        final Vec3 trunkLookUpTarget = scene.trunkCenter().add(0.0D, JUNGLE_LOOK_UP_HEIGHT, 0.0D);
        final Vec3 originBlockCenter = Vec3.atCenterOf(scene.originLog());

        server.runOnServer(
                minecraftServer -> {
                    final ServerPlayer viewer = player(minecraftServer, playerName);
                    final ServerLevel level = viewer.level();
                    clearItemEntities(level, scene.trunkCenter());

                    viewer.setGameMode(GameType.SURVIVAL);
                    equipViewer(viewer, minecraftServer, EnumPlaythrough.JUNGLE_TREE);
                    teleportPlayer(
                            viewer, scene.cameraPos(), scene.cameraYaw(), JUNGLE_CAMERA_PITCH);

                    final ServerPlayer miner = bots.get(0).player();
                    final ServerPlayer specLeft = bots.get(1).player();
                    final ServerPlayer specRightFront = bots.get(2).player();
                    final ServerPlayer specRightBack = bots.get(3).player();

                    equipMiner(
                            miner,
                            enchantedTool(minecraftServer, Items.DIAMOND_AXE),
                            Items.SHIELD,
                            EnumMinerKit.JUNGLE_LUMBERJACK);
                    equipSpectator(specLeft, EnumSpectatorKit.IRON_SHIELD_SCOUT);
                    equipSpectator(specRightFront, EnumSpectatorKit.DIAMOND_EXPLORER);
                    equipSpectator(specRightBack, EnumSpectatorKit.DIAMOND_FIGHTER);

                    placeBot(
                            miner,
                            scene.minerBeforePos(),
                            yawTowards(scene.minerBeforePos(), originBlockCenter),
                            pitchTowards(miner, scene.minerBeforePos(), originBlockCenter, true),
                            true,
                            true);
                    placeBot(
                            specLeft,
                            scene.spectatorPositions().get(0),
                            yawTowards(scene.spectatorPositions().get(0), trunkLookUpTarget),
                            pitchTowards(
                                    specLeft,
                                    scene.spectatorPositions().get(0),
                                    trunkLookUpTarget,
                                    false),
                            false,
                            true);
                    placeBot(
                            specRightFront,
                            scene.spectatorPositions().get(1),
                            yawTowards(scene.spectatorPositions().get(1), trunkLookUpTarget),
                            pitchTowards(
                                    specRightFront,
                                    scene.spectatorPositions().get(1),
                                    trunkLookUpTarget,
                                    false),
                            false,
                            true);
                    placeBot(
                            specRightBack,
                            scene.spectatorPositions().get(2),
                            yawTowards(scene.spectatorPositions().get(2), trunkLookUpTarget),
                            pitchTowards(
                                    specRightBack,
                                    scene.spectatorPositions().get(2),
                                    trunkLookUpTarget,
                                    false),
                            false,
                            true);

                    level.destroyBlockProgress(
                            miner.getId(), scene.originLog(), MINING_CRACK_STAGE);
                });

        waitForPlayerAt(context, scene.cameraPos());
        snapClientCamera(context, scene.cameraYaw(), JUNGLE_CAMERA_PITCH, SLOT_AXE_OR_ROD);
        verifyBotEquipmentSynced(
                context,
                List.of(
                        new SyncedItemCheck(bots.get(0).player().getId(), Items.DIAMOND_AXE),
                        new SyncedItemCheck(bots.get(1).player().getId(), Items.IRON_AXE),
                        new SyncedItemCheck(bots.get(2).player().getId(), Items.DIAMOND_PICKAXE),
                        new SyncedItemCheck(bots.get(3).player().getId(), Items.DIAMOND_SWORD)));
        waitForSceneReady(context, chunkWindowRadius);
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
        verifyCameraLocked(context, scene.cameraPos(), scene.cameraYaw(), JUNGLE_CAMERA_PITCH);
        captureShot(context, outputDir, SHOT_TREE_BEFORE);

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

                    placeBot(
                            miner,
                            scene.minerBeforePos(),
                            yawTowards(scene.minerBeforePos(), scene.trunkCenter()),
                            MINER_AFTER_TREE_PITCH,
                            false,
                            true);
                });

        final double maxTreeGroundY = scene.baseMin().getY() + TREE_GROUND_MARGIN;
        context.waitTicks(TREE_DROP_SETTLE_TICKS);
        waitForDropsToLand(context, server, scene.trunkCenter(), maxTreeGroundY);

        server.runOnServer(
                minecraftServer -> {
                    final ServerLevel level = minecraftServer.overworld();
                    final DropSummary naturalDrops =
                            summarizeGroundDrops(
                                    level, scene.trunkCenter(), Items.JUNGLE_LOG, maxTreeGroundY);
                    require(
                            naturalDrops.totalCount() >= JUNGLE_MIN_DROP_ITEMS
                                    && naturalDrops.stackCount() >= JUNGLE_MIN_DROP_STACKS,
                            "Expected natural jungle log drops on the ground (stacks="
                                    + naturalDrops.stackCount()
                                    + ", items="
                                    + naturalDrops.totalCount()
                                    + ").");

                    scatterJungleTreeDrops(level, scene, naturalDrops.totalCount());

                    final ServerPlayer viewer = player(minecraftServer, playerName);
                    teleportPlayer(
                            viewer, scene.cameraPos(), scene.cameraYaw(), JUNGLE_CAMERA_PITCH);

                    final Vec3 dropFocus =
                            scene.trunkCenter().add(0.0D, JUNGLE_DROP_FOCUS_Y_OFFSET, 0.0D);
                    final ServerPlayer miner = bots.get(0).player();
                    final ServerPlayer specLeft = bots.get(1).player();
                    final ServerPlayer specRightFront = bots.get(2).player();
                    final ServerPlayer specRightBack = bots.get(3).player();

                    placeBot(
                            miner,
                            scene.minerBeforePos(),
                            yawTowards(scene.minerBeforePos(), dropFocus),
                            pitchTowards(miner, scene.minerBeforePos(), dropFocus, false),
                            false,
                            true);
                    placeBot(
                            specRightFront,
                            scene.spectatorPositions().get(1),
                            yawTowards(scene.spectatorPositions().get(1), dropFocus),
                            pitchTowards(
                                    specRightFront,
                                    scene.spectatorPositions().get(1),
                                    dropFocus,
                                    true),
                            true,
                            true);

                    final Vec3 jumpOne =
                            scene.spectatorPositions().get(0).add(0.0D, JUMP_HEIGHT_LOW, 0.0D);
                    final Vec3 jumpTwo =
                            scene.spectatorPositions().get(2).add(0.0D, JUMP_HEIGHT_HIGH, 0.0D);
                    placeBot(
                            specLeft,
                            jumpOne,
                            yawTowards(jumpOne, dropFocus),
                            pitchTowards(specLeft, jumpOne, dropFocus, false),
                            false,
                            false);
                    placeBot(
                            specRightBack,
                            jumpTwo,
                            yawTowards(jumpTwo, dropFocus),
                            pitchTowards(specRightBack, jumpTwo, dropFocus, false),
                            false,
                            false);
                });

        snapClientCamera(context, scene.cameraYaw(), JUNGLE_CAMERA_PITCH, SLOT_AXE_OR_ROD);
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
        snapClientCamera(context, scene.cameraYaw(), JUNGLE_CAMERA_PITCH, SLOT_AXE_OR_ROD);
        verifyCameraLocked(context, scene.cameraPos(), scene.cameraYaw(), JUNGLE_CAMERA_PITCH);
        clearHudNoise(context);
        captureShot(context, outputDir, SHOT_TREE_AFTER);
    }

    private static void captureIronVeinPair(
            final ClientGameTestContext context,
            final TestDedicatedServerContext server,
            final String playerName,
            final List<GalleryBot> bots,
            final CaveScene scene,
            final int chunkWindowRadius,
            final Path outputDir) {
        final Vec3 veinFocalPoint = scene.veinCenter();
        final Vec3 originBlockCenter = Vec3.atCenterOf(scene.originOre());

        server.runOnServer(
                minecraftServer -> {
                    final ServerPlayer viewer = player(minecraftServer, playerName);
                    final ServerLevel level = viewer.level();
                    clearItemEntities(level, scene.veinCenter());

                    viewer.setGameMode(GameType.SURVIVAL);
                    equipViewer(viewer, minecraftServer, EnumPlaythrough.DEEP_IRON_VEIN);
                    teleportPlayer(viewer, scene.cameraPos(), scene.cameraYaw(), CAVE_CAMERA_PITCH);

                    final ServerPlayer miner = bots.get(0).player();
                    final ServerPlayer specLeft = bots.get(1).player();
                    final ServerPlayer specRightFront = bots.get(2).player();
                    final ServerPlayer specRightBack = bots.get(3).player();

                    equipMiner(
                            miner,
                            enchantedTool(minecraftServer, Items.DIAMOND_PICKAXE),
                            Items.TORCH,
                            EnumMinerKit.CAVE_DELVER);
                    equipSpectator(specLeft, EnumSpectatorKit.IRON_SHIELD_GUARD);
                    equipSpectator(specRightFront, EnumSpectatorKit.DIAMOND_EXPLORER);
                    equipSpectator(specRightBack, EnumSpectatorKit.CAVE_SHIELD_MINER);

                    placeBot(
                            miner,
                            scene.minerBeforePos(),
                            yawTowards(scene.minerBeforePos(), originBlockCenter),
                            pitchTowards(miner, scene.minerBeforePos(), originBlockCenter, true),
                            true,
                            true);
                    placeBot(
                            specLeft,
                            scene.spectatorPositions().get(0),
                            yawTowards(scene.spectatorPositions().get(0), veinFocalPoint),
                            pitchTowards(
                                    specLeft,
                                    scene.spectatorPositions().get(0),
                                    veinFocalPoint,
                                    false),
                            false,
                            true);
                    placeBot(
                            specRightFront,
                            scene.spectatorPositions().get(1),
                            yawTowards(scene.spectatorPositions().get(1), veinFocalPoint),
                            pitchTowards(
                                    specRightFront,
                                    scene.spectatorPositions().get(1),
                                    veinFocalPoint,
                                    false),
                            false,
                            true);
                    placeBot(
                            specRightBack,
                            scene.spectatorPositions().get(2),
                            yawTowards(scene.spectatorPositions().get(2), veinFocalPoint),
                            pitchTowards(
                                    specRightBack,
                                    scene.spectatorPositions().get(2),
                                    veinFocalPoint,
                                    false),
                            false,
                            true);

                    level.destroyBlockProgress(
                            miner.getId(), scene.originOre(), MINING_CRACK_STAGE);
                });

        waitForPlayerAt(context, scene.cameraPos());
        snapClientCamera(context, scene.cameraYaw(), CAVE_CAMERA_PITCH, SLOT_PICKAXE);
        verifyBotEquipmentSynced(
                context,
                List.of(
                        new SyncedItemCheck(bots.get(0).player().getId(), Items.DIAMOND_PICKAXE),
                        new SyncedItemCheck(bots.get(1).player().getId(), Items.IRON_SWORD),
                        new SyncedItemCheck(bots.get(2).player().getId(), Items.DIAMOND_PICKAXE),
                        new SyncedItemCheck(bots.get(3).player().getId(), Items.IRON_PICKAXE)));
        waitForSceneReady(context, chunkWindowRadius);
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
        verifyCameraLocked(context, scene.cameraPos(), scene.cameraYaw(), CAVE_CAMERA_PITCH);
        captureShot(context, outputDir, SHOT_VEIN_BEFORE);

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

                    int remainingRawBlocks = 0;
                    for (BlockPos rawPos : scene.rawIronBlocks()) {
                        if (level.getBlockState(rawPos).is(Blocks.RAW_IRON_BLOCK)) {
                            remainingRawBlocks++;
                        }
                    }
                    require(
                            remainingRawBlocks == 0,
                            "Expected VeinMiner to clear all "
                                    + scene.rawIronBlocks().size()
                                    + " connected raw iron blocks alongside iron ore, but "
                                    + remainingRawBlocks
                                    + " remained.");

                    placeBot(
                            miner,
                            scene.minerBeforePos(),
                            yawTowards(scene.minerBeforePos(), scene.veinCenter()),
                            MINER_AFTER_CAVE_PITCH,
                            false,
                            true);
                });

        final double maxCaveGroundY = scene.cameraPos().y + CAVE_GROUND_MARGIN;
        context.waitTicks(CAVE_DROP_SETTLE_TICKS);
        waitForDropsToLand(context, server, scene.veinCenter(), maxCaveGroundY);

        server.runOnServer(
                minecraftServer -> {
                    final ServerLevel level = minecraftServer.overworld();
                    final DropSummary rawIronDrops =
                            summarizeGroundDrops(
                                    level, scene.veinCenter(), Items.RAW_IRON, maxCaveGroundY);
                    final DropSummary rawIronBlockDrops =
                            summarizeGroundDrops(
                                    level,
                                    scene.veinCenter(),
                                    Items.RAW_IRON_BLOCK,
                                    maxCaveGroundY);
                    require(
                            rawIronDrops.totalCount() >= CAVE_MIN_RAW_IRON_ITEMS,
                            "Expected natural raw iron drops on the cave floor (items="
                                    + rawIronDrops.totalCount()
                                    + ").");
                    require(
                            rawIronBlockDrops.totalCount() >= CAVE_MIN_RAW_IRON_BLOCKS,
                            "Expected raw iron block drops on the cave floor (items="
                                    + rawIronBlockDrops.totalCount()
                                    + ").");

                    final ServerPlayer viewer = player(minecraftServer, playerName);
                    teleportPlayer(viewer, scene.cameraPos(), scene.cameraYaw(), CAVE_CAMERA_PITCH);

                    final Vec3 dropFocus = rawIronDrops.centroid();
                    final ServerPlayer miner = bots.get(0).player();
                    final ServerPlayer specLeft = bots.get(1).player();
                    final ServerPlayer specRightFront = bots.get(2).player();
                    final ServerPlayer specRightBack = bots.get(3).player();

                    placeBot(
                            miner,
                            scene.minerBeforePos(),
                            yawTowards(scene.minerBeforePos(), dropFocus),
                            pitchTowards(miner, scene.minerBeforePos(), dropFocus, false),
                            false,
                            true);
                    placeBot(
                            specRightFront,
                            scene.spectatorPositions().get(1),
                            yawTowards(scene.spectatorPositions().get(1), dropFocus),
                            pitchTowards(
                                    specRightFront,
                                    scene.spectatorPositions().get(1),
                                    dropFocus,
                                    true),
                            true,
                            true);

                    final Vec3 jumpOne =
                            scene.spectatorPositions().get(0).add(0.0D, JUMP_HEIGHT_LOW, 0.0D);
                    final Vec3 jumpTwo =
                            scene.spectatorPositions().get(2).add(0.0D, JUMP_HEIGHT_HIGH, 0.0D);
                    placeBot(
                            specLeft,
                            jumpOne,
                            yawTowards(jumpOne, dropFocus),
                            pitchTowards(specLeft, jumpOne, dropFocus, false),
                            false,
                            false);
                    placeBot(
                            specRightBack,
                            jumpTwo,
                            yawTowards(jumpTwo, dropFocus),
                            pitchTowards(specRightBack, jumpTwo, dropFocus, false),
                            false,
                            false);
                });

        snapClientCamera(context, scene.cameraYaw(), CAVE_CAMERA_PITCH, SLOT_PICKAXE);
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
        snapClientCamera(context, scene.cameraYaw(), CAVE_CAMERA_PITCH, SLOT_PICKAXE);
        verifyCameraLocked(context, scene.cameraPos(), scene.cameraYaw(), CAVE_CAMERA_PITCH);
        clearHudNoise(context);
        captureShot(context, outputDir, SHOT_VEIN_AFTER);
    }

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
                if (camY < tree.baseMin().getY()
                        || camY > tree.baseMin().getY() + JUNGLE_MAX_CAMERA_RISE) {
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
                        || specLeft.y < camPos.y - 0.5D
                        || specRightFront.y < camPos.y - 0.5D
                        || specRightBack.y < camPos.y - 0.5D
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
            for (int dx = -JUNGLE_INTERIOR_RADIUS;
                    dx <= JUNGLE_INTERIOR_RADIUS;
                    dx += JUNGLE_INTERIOR_STEP) {
                for (int dz = -JUNGLE_INTERIOR_RADIUS;
                        dz <= JUNGLE_INTERIOR_RADIUS;
                        dz += JUNGLE_INTERIOR_STEP) {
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
                if (bestHits >= JUNGLE_INTERIOR_HIT_TARGET) {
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

        final Vec3 camEye = camPos.add(0.0D, Avatar.DEFAULT_EYE_HEIGHT, 0.0D);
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
        final Vec3 camEye = camPos.add(0.0D, Avatar.DEFAULT_EYE_HEIGHT, 0.0D);
        for (double heightOffset : new double[] {0.45D, 1.2D}) {
            final Vec3 actorTarget = actorPos.add(0.0D, heightOffset, 0.0D);
            for (double frac = 0.08D; frac <= 0.90D; frac += 0.05D) {
                final BlockPos check = BlockPos.containing(camEye.lerp(actorTarget, frac));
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
        }
        return true;
    }

    private static void trimJungleSightlineBrush(final ServerLevel level, final JungleScene scene) {
        final Set<BlockPos> protectedLogs = new HashSet<>(scene.connectedLogs());
        final Vec3 camEye = scene.cameraPos().add(0.0D, Avatar.DEFAULT_EYE_HEIGHT, 0.0D);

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
                            final int horizDx = pos.getX() - scene.baseMin().getX();
                            final int horizDz = pos.getZ() - scene.baseMin().getZ();
                            if (pos.getY() >= scene.baseMin().getY() + CANOPY_PROTECT_MIN_HEIGHT
                                    && horizDx * horizDx + horizDz * horizDz
                                            < CANOPY_PROTECT_RADIUS_SQ) {
                                continue;
                            }
                            final BlockState state = level.getBlockState(pos);
                            final boolean isBushLog =
                                    state.is(Blocks.JUNGLE_LOG)
                                            && !level.getBlockState(pos.above())
                                                    .is(Blocks.JUNGLE_LOG);
                            if (state.is(BlockTags.LEAVES)
                                    || isBushLog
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

        final BlockPos stumpCenter = BlockPos.containing(scene.trunkCenter());
        for (int dx = -STUMP_CLEAR_RADIUS; dx <= STUMP_CLEAR_RADIUS; dx++) {
            for (int dz = -STUMP_CLEAR_RADIUS; dz <= STUMP_CLEAR_RADIUS; dz++) {
                if (dx * dx + dz * dz > STUMP_CLEAR_RADIUS_SQ) {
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
        if (openAirCount < CAVE_MIN_OPEN_AIR) {
            return null;
        }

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
        if (solidWallCount < CAVE_MIN_SOLID_WALL || exposedFaceCount < CAVE_MIN_EXPOSED_FACE) {
            return null;
        }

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
        if (floorSupport < CAVE_MIN_FLOOR_SUPPORT) {
            return null;
        }

        final Direction towardCam = wallDir.getOpposite();
        final BlockPos minerBeforeFloor =
                findActorCaveFloor(
                        level,
                        wallCenter.relative(towardCam, 2).relative(rightDir.getOpposite(), 1),
                        camFeet.getY());
        final BlockPos minerAfterFloor =
                findActorCaveFloor(
                        level,
                        wallCenter.relative(towardCam, 3).relative(rightDir.getOpposite(), 2),
                        camFeet.getY());
        final BlockPos specLeftFloor =
                findActorCaveFloor(
                        level,
                        wallCenter.relative(towardCam, 2).relative(rightDir.getOpposite(), 3),
                        camFeet.getY());
        final BlockPos specRightFrontFloor =
                findActorCaveFloor(
                        level,
                        wallCenter.relative(towardCam, 3).relative(rightDir, 2),
                        camFeet.getY());
        final BlockPos specRightBackFloor =
                findActorCaveFloor(
                        level,
                        wallCenter.relative(towardCam, 2).relative(rightDir, 4),
                        camFeet.getY());
        if (minerBeforeFloor == null
                || minerAfterFloor == null
                || specLeftFloor == null
                || specRightFrontFloor == null
                || specRightBackFloor == null) {
            return null;
        }

        final int score =
                openAirCount
                        + solidWallCount * 2
                        + exposedFaceCount * 12
                        + flatFloorBonus
                        + tuffCount * 6
                        + naturalOreCount * 15;
        return new CaveCandidate(
                camFeet,
                wallDir,
                rightDir,
                wallDistance,
                wallCenter,
                minerBeforeFloor,
                minerAfterFloor,
                List.of(specLeftFloor, specRightFrontFloor, specRightBackFloor),
                score);
    }

    private static CaveScene buildIronVeinInNaturalCave(
            final ServerLevel level, final CaveCandidate candidate) {
        final BlockPos wallCenter = candidate.wallCenter();
        final Direction intoWall = candidate.wallDir();
        final Direction rightDir = candidate.rightDir();

        final List<BlockPos> veinShell = new ArrayList<>();
        final Map<BlockPos, Double> orePriority = new HashMap<>();

        for (int lat = -6; lat <= 6; lat++) {
            final double mainY = 0.28D * lat + 0.90D * Math.sin(lat * 0.65D) + 0.45D;
            final double mainDepth = 0.45D + 0.65D * Math.cos(lat * 0.50D);
            final double branchY = -0.32D * (lat - 1.0D) - 0.75D + 0.45D * Math.sin(lat * 0.85D);
            final double branchDepth = 0.50D + 0.50D * Math.sin(lat * 0.60D);

            for (int dy = -2; dy <= 5; dy++) {
                for (int depth = -1; depth <= 3; depth++) {
                    final BlockPos pos =
                            wallCenter.relative(rightDir, lat).above(dy).relative(intoWall, depth);
                    final BlockState state = level.getBlockState(pos);
                    if (!isDeepCaveRock(state)) {
                        continue;
                    }
                    final double mainDistSq =
                            (dy - mainY) * (dy - mainY) + (depth - mainDepth) * (depth - mainDepth);
                    final double branchDistSq =
                            lat >= -2 && lat <= 5
                                    ? (dy - branchY) * (dy - branchY)
                                            + (depth - branchDepth) * (depth - branchDepth)
                                    : Double.MAX_VALUE;
                    final double ribbonDistSq = Math.min(mainDistSq, branchDistSq);
                    final int hash = positionHash(pos);
                    final double jitter = ((hash & 0xFF) / 255.0D);

                    if (mainDistSq <= 6.2D + jitter * 2.2D
                            || (lat >= -2 && lat <= 5 && branchDistSq <= 4.2D + jitter * 1.6D)) {
                        veinShell.add(pos);
                        final boolean inOreRibbon =
                                mainDistSq <= 2.9D + jitter * 0.9D
                                        || (lat >= -1
                                                && lat <= 4
                                                && branchDistSq <= 2.1D + jitter * 0.7D);
                        final boolean marbledTuffPocket =
                                ribbonDistSq > 0.85D && ((hash >> 8) & 3) == 0;
                        final boolean exposed = isExposedToAir(level, pos);
                        final double basePenalty = inOreRibbon && !marbledTuffPocket ? 0.0D : 12.0D;
                        final double priority =
                                basePenalty
                                        + ribbonDistSq
                                        + (exposed ? 0.0D : 1.15D)
                                        + jitter * 0.95D;
                        orePriority.put(pos, priority);
                    }
                }
            }
        }

        for (BlockPos pos : veinShell) {
            final int hash = positionHash(pos);
            if (isExposedToAir(level, pos) || ((hash >> 4) & 3) != 0) {
                level.setBlock(pos, Blocks.TUFF.defaultBlockState(), Block.UPDATE_ALL);
            }
        }

        final BlockPos minerTargetAnchor = candidate.minerBeforeFloor().relative(intoWall, 2);
        final BlockPos seed =
                orePriority.entrySet().stream()
                        .filter(entry -> isExposedToAir(level, entry.getKey()))
                        .min(
                                Comparator.comparingDouble(
                                        entry ->
                                                entry.getValue()
                                                        + entry.getKey().distSqr(minerTargetAnchor)
                                                                * 0.15D))
                        .map(Map.Entry::getKey)
                        .orElse(null);
        require(seed != null, "Natural cave wall did not contain an exposed tuff vein seed.");

        final List<BlockPos> veinBlocks = new ArrayList<>();
        final Set<BlockPos> visited = new HashSet<>();
        final PriorityQueue<BlockPos> frontier =
                new PriorityQueue<>(
                        Comparator.comparingDouble(
                                pos -> orePriority.getOrDefault(pos, Double.MAX_VALUE)));
        frontier.add(seed);
        visited.add(seed);

        while (!frontier.isEmpty() && veinBlocks.size() < CAVE_TARGET_ORE_COUNT) {
            final BlockPos current = frontier.poll();
            veinBlocks.add(current);
            for (int dx = -1; dx <= 1; dx++) {
                for (int dy = -1; dy <= 1; dy++) {
                    for (int dz = -1; dz <= 1; dz++) {
                        if (dx == 0 && dy == 0 && dz == 0) {
                            continue;
                        }
                        final BlockPos next = current.offset(dx, dy, dz);
                        if (orePriority.containsKey(next) && visited.add(next)) {
                            frontier.add(next);
                        }
                    }
                }
            }
        }

        require(
                veinBlocks.size() >= CAVE_MIN_ORE_COUNT,
                "Expected at least "
                        + CAVE_MIN_ORE_COUNT
                        + " connected iron vein blocks, built "
                        + veinBlocks.size());

        for (BlockPos pos : veinBlocks) {
            level.setBlock(pos, Blocks.DEEPSLATE_IRON_ORE.defaultBlockState(), Block.UPDATE_ALL);
        }

        final Set<BlockPos> veinSet = new HashSet<>(veinBlocks);
        final Comparator<BlockPos> originComparator =
                Comparator.comparingInt(
                                (BlockPos pos) ->
                                        Math.abs(
                                                pos.getY()
                                                        - (candidate.minerBeforeFloor().getY()
                                                                + 1)))
                        .thenComparingDouble(pos -> pos.distSqr(minerTargetAnchor));
        final BlockPos originOre =
                veinBlocks.stream()
                        .filter(pos -> isExposedToAir(level, pos))
                        .min(originComparator)
                        .orElse(veinBlocks.getFirst());

        final List<BlockPos> rawIronBlocks = new ArrayList<>();
        final List<BlockPos> exposedRawCandidates =
                veinBlocks.stream()
                        .filter(pos -> !pos.equals(originOre))
                        .filter(pos -> isExposedToAir(level, pos))
                        .filter(pos -> countAdjacentInSet(pos, veinSet) >= 2)
                        .sorted(Comparator.comparingInt(VeinMinerNaturalGallery::positionHash))
                        .toList();

        for (BlockPos candidateRaw : exposedRawCandidates) {
            if (rawIronBlocks.size() >= CAVE_TARGET_RAW_BLOCKS) {
                break;
            }
            boolean tooClose = false;
            for (BlockPos existing : rawIronBlocks) {
                if (existing.distSqr(candidateRaw) < RAW_IRON_MIN_SPACING_SQ) {
                    tooClose = true;
                    break;
                }
            }
            if (tooClose) {
                continue;
            }
            level.setBlock(
                    candidateRaw, Blocks.RAW_IRON_BLOCK.defaultBlockState(), Block.UPDATE_ALL);
            rawIronBlocks.add(candidateRaw);
        }

        require(
                rawIronBlocks.size() >= CAVE_MIN_RAW_IRON_BLOCKS,
                "Expected at least "
                        + CAVE_MIN_RAW_IRON_BLOCKS
                        + " embedded raw iron blocks in the vein, placed "
                        + rawIronBlocks.size());

        final Set<BlockPos> rawSet = new HashSet<>(rawIronBlocks);
        final List<BlockPos> finalOreBlocks =
                veinBlocks.stream().filter(pos -> !rawSet.contains(pos)).toList();

        final LongArrayList worldOreCluster =
                VeinSearch.connectedBlocks(
                        originOre,
                        VeinMinerConfig.DEFAULT_MAX_ORE_BLOCKS + 1,
                        EnumAdjacencyMode.FACES_EDGES_CORNERS,
                        (cx, cz) -> true,
                        pos -> isIronVeinFamily(level.getBlockState(pos)));
        require(
                worldOreCluster.size() + 1 <= VeinMinerConfig.DEFAULT_MAX_ORE_BLOCKS,
                "Combined iron ore cluster exceeded maxOreBlocks cap ("
                        + (worldOreCluster.size() + 1)
                        + ").");

        final Vec3 camPos = centerOfFloor(candidate.camFeet());
        final Vec3 veinCenter = Vec3.atCenterOf(wallCenter);
        final Vec3 minerBefore = centerOfFloor(candidate.minerBeforeFloor());
        final Vec3 minerAfter = centerOfFloor(candidate.minerAfterFloor());
        final List<Vec3> spectatorPositions =
                candidate.spectatorFloors().stream()
                        .map(VeinMinerNaturalGallery::centerOfFloor)
                        .toList();

        placeCaveTorches(level, candidate, veinSet);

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
                spectatorPositions);
    }

    private static int positionHash(final BlockPos pos) {
        int h = pos.getX() * 73856093 ^ pos.getY() * 19349663 ^ pos.getZ() * 83492791;
        h ^= (h >>> 16);
        return h;
    }

    private static int countAdjacentInSet(final BlockPos pos, final Set<BlockPos> set) {
        int count = 0;
        for (int dx = -1; dx <= 1; dx++) {
            for (int dy = -1; dy <= 1; dy++) {
                for (int dz = -1; dz <= 1; dz++) {
                    if ((dx != 0 || dy != 0 || dz != 0) && set.contains(pos.offset(dx, dy, dz))) {
                        count++;
                    }
                }
            }
        }
        return count;
    }

    private static boolean isIronVeinFamily(final BlockState state) {
        return state.is(Blocks.DEEPSLATE_IRON_ORE)
                || state.is(Blocks.IRON_ORE)
                || state.is(Blocks.RAW_IRON_BLOCK);
    }

    private static void placeCaveTorches(
            final ServerLevel level,
            final CaveCandidate candidate,
            final Set<BlockPos> veinBlocks) {
        final Direction intoWall = candidate.wallDir();
        final Direction rightDir = candidate.rightDir();
        final BlockPos cam = candidate.camFeet();

        final Set<BlockPos> actorFloors = new HashSet<>();
        actorFloors.add(candidate.minerBeforeFloor());
        actorFloors.add(candidate.minerAfterFloor());
        actorFloors.addAll(candidate.spectatorFloors());

        final int[][] floorOffsets = {
            {3, -4},
            {3, 4},
            {candidate.wallDistance() - 2, -4},
            {candidate.wallDistance() - 2, 5}
        };
        for (int[] offset : floorOffsets) {
            final BlockPos targetCol =
                    cam.relative(intoWall, offset[0]).relative(rightDir, offset[1]);
            final BlockPos floorAir = findCaveFloor(level, targetCol);
            if (floorAir == null || actorFloors.contains(floorAir)) {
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

        final int[] wallLats = {-6, 0, 6};
        final int[] wallHeights = {3, 5, 3};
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

    private static BlockPos findActorCaveFloor(
            final ServerLevel level, final BlockPos hint, final int referenceY) {
        final BlockPos floor =
                findCaveFloor(level, new BlockPos(hint.getX(), referenceY, hint.getZ()));
        if (floor == null
                || Math.abs(floor.getY() - referenceY) > 2
                || !hasCaveAirColumn(level, floor, CAVE_MIN_ACTOR_HEADROOM)) {
            return null;
        }
        return floor;
    }

    private static Vec3 centerOfFloor(final BlockPos feet) {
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
        return state.is(BlockTags.BASE_STONE_OVERWORLD) || state.is(BlockTags.ORES);
    }

    private static boolean isExposedToAir(final ServerLevel level, final BlockPos pos) {
        for (Direction direction : Direction.values()) {
            if (level.getBlockState(pos.relative(direction)).isAir()) {
                return true;
            }
        }
        return false;
    }

    private static void equipViewer(
            final ServerPlayer viewer,
            final MinecraftServer server,
            final EnumPlaythrough playthrough) {
        viewer.getInventory().clearContent();
        viewer.removeEffect(MobEffects.ABSORPTION);
        switch (playthrough) {
            case JUNGLE_TREE -> {
                viewer.getInventory()
                        .setItem(SLOT_SWORD, damagedStack(Items.IRON_SWORD, JUNGLE_SWORD_DAMAGE));
                final ItemStack axe = enchantedTool(server, Items.IRON_AXE);
                axe.setDamageValue(JUNGLE_AXE_DAMAGE);
                viewer.getInventory().setItem(SLOT_AXE_OR_ROD, axe);
                viewer.getInventory()
                        .setItem(
                                SLOT_SHOVEL_OR_BOW,
                                damagedStack(Items.IRON_SHOVEL, JUNGLE_SHOVEL_DAMAGE));
                viewer.getInventory()
                        .setItem(
                                SLOT_PICKAXE,
                                damagedStack(Items.IRON_PICKAXE, JUNGLE_PICKAXE_DAMAGE));
                viewer.getInventory()
                        .setItem(
                                SLOT_REGULAR_FOOD,
                                new ItemStack(Items.COOKED_BEEF, JUNGLE_STEAK_COUNT));
                viewer.getInventory()
                        .setItem(
                                SLOT_GOLDEN_APPLE,
                                new ItemStack(Items.GOLDEN_APPLE, JUNGLE_GAPPLE_COUNT));
                viewer.getInventory().setItem(SLOT_LAVA, new ItemStack(Items.LAVA_BUCKET));
                viewer.getInventory()
                        .setItem(
                                SLOT_BLOCKS, new ItemStack(Items.COBBLESTONE, JUNGLE_COBBLE_COUNT));
                viewer.getInventory().setItem(SLOT_WATER, new ItemStack(Items.WATER_BUCKET));
                viewer.getInventory()
                        .setItem(
                                BACKPACK_SLOT_FIRST,
                                new ItemStack(Items.ARROW, JUNGLE_ARROW_COUNT));
                viewer.getInventory()
                        .setItem(
                                BACKPACK_SLOT_FIRST + 1,
                                new ItemStack(Items.TORCH, JUNGLE_TORCH_COUNT));
                viewer.getInventory()
                        .setItem(
                                BACKPACK_SLOT_FIRST + 2,
                                new ItemStack(Items.JUNGLE_PLANKS, JUNGLE_PLANKS_COUNT));
                viewer.getInventory().setSelectedSlot(SLOT_AXE_OR_ROD);
                viewer.setItemSlot(EquipmentSlot.HEAD, new ItemStack(Items.IRON_HELMET));
                viewer.setItemSlot(EquipmentSlot.CHEST, new ItemStack(Items.IRON_CHESTPLATE));
                viewer.setItemSlot(EquipmentSlot.LEGS, new ItemStack(Items.IRON_LEGGINGS));
                viewer.setItemSlot(EquipmentSlot.FEET, new ItemStack(Items.IRON_BOOTS));
                viewer.setItemSlot(EquipmentSlot.OFFHAND, ItemStack.EMPTY);
                applyViewerVitals(
                        viewer,
                        JUNGLE_VIEWER_HEALTH,
                        JUNGLE_VIEWER_FOOD,
                        JUNGLE_VIEWER_XP_LEVEL,
                        JUNGLE_VIEWER_XP_PROGRESS,
                        false);
            }
            case DEEP_IRON_VEIN -> {
                final ItemStack sword = enchantedSword(server, Items.DIAMOND_SWORD);
                sword.setDamageValue(CAVE_SWORD_DAMAGE);
                viewer.getInventory().setItem(SLOT_SWORD, sword);
                viewer.getInventory().setItem(SLOT_AXE_OR_ROD, new ItemStack(Items.FISHING_ROD));
                viewer.getInventory().setItem(SLOT_SHOVEL_OR_BOW, new ItemStack(Items.BOW));
                final ItemStack pickaxe = enchantedTool(server, Items.DIAMOND_PICKAXE);
                pickaxe.setDamageValue(CAVE_PICKAXE_DAMAGE);
                viewer.getInventory().setItem(SLOT_PICKAXE, pickaxe);
                viewer.getInventory()
                        .setItem(
                                SLOT_REGULAR_FOOD,
                                new ItemStack(Items.GOLDEN_CARROT, CAVE_CARROT_COUNT));
                viewer.getInventory()
                        .setItem(
                                SLOT_GOLDEN_APPLE,
                                new ItemStack(Items.GOLDEN_APPLE, CAVE_GAPPLE_COUNT));
                viewer.getInventory().setItem(SLOT_LAVA, new ItemStack(Items.LAVA_BUCKET));
                viewer.getInventory()
                        .setItem(
                                SLOT_BLOCKS,
                                new ItemStack(Items.COBBLED_DEEPSLATE, CAVE_DEEPSLATE_COUNT));
                viewer.getInventory().setItem(SLOT_WATER, new ItemStack(Items.WATER_BUCKET));
                viewer.getInventory()
                        .setItem(BACKPACK_SLOT_FIRST, new ItemStack(Items.DIAMOND_AXE));
                viewer.getInventory()
                        .setItem(BACKPACK_SLOT_FIRST + 1, new ItemStack(Items.DIAMOND_SHOVEL));
                viewer.getInventory()
                        .setItem(
                                BACKPACK_SLOT_FIRST + 2,
                                new ItemStack(Items.ARROW, CAVE_ARROW_COUNT));
                viewer.getInventory()
                        .setItem(
                                BACKPACK_SLOT_FIRST + 3,
                                new ItemStack(Items.TORCH, CAVE_TORCH_COUNT));
                viewer.getInventory().setSelectedSlot(SLOT_PICKAXE);
                viewer.setItemSlot(EquipmentSlot.HEAD, new ItemStack(Items.DIAMOND_HELMET));
                viewer.setItemSlot(EquipmentSlot.CHEST, new ItemStack(Items.DIAMOND_CHESTPLATE));
                viewer.setItemSlot(EquipmentSlot.LEGS, new ItemStack(Items.DIAMOND_LEGGINGS));
                viewer.setItemSlot(EquipmentSlot.FEET, new ItemStack(Items.IRON_BOOTS));
                viewer.setItemSlot(EquipmentSlot.OFFHAND, ItemStack.EMPTY);
                applyViewerVitals(
                        viewer,
                        CAVE_VIEWER_HEALTH,
                        CAVE_VIEWER_FOOD,
                        CAVE_VIEWER_XP_LEVEL,
                        CAVE_VIEWER_XP_PROGRESS,
                        true);
            }
        }
    }

    private static ItemStack damagedStack(final Item item, final int damage) {
        final ItemStack stack = new ItemStack(item);
        stack.setDamageValue(damage);
        return stack;
    }

    private static void applyViewerVitals(
            final ServerPlayer viewer,
            final float health,
            final int foodLevel,
            final int xpLevel,
            final float xpProgress,
            final boolean withAbsorption) {
        viewer.setHealth(health);
        viewer.getFoodData().setFoodLevel(foodLevel);
        viewer.setExperienceLevels(xpLevel);
        viewer.setExperiencePoints(Math.round(xpProgress * viewer.getXpNeededForNextLevel()));
        if (withAbsorption) {
            viewer.addEffect(
                    new MobEffectInstance(
                            MobEffects.ABSORPTION,
                            ABSORPTION_DURATION_TICKS,
                            0,
                            false,
                            false,
                            false));
        }
    }

    private static void equipMiner(
            final ServerPlayer miner,
            final ItemStack mainHand,
            final Item offHandItem,
            final EnumMinerKit kit) {
        miner.getInventory().clearContent();
        fillSurvivalBackpack(miner);
        switch (kit) {
            case JUNGLE_LUMBERJACK -> {
                miner.setItemSlot(EquipmentSlot.HEAD, ItemStack.EMPTY);
                miner.setItemSlot(EquipmentSlot.CHEST, new ItemStack(Items.DIAMOND_CHESTPLATE));
                miner.setItemSlot(EquipmentSlot.LEGS, new ItemStack(Items.IRON_LEGGINGS));
                miner.setItemSlot(EquipmentSlot.FEET, new ItemStack(Items.DIAMOND_BOOTS));
            }
            case CAVE_DELVER -> {
                miner.setItemSlot(EquipmentSlot.HEAD, ItemStack.EMPTY);
                miner.setItemSlot(EquipmentSlot.CHEST, new ItemStack(Items.DIAMOND_CHESTPLATE));
                miner.setItemSlot(EquipmentSlot.LEGS, new ItemStack(Items.DIAMOND_LEGGINGS));
                miner.setItemSlot(EquipmentSlot.FEET, new ItemStack(Items.IRON_BOOTS));
            }
        }
        miner.setItemSlot(EquipmentSlot.MAINHAND, mainHand);
        miner.setItemSlot(EquipmentSlot.OFFHAND, new ItemStack(offHandItem));
        restoreVitals(miner);
    }

    private static void equipSpectator(final ServerPlayer bot, final EnumSpectatorKit kit) {
        bot.getInventory().clearContent();
        fillSurvivalBackpack(bot);
        switch (kit) {
            case IRON_SHIELD_SCOUT -> {
                bot.setItemSlot(EquipmentSlot.HEAD, ItemStack.EMPTY);
                bot.setItemSlot(EquipmentSlot.CHEST, new ItemStack(Items.IRON_CHESTPLATE));
                bot.setItemSlot(EquipmentSlot.LEGS, new ItemStack(Items.IRON_LEGGINGS));
                bot.setItemSlot(EquipmentSlot.FEET, new ItemStack(Items.IRON_BOOTS));
                bot.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.IRON_AXE));
                bot.setItemSlot(EquipmentSlot.OFFHAND, new ItemStack(Items.SHIELD));
            }
            case IRON_SHIELD_GUARD -> {
                bot.setItemSlot(EquipmentSlot.HEAD, new ItemStack(Items.IRON_HELMET));
                bot.setItemSlot(EquipmentSlot.CHEST, new ItemStack(Items.IRON_CHESTPLATE));
                bot.setItemSlot(EquipmentSlot.LEGS, new ItemStack(Items.IRON_LEGGINGS));
                bot.setItemSlot(EquipmentSlot.FEET, new ItemStack(Items.IRON_BOOTS));
                bot.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.IRON_SWORD));
                bot.setItemSlot(EquipmentSlot.OFFHAND, new ItemStack(Items.SHIELD));
            }
            case DIAMOND_EXPLORER -> {
                bot.setItemSlot(EquipmentSlot.HEAD, ItemStack.EMPTY);
                bot.setItemSlot(EquipmentSlot.CHEST, new ItemStack(Items.DIAMOND_CHESTPLATE));
                bot.setItemSlot(EquipmentSlot.LEGS, new ItemStack(Items.IRON_LEGGINGS));
                bot.setItemSlot(EquipmentSlot.FEET, new ItemStack(Items.DIAMOND_BOOTS));
                bot.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.DIAMOND_PICKAXE));
                bot.setItemSlot(EquipmentSlot.OFFHAND, new ItemStack(Items.TORCH));
            }
            case DIAMOND_FIGHTER -> {
                bot.setItemSlot(EquipmentSlot.HEAD, ItemStack.EMPTY);
                bot.setItemSlot(EquipmentSlot.CHEST, new ItemStack(Items.DIAMOND_CHESTPLATE));
                bot.setItemSlot(EquipmentSlot.LEGS, new ItemStack(Items.DIAMOND_LEGGINGS));
                bot.setItemSlot(EquipmentSlot.FEET, new ItemStack(Items.IRON_BOOTS));
                bot.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.DIAMOND_SWORD));
                bot.setItemSlot(EquipmentSlot.OFFHAND, ItemStack.EMPTY);
            }
            case CAVE_SHIELD_MINER -> {
                bot.setItemSlot(EquipmentSlot.HEAD, ItemStack.EMPTY);
                bot.setItemSlot(EquipmentSlot.CHEST, new ItemStack(Items.IRON_CHESTPLATE));
                bot.setItemSlot(EquipmentSlot.LEGS, new ItemStack(Items.DIAMOND_LEGGINGS));
                bot.setItemSlot(EquipmentSlot.FEET, new ItemStack(Items.IRON_BOOTS));
                bot.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.IRON_PICKAXE));
                bot.setItemSlot(EquipmentSlot.OFFHAND, new ItemStack(Items.SHIELD));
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

    private static ItemStack enchantedSword(final MinecraftServer server, final Item sword) {
        final ItemStack stack = new ItemStack(sword);
        final Registry<Enchantment> enchantments =
                server.registryAccess().lookupOrThrow(Registries.ENCHANTMENT);
        stack.enchant(enchantments.getOrThrow(Enchantments.SHARPNESS), SHARPNESS_LEVEL);
        stack.enchant(enchantments.getOrThrow(Enchantments.UNBREAKING), UNBREAKING_LEVEL);
        return stack;
    }

    private static void fillSurvivalBackpack(final ServerPlayer bot) {
        // Fill backpack slots with full cobblestone stacks so bots do not pick up drops.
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
                DROP_LAND_TIMEOUT_TICKS,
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
            final ClientGameTestContext context,
            final float yaw,
            final float pitch,
            final int selectedSlot) {
        context.runOnClient(
                client -> {
                    if (client.player != null) {
                        client.player.getInventory().setSelectedSlot(selectedSlot);
                        client.player.setYRot(yaw);
                        client.player.setXRot(pitch);
                        client.player.yRotO = yaw;
                        client.player.xRotO = pitch;
                    }
                });
    }

    private static void joinBots(
            final MinecraftServer server,
            final ServerLevel level,
            final List<GameProfile> profiles,
            final List<GalleryBot> bots) {
        for (GameProfile profile : profiles) {
            final GalleryBot bot = GalleryBot.join(server, level, profile);
            VeinMinerPlayerSettings.setEnabled(bot.player(), true);
            VeinMinerPlayerSettings.setActivationMode(
                    bot.player(), EnumActivationMode.WHILE_SNEAKING);
            VeinMinerPlayerSettings.setPersonalWhitelistEnabled(bot.player(), false);
            bots.add(bot);
        }
    }

    private static void verifyCameraLocked(
            final ClientGameTestContext context,
            final Vec3 expectedPos,
            final float expectedYaw,
            final float expectedPitch) {
        context.runOnClient(
                client -> {
                    require(
                            client.player != null,
                            "Client player must be present for camera lock.");
                    org.slf4j.LoggerFactory.getLogger(VeinMinerNaturalGallery.class)
                            .info(
                                    "Gallery position={} yaw={} pitch={} FOV={}",
                                    client.player.position(),
                                    client.player.getYRot(),
                                    client.player.getXRot(),
                                    client.options.fov().get());
                    final double dist = client.player.position().distanceTo(expectedPos);
                    final float yawDelta =
                            Math.abs(Mth.wrapDegrees(client.player.getYRot() - expectedYaw));
                    final float pitchDelta = Math.abs(client.player.getXRot() - expectedPitch);
                    require(
                            dist <= CAMERA_LOCK_POS_TOLERANCE
                                    && yawDelta <= CAMERA_LOCK_ANGLE_TOLERANCE
                                    && pitchDelta <= CAMERA_LOCK_ANGLE_TOLERANCE,
                            "Camera drifted before capture (dist="
                                    + dist
                                    + ", yawDelta="
                                    + yawDelta
                                    + ", pitchDelta="
                                    + pitchDelta
                                    + ").");
                });
    }

    private static GalleryRoster loadGalleryRoster(final String viewerName) {
        final String rosterPath = System.getProperty(ROSTER_PROPERTY);
        if (rosterPath == null) {
            final List<GameProfile> defaults =
                    DEFAULT_BOT_NAMES.stream().map(UUIDUtil::createOfflineProfile).toList();
            return new GalleryRoster(defaults, defaults);
        }
        require(
                !rosterPath.isBlank(),
                "System property " + ROSTER_PROPERTY + " must not be blank.");
        final Path file = Path.of(rosterPath);
        require(Files.isRegularFile(file), "Gallery roster file does not exist: " + file);
        final String raw;
        try {
            raw = Files.readString(file);
        } catch (IOException exception) {
            throw new AssertionError("Failed to read gallery roster file: " + file, exception);
        }
        final JsonElement root = JsonParser.parseString(raw);
        require(root.isJsonObject(), "Gallery roster JSON must be an object: " + file);
        final JsonObject object = root.getAsJsonObject();
        final JsonElement playersElement = object.get("players");
        require(
                playersElement != null && playersElement.isJsonArray(),
                "Gallery roster JSON must contain a 'players' array: " + file);
        final String ownerName =
                object.has("owner") && !object.get("owner").isJsonNull()
                        ? requireJsonString(object, "owner", file)
                        : viewerName;

        final List<GameProfile> friends = new ArrayList<>();
        final JsonArray array = playersElement.getAsJsonArray();
        for (JsonElement element : array) {
            require(
                    element.isJsonObject(),
                    "Every player entry in gallery roster must be an object: " + file);
            final GameProfile profile = parseRosterPlayer(element.getAsJsonObject(), file);
            if (!profile.name().equalsIgnoreCase(viewerName)
                    && !profile.name().equalsIgnoreCase(ownerName)) {
                friends.add(profile);
            }
        }
        require(
                friends.size() >= BOT_COUNT,
                "Gallery roster "
                        + file
                        + " must provide at least "
                        + BOT_COUNT
                        + " non-viewer players, found "
                        + friends.size());
        final List<GameProfile> jungleBots = List.copyOf(friends.subList(0, BOT_COUNT));
        final List<GameProfile> caveBots =
                friends.size() >= BOT_COUNT * 2
                        ? List.copyOf(friends.subList(BOT_COUNT, BOT_COUNT * 2))
                        : jungleBots;
        return new GalleryRoster(jungleBots, caveBots);
    }

    private static GameProfile parseRosterPlayer(final JsonObject entry, final Path file) {
        final String name = requireJsonString(entry, "name", file);
        final String uuidRaw = requireJsonString(entry, "uuid", file);
        final UUID uuid;
        try {
            uuid = UUID.fromString(uuidRaw);
        } catch (IllegalArgumentException exception) {
            throw new AssertionError(
                    "Invalid UUID '" + uuidRaw + "' for player " + name + " in " + file, exception);
        }
        final String texturesValue = requireJsonString(entry, "textures_value", file);
        final String texturesSignature = requireJsonString(entry, "textures_signature", file);
        final ImmutableMultimap.Builder<String, Property> properties = ImmutableMultimap.builder();
        properties.put("textures", new Property("textures", texturesValue, texturesSignature));
        return new GameProfile(uuid, name, new PropertyMap(properties.build()));
    }

    private static String requireJsonString(
            final JsonObject object, final String field, final Path file) {
        final JsonElement element = object.get(field);
        require(
                element != null
                        && element.isJsonPrimitive()
                        && element.getAsJsonPrimitive().isString()
                        && !element.getAsString().isBlank(),
                "Missing or invalid string field '" + field + "' in gallery roster " + file);
        return element.getAsString();
    }

    private static void waitForBotSkins(
            final ClientGameTestContext context, final List<GameProfile> profiles) {
        final List<GameProfile> textured =
                profiles.stream()
                        .filter(profile -> !profile.properties().get("textures").isEmpty())
                        .toList();
        if (textured.isEmpty()) {
            return;
        }
        context.waitFor(
                client -> {
                    for (GameProfile profile : textured) {
                        if (!client.getSkinManager().get(profile).isDone()) {
                            return false;
                        }
                    }
                    return true;
                },
                SKIN_LOAD_TIMEOUT_TICKS);
        context.runOnClient(
                client -> {
                    for (GameProfile profile : textured) {
                        final Optional<PlayerSkin> loaded =
                                client.getSkinManager().get(profile).getNow(Optional.empty());
                        require(
                                loaded.isPresent()
                                        && loaded.get().secure()
                                        && !loaded.get()
                                                .body()
                                                .equals(DefaultPlayerSkin.get(profile).body()),
                                "Failed to load verified Mojang skin for " + profile.name());
                    }
                });
    }

    /**
     * Overrides the client skin model to 3px slim arms for {@code targetName} when present in the
     * active roster so textures authored for slim arms render without black inner-arm seams.
     * PlayerInfo.skinLookup (PlayerInfo.java:17, 84-88) feeds AbstractClientPlayer.getSkin()
     * (AbstractClientPlayer.java:59-62) and EntityRenderDispatcher.getAvatarRenderer()
     * (EntityRenderDispatcher.java:98-106).
     */
    private static void applySlimArmOverrideIfPresent(
            final ClientGameTestContext context,
            final List<GameProfile> activeBots,
            final String viewerName,
            final String targetName) {
        final boolean expectedPresent =
                targetName.equalsIgnoreCase(viewerName)
                        || activeBots.stream()
                                .anyMatch(profile -> targetName.equalsIgnoreCase(profile.name()));
        if (!expectedPresent) {
            return;
        }
        // Wait for ClientboundPlayerInfoUpdatePacket (PlayerList.java:213) to register every active
        // bot in ClientPacketListener.playerInfoMap (ClientPacketListener.java:2005-2013) because
        // waitForBotSkins checks SkinManager cache completion rather than player-list arrival.
        context.waitFor(
                client -> {
                    if (client.getConnection() == null) {
                        return false;
                    }
                    for (GameProfile profile : activeBots) {
                        if (client.getConnection().getPlayerInfo(profile.id()) == null) {
                            return false;
                        }
                    }
                    return true;
                },
                SYNC_TIMEOUT_TICKS);
        context.runOnClient(
                client -> {
                    require(client.getConnection() != null, "Expected active client connection");
                    boolean matched = false;
                    for (PlayerInfo info : client.getConnection().getOnlinePlayers()) {
                        if (!targetName.equalsIgnoreCase(info.getProfile().name())) {
                            continue;
                        }
                        info.getSkin();
                        try {
                            final Field lookupField =
                                    PlayerInfo.class.getDeclaredField("skinLookup");
                            lookupField.setAccessible(true);
                            @SuppressWarnings("unchecked")
                            final Supplier<PlayerSkin> original =
                                    (Supplier<PlayerSkin>) lookupField.get(info);
                            final Supplier<PlayerSkin> slimSupplier =
                                    () -> {
                                        final PlayerSkin base = original.get();
                                        return new PlayerSkin(
                                                base.body(),
                                                base.cape(),
                                                base.elytra(),
                                                PlayerModelType.SLIM,
                                                base.secure());
                                    };
                            lookupField.set(info, slimSupplier);
                        } catch (ReflectiveOperationException exception) {
                            throw new IllegalStateException(
                                    "Failed to apply SLIM arm model override for " + targetName,
                                    exception);
                        }
                        require(
                                info.getSkin().model() == PlayerModelType.SLIM,
                                "Expected SLIM model for "
                                        + targetName
                                        + ", got "
                                        + info.getSkin().model());
                        matched = true;
                    }
                    require(
                            matched,
                            "Expected PlayerInfo entry for " + targetName + " in active roster.");
                });
        context.waitTick();
    }

    // Redistributes the exact harvested jungle log count across non-overlapping ground spots beyond
    // ItemEntity.mergeWithNeighbours()'s 0.5-block horizontal inflate (ItemEntity.java:216) and
    // adds canopy saplings and sticks so the felled tree's drops stay visibly spread across the
    // clearing.
    private static void scatterJungleTreeDrops(
            final ServerLevel level, final JungleScene scene, final int harvestedLogs) {
        clearItemEntities(level, scene.trunkCenter());

        final List<Vec3> actors = new ArrayList<>();
        actors.add(scene.minerBeforePos());
        actors.addAll(scene.spectatorPositions());

        final Vec3 toCamera =
                new Vec3(
                                scene.cameraPos().x - scene.trunkCenter().x,
                                0.0D,
                                scene.cameraPos().z - scene.trunkCenter().z)
                        .normalize();
        final Vec3 right = new Vec3(toCamera.z, 0.0D, -toCamera.x);

        final List<Vec3> candidateSpots =
                buildJungleDropGrid(level, scene, toCamera, right, actors);
        require(!candidateSpots.isEmpty(), "Expected scatter drop spots in jungle clearing.");

        final List<Vec3> selectedLogSpots = new ArrayList<>();
        final int maxLogStacks = Math.min(JUNGLE_SCATTER_LOG_STACK_TARGET, harvestedLogs);
        for (Vec3 spot : candidateSpots) {
            if (selectedLogSpots.size() >= maxLogStacks) {
                break;
            }
            if (!tooCloseToAny(spot, selectedLogSpots, JUNGLE_DROP_MIN_SAME_ITEM_SPACING_SQ)) {
                selectedLogSpots.add(spot);
            }
        }
        require(
                selectedLogSpots.size() >= JUNGLE_MIN_DROP_STACKS,
                "Expected at least "
                        + JUNGLE_MIN_DROP_STACKS
                        + " scattered jungle log spots, got "
                        + selectedLogSpots.size());

        final int stackCount = selectedLogSpots.size();
        final int basePerStack = harvestedLogs / stackCount;
        int remainder = harvestedLogs % stackCount;
        int spawnedLogs = 0;
        for (Vec3 spot : selectedLogSpots) {
            final int count = basePerStack + (remainder > 0 ? 1 : 0);
            if (remainder > 0) {
                remainder--;
            }
            spawnSettledDrop(level, spot, new ItemStack(Items.JUNGLE_LOG, count));
            spawnedLogs += count;
        }
        require(
                spawnedLogs == harvestedLogs,
                "Expected scattered jungle logs ("
                        + spawnedLogs
                        + ") to match harvested logs ("
                        + harvestedLogs
                        + ").");

        final int spotTotal = candidateSpots.size();
        final int saplingStride = coprimeStride(spotTotal, JUNGLE_SAPLING_PREFERRED_STRIDE);
        final List<Vec3> placedSaplings = new ArrayList<>();
        for (int i = 0;
                i < spotTotal && placedSaplings.size() < JUNGLE_SCATTER_SAPLING_STACKS;
                i++) {
            final Vec3 base =
                    candidateSpots.get(
                            (i * saplingStride + JUNGLE_SAPLING_START_OFFSET) % spotTotal);
            final Vec3 spot =
                    resolveOffsetDropSpot(
                            level,
                            scene,
                            base,
                            right,
                            toCamera,
                            JUNGLE_SAPLING_OFFSET_LAT,
                            JUNGLE_SAPLING_OFFSET_FWD,
                            actors);
            if (spot != null
                    && !tooCloseToAny(spot, placedSaplings, JUNGLE_DROP_MIN_SAME_ITEM_SPACING_SQ)) {
                final int count = JUNGLE_SAPLING_STACK_MIN + (i % JUNGLE_SAPLING_STACK_VARIATION);
                spawnSettledDrop(level, spot, new ItemStack(Items.JUNGLE_SAPLING, count));
                placedSaplings.add(spot);
            }
        }

        final int stickStride = coprimeStride(spotTotal, JUNGLE_STICK_PREFERRED_STRIDE);
        final List<Vec3> placedSticks = new ArrayList<>();
        for (int i = 0; i < spotTotal && placedSticks.size() < JUNGLE_SCATTER_STICK_STACKS; i++) {
            final Vec3 base =
                    candidateSpots.get((i * stickStride + JUNGLE_STICK_START_OFFSET) % spotTotal);
            final Vec3 spot =
                    resolveOffsetDropSpot(
                            level,
                            scene,
                            base,
                            right,
                            toCamera,
                            JUNGLE_STICK_OFFSET_LAT,
                            JUNGLE_STICK_OFFSET_FWD,
                            actors);
            if (spot != null
                    && !tooCloseToAny(spot, placedSticks, JUNGLE_DROP_MIN_SAME_ITEM_SPACING_SQ)) {
                final int count = JUNGLE_STICK_STACK_MIN + (i % JUNGLE_STICK_STACK_VARIATION);
                spawnSettledDrop(level, spot, new ItemStack(Items.STICK, count));
                placedSticks.add(spot);
            }
        }
    }

    private static int coprimeStride(final int size, final int preferred) {
        if (size <= 1) {
            return 1;
        }
        for (int candidate = preferred; candidate < preferred + size; candidate++) {
            final int stride = candidate % size;
            if (stride > 0 && gcd(stride, size) == 1) {
                return stride;
            }
        }
        return 1;
    }

    private static int gcd(final int a, final int b) {
        int x = a;
        int y = b;
        while (y != 0) {
            final int next = x % y;
            x = y;
            y = next;
        }
        return x;
    }

    private static List<Vec3> buildJungleDropGrid(
            final ServerLevel level,
            final JungleScene scene,
            final Vec3 toCamera,
            final Vec3 right,
            final List<Vec3> actors) {
        final List<Vec3> spots = new ArrayList<>();
        int row = 0;
        int index = 0;
        for (double forward = JUNGLE_GRID_FWD_MIN;
                forward <= JUNGLE_GRID_FWD_MAX;
                forward += JUNGLE_GRID_STEP) {
            final double rowShift = ((row % 2) == 0) ? 0.0D : JUNGLE_GRID_ODD_ROW_SHIFT;
            row++;
            for (double lateral = JUNGLE_GRID_LAT_MIN;
                    lateral <= JUNGLE_GRID_LAT_MAX;
                    lateral += JUNGLE_GRID_STEP) {
                final double jitterLat =
                        (((index * JUNGLE_JITTER_LAT_PRIME) % JUNGLE_JITTER_BUCKETS)
                                        - JUNGLE_JITTER_CENTER)
                                * JUNGLE_JITTER_SCALE;
                final double jitterFwd =
                        (((index * JUNGLE_JITTER_FWD_PRIME) % JUNGLE_JITTER_BUCKETS)
                                        - JUNGLE_JITTER_CENTER)
                                * JUNGLE_JITTER_SCALE;
                index++;
                final double lat = lateral + rowShift + jitterLat;
                final double fwd = forward + jitterFwd;
                final double latNorm = lat / JUNGLE_ELLIPSE_LAT_RADIUS;
                final double fwdNorm =
                        (fwd - JUNGLE_ELLIPSE_FWD_CENTER) / JUNGLE_ELLIPSE_FWD_RADIUS;
                if (latNorm * latNorm + fwdNorm * fwdNorm > 1.0D) {
                    continue;
                }
                final Vec3 spot =
                        resolveDropGround(
                                level,
                                scene,
                                scene.trunkCenter().x + right.x * lat + toCamera.x * fwd,
                                scene.trunkCenter().z + right.z * lat + toCamera.z * fwd,
                                actors);
                if (spot != null) {
                    spots.add(spot);
                }
            }
        }
        final Vec3 clearingHeart =
                scene.trunkCenter().add(toCamera.scale(JUNGLE_CLEARING_HEART_FWD));
        spots.sort(Comparator.comparingDouble(spot -> spot.distanceToSqr(clearingHeart)));
        return spots;
    }

    private static Vec3 resolveOffsetDropSpot(
            final ServerLevel level,
            final JungleScene scene,
            final Vec3 base,
            final Vec3 right,
            final Vec3 toCamera,
            final double latOffset,
            final double fwdOffset,
            final List<Vec3> actors) {
        return resolveDropGround(
                level,
                scene,
                base.x + right.x * latOffset + toCamera.x * fwdOffset,
                base.z + right.z * latOffset + toCamera.z * fwdOffset,
                actors);
    }

    private static Vec3 resolveDropGround(
            final ServerLevel level,
            final JungleScene scene,
            final double x,
            final double z,
            final List<Vec3> actors) {
        final int bx = Mth.floor(x);
        final int bz = Mth.floor(z);
        final int groundY = groundSurfaceY(level, bx, bz);
        if (Math.abs(groundY - scene.baseMin().getY()) > JUNGLE_MAX_ELEVATION_DELTA) {
            return null;
        }
        final BlockPos feet = new BlockPos(bx, groundY, bz);
        if (!isSolidNaturalGround(level.getBlockState(feet.below()))
                || !isPassable(level.getBlockState(feet))) {
            return null;
        }
        final Vec3 candidate = new Vec3(x, groundY + JUNGLE_DROP_SPAWN_Y_OFFSET, z);
        if (tooCloseToAny(candidate, actors, JUNGLE_DROP_MIN_ACTOR_CLEARANCE_SQ)) {
            return null;
        }
        return candidate;
    }

    private static boolean tooCloseToAny(
            final Vec3 candidate, final List<Vec3> others, final double minDistSq) {
        for (Vec3 other : others) {
            final double dx = candidate.x - other.x;
            final double dz = candidate.z - other.z;
            if (dx * dx + dz * dz < minDistSq) {
                return true;
            }
        }
        return false;
    }

    private static void spawnSettledDrop(
            final ServerLevel level, final Vec3 pos, final ItemStack stack) {
        final ItemEntity item = new ItemEntity(level, pos.x, pos.y, pos.z, stack, 0.0D, 0.0D, 0.0D);
        item.setNeverPickUp();
        item.setOnGround(true);
        level.addFreshEntity(item);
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
            final ClientGameTestContext context, final List<SyncedItemCheck> checks) {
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

    private static void waitForSceneReady(
            final ClientGameTestContext context, final int chunkWindowRadius) {
        ClientGameTestWaits.waitForChunkWindow(
                context, chunkWindowRadius, CHUNK_WAIT_TIMEOUT_TICKS);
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
            final ServerLevel level,
            final Vec3 center,
            final Item expectedItem,
            final double maxGroundY) {
        final AABB box =
                new AABB(center, center)
                        .inflate(DROP_SCAN_RADIUS, DROP_SCAN_HEIGHT, DROP_SCAN_RADIUS);
        int stacks = 0;
        int total = 0;
        double sumX = 0.0D;
        double sumY = 0.0D;
        double sumZ = 0.0D;
        for (ItemEntity entity : level.getEntitiesOfClass(ItemEntity.class, box)) {
            if (!entity.getItem().is(expectedItem)
                    || !entity.onGround()
                    || entity.getY() > maxGroundY) {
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

    private static float pitchTowards(
            final ServerPlayer bot, final Vec3 from, final Vec3 to, final boolean crouching) {
        final double eyeHeight =
                bot.getDimensions(crouching ? Pose.CROUCHING : Pose.STANDING).eyeHeight();
        final Vec3 delta = to.subtract(from.add(0.0D, eyeHeight, 0.0D));
        final double horizontal = Math.hypot(delta.x, delta.z);
        return Mth.clamp(
                (float) -Math.toDegrees(Math.atan2(delta.y, horizontal)),
                -HALF_TURN_DEGREES / 2.0F,
                HALF_TURN_DEGREES / 2.0F);
    }

    private static String requireProperty(final String key) {
        final String value = System.getProperty(key);
        require(value != null && !value.isBlank(), "Required system property missing: " + key);
        return value;
    }

    private static void closeAllBots(final List<GalleryBot> bots) {
        RuntimeException failure = null;
        for (GalleryBot bot : bots) {
            try {
                bot.close();
            } catch (RuntimeException exception) {
                if (failure == null) {
                    failure = exception;
                } else {
                    failure.addSuppressed(exception);
                }
            }
        }
        if (failure != null) {
            throw failure;
        }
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

    private enum EnumPlaythrough {
        JUNGLE_TREE,
        DEEP_IRON_VEIN
    }

    private enum EnumMinerKit {
        JUNGLE_LUMBERJACK,
        CAVE_DELVER
    }

    private enum EnumSpectatorKit {
        IRON_SHIELD_SCOUT,
        IRON_SHIELD_GUARD,
        DIAMOND_EXPLORER,
        DIAMOND_FIGHTER,
        CAVE_SHIELD_MINER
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
            BlockPos minerBeforeFloor,
            BlockPos minerAfterFloor,
            List<BlockPos> spectatorFloors,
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

    private record GalleryRoster(List<GameProfile> jungleBots, List<GameProfile> caveBots) {}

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
                final MinecraftServer server, final ServerLevel level, final GameProfile profile) {
            final ServerPlayer player =
                    new ServerPlayer(server, level, profile, ClientInformation.createDefault());
            final Connection connection = new Connection(PacketFlow.SERVERBOUND);
            final EmbeddedChannel channel =
                    new EmbeddedChannel(
                            new ChannelOutboundHandlerAdapter() {
                                @Override
                                public void write(
                                        final ChannelHandlerContext ctx,
                                        final Object msg,
                                        final ChannelPromise promise) {
                                    if (msg instanceof ClientboundKeepAlivePacket keepAlive
                                            && player.connection != null) {
                                        server.execute(
                                                () ->
                                                        player.connection.handleKeepAlive(
                                                                new ServerboundKeepAlivePacket(
                                                                        keepAlive.getId())));
                                    }
                                    // Swallow outbound packets after Connection records
                                    // packetListener (Connection.java:194-210 in 26.3).
                                    ReferenceCountUtil.release(msg);
                                    promise.setSuccess();
                                }
                            },
                            connection);
            boolean placed = false;
            try {
                server.getPlayerList()
                        .placeNewPlayer(
                                connection,
                                player,
                                CommonListenerCookie.createInitial(profile, false));
                placed = true;
                player.connection.handleAcceptPlayerLoad(new ServerboundPlayerLoadedPacket());
                player.setGameMode(GameType.SURVIVAL);
            } catch (RuntimeException exception) {
                try {
                    if (placed) {
                        server.getPlayerList().remove(player);
                    }
                } finally {
                    channel.close();
                }
                throw exception;
            }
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
