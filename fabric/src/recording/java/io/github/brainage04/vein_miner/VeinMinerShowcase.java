package io.github.brainage04.vein_miner;

import com.mojang.blaze3d.platform.InputConstants;
import io.github.brainage04.minecraftmodconventions.ClientGameTestCommands;
import io.github.brainage04.minecraftmodconventions.ClientGameTestMouse;
import io.github.brainage04.minecraftmodconventions.ClientGameTestPlayerActions;
import io.github.brainage04.minecraftmodconventions.ClientGameTestRecorder;
import io.github.brainage04.minecraftmodconventions.ClientGameTestStages;
import io.github.brainage04.minecraftmodconventions.ClientGameTestWaits;
import io.github.brainage04.vein_miner.VeinMinerShowcaseStations.EnumScene;
import io.github.brainage04.vein_miner.VeinMinerShowcaseStations.Station;
import io.github.brainage04.vein_miner.config.VeinMinerConfig;
import io.github.brainage04.vein_miner.config.VeinMinerConfigManager;
import io.github.brainage04.vein_miner.player.VeinMinerPlayerSettings;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.Predicate;
import java.util.function.ToIntFunction;
import java.util.regex.Pattern;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestDedicatedServerContext;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.SharedConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.core.Direction;
import net.minecraft.locale.Language;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.permissions.PermissionSet;
import net.minecraft.server.players.NameAndId;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.food.FoodConstants;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec2;
import net.minecraft.world.phys.Vec3;

/**
 * The client GameTest's film. Each feature is a pair of stages at one site: the same view, tool and
 * input with the feature off, then with it on. The player types the command that switches the
 * feature, looks at the block and holds the attack key, and each stage checks on the server that
 * the blocks its caption names are the blocks that broke.
 */
@SuppressWarnings("UnstableApiUsage") // Fabric client GameTest API is marked unstable
public final class VeinMinerShowcase {
    private static final int SITE_X = 1;

    /** Long enough to read the settings, the longest answer of the film. */
    private static final int READ_TICKS = 3 * SharedConstants.TICKS_PER_SECOND;

    private static final double WALL_STAND_Z = 3.7D;
    // Far enough back that the whole tree is in the picture from the first frame.
    private static final double TREE_STAND_Z = 4.5D;
    // Low enough that the horizon still moves in the picture's middle once the leaves are gone
    // (R19).
    private static final float TREE_PITCH = -15.0F;
    private static final int TYPE_VISIBLE_TICKS = 8;
    private static final int COMMAND_SETTLE_TICKS = 4;
    // How long a new tool's name stays over the hotbar by default (Hud.java:1201).
    private static final int TOOL_NAME_TICKS = 40;
    private static final int SNEAK_SETTLE_TICKS = 4;
    // The vignette starts fully dark on joining and fades by 1% a tick (Hud.java:1057).
    private static final int VIGNETTE_FADE_TICKS = 300;
    // The mod draws each leaf's delay at random (LeafDecayRateHandler), so the last one can take
    // long.
    private static final int LEAVES_TIMEOUT_TICKS = 200;
    private static final int MINE_TIMEOUT_TICKS = 100;
    private static final int WATCH_LEAVES_TICKS = 40;
    // Food drops by at most one point a tick, and the vein costs eight.
    private static final int HUNGER_TICKS = 9;
    private static final int LOAD_TIMEOUT_TICKS = 600;
    private static final int RENDER_IDLE_TICKS = 5;

    private static final Map<String, Integer> ANSWER_ROWS =
            Map.of("veinminer", 4, "veinminer config", 10, "veinminer whitelist list", 2);

    private static final Pattern SUCCESS =
            Pattern.compile(
                    "\\[(?:VeinMiner|Telekinesis)] (.* is now |Added |Allowed |Denied |Your personal whitelist \\("
                            + "|Vein Mining|VeinMiner config and player settings reloaded)");
    private static final int LIMITED_ORES = 4;
    private static final int SLOT_CENTRE = 8;
    // AbstractContainerScreen.java:33-34 keeps both to its subclasses.
    private static final int INVENTORY_WIDTH = 176;
    private static final int INVENTORY_HEIGHT = 166;
    private static final int HIGH_DURABILITY_COST = 64;
    // The durability the worn pickaxe has left, fewer than the vein needs.
    private static final int WORN_DURABILITY = 6;
    private static final Predicate<ItemStack> IS_RAW_IRON = stack -> stack.is(Items.RAW_IRON);
    private static final double DROP_RANGE = 8.0D;
    private static final float HUNGRY_EXHAUSTION = FoodConstants.EXHAUSTION_DROP;

    private final ClientGameTestContext context;
    private final TestDedicatedServerContext server;
    private final VeinMinerShowcaseStations stations;
    private final int standY;

    private VeinMinerShowcase(
            final ClientGameTestContext context,
            final TestDedicatedServerContext server,
            final int standY) {
        this.context = context;
        this.server = server;
        this.standY = standY;
        this.stations = new VeinMinerShowcaseStations(standY);
    }

    public static void film(
            final ClientGameTestContext context, final TestDedicatedServerContext server) {
        check(
                FabricLoader.getInstance().isModLoaded("telekinesis"),
                "The film shows Telekinesis: load it in this run, see fabric/build.gradle");
        final int standY =
                server.computeOnServer(
                        minecraftServer ->
                                minecraftServer
                                        .overworld()
                                        .getHeight(Heightmap.Types.MOTION_BLOCKING, 0, 0));
        final VeinMinerShowcase film = new VeinMinerShowcase(context, server, standY);
        final Path directory = VeinMinerConfigManager.configDirectory();
        final SavedFile settings =
                SavedFile.of(directory.resolve(VeinMinerConfigManager.FILE_NAME));
        final SavedFile players = SavedFile.of(VeinMinerPlayerSettings.configuredFile());
        try {
            settings.delete();
            players.delete();
            server.runOnServer(
                    minecraftServer -> {
                        reloadSettings();
                        prepareWorld(minecraftServer);
                    });
            film.run();
        } finally {
            settings.restore();
            players.restore();
            server.runOnServer(
                    minecraftServer -> {
                        reloadSettings();
                        turnTelekinesisOff(player(minecraftServer));
                        minecraftServer
                                .getPlayerList()
                                .getPlayers()
                                .forEach(
                                        player ->
                                                minecraftServer
                                                        .getPlayerList()
                                                        .deop(
                                                                new NameAndId(
                                                                        player.getUUID(),
                                                                        player
                                                                                .getScoreboardName())));
                    });
        }
    }

    private static void reloadSettings() {
        check(
                VeinMinerConfigManager.reloadFromDisk() && VeinMinerPlayerSettings.reload(),
                "The settings files must load");
    }

    /** A settings file as it was before the film, whose commands save their changes to it. */
    private record SavedFile(Path path, Optional<byte[]> content) {
        static SavedFile of(final Path path) {
            try {
                return new SavedFile(
                        path,
                        Files.exists(path)
                                ? Optional.of(Files.readAllBytes(path))
                                : Optional.empty());
            } catch (IOException exception) {
                throw new UncheckedIOException(exception);
            }
        }

        void delete() {
            try {
                Files.deleteIfExists(this.path);
            } catch (IOException exception) {
                throw new UncheckedIOException(exception);
            }
        }

        void restore() {
            this.delete();
            this.content.ifPresent(
                    bytes -> {
                        try {
                            Files.write(this.path, bytes);
                        } catch (IOException exception) {
                            throw new UncheckedIOException(exception);
                        }
                    });
        }
    }

    private static void prepareWorld(final MinecraftServer minecraftServer) {
        // film-setting: the whole film has one time of day and clear weather
        command(minecraftServer, "gamerule advance_time false");
        // film-setting: the whole film has one time of day and clear weather
        command(minecraftServer, "gamerule advance_weather false");
        command(minecraftServer, "gamerule spawn_mobs false");
        command(minecraftServer, "difficulty normal");
        // film-setting: the whole film has one time of day and clear weather
        command(minecraftServer, "time set noon");
        // film-setting: the whole film has one time of day and clear weather
        command(minecraftServer, "weather clear");
        final ServerPlayer player = player(minecraftServer);
        minecraftServer
                .getPlayerList()
                .op(new NameAndId(player.getUUID(), player.getScoreboardName()));
    }

    private void run() {
        for (EnumScene scene : EnumScene.values()) {
            this.server.runOnServer(
                    minecraftServer ->
                            this.stations.findSeed(player(minecraftServer).level(), scene));
        }
        // F3 + H in the game: a tool's tooltip then shows its durability as a number.
        this.context.runOnClient(client -> client.options.advancedItemTooltips = true);
        this.context.waitTicks(VIGNETTE_FADE_TICKS);
        // The client draws a section when it first comes into view, which no scene may wait for.
        for (Direction direction : Direction.Plane.HORIZONTAL) {
            this.context.runOnClient(client -> client.player.setYRot(direction.toYRot()));
            ClientGameTestWaits.waitForWholeView(
                    this.context, RENDER_IDLE_TICKS, LOAD_TIMEOUT_TICKS);
        }
        boolean atWall = pairs().getFirst().scene().wall();
        for (Pair pair : pairs()) {
            this.filmSide(pair, pair.off(), "off", pair.scene().wall() != atWall);
            this.filmSide(pair, pair.on(), "on", false);
            atWall = pair.scene().wall();
        }
        this.filmCommands("status", "Your status", "What applies to you right now", "veinminer");
        this.filmCommands(
                "settings",
                "Server settings",
                "Operators read them and reload the config file",
                "veinminer config reload",
                "veinminer config");
    }

    private static List<Pair> pairs() {
        final ToIntFunction<Station> one = station -> 1;
        final ToIntFunction<Station> vein = station -> station.vein().size();
        final Consumer<ServerPlayer> none = player -> {};
        return List.of(
                new Pair(
                        "vein",
                        "Mining an iron vein",
                        EnumScene.IRON,
                        none,
                        new Side(
                                "Vanilla behavior (only the ore you mine breaks)",
                                EnumPlay.MINE,
                                true,
                                one,
                                "veinminer disable"),
                        new Side(
                                setting("enabled") + " On: sneak and mine the whole vein",
                                EnumPlay.MINE,
                                true,
                                vein,
                                "veinminer enable")),
                new Pair(
                        "tree",
                        "Felling a tree",
                        EnumScene.OAK,
                        none,
                        new Side(
                                "Vanilla behavior (only the log you mine breaks)",
                                EnumPlay.MINE,
                                true,
                                one,
                                "veinminer toggle"),
                        new Side(
                                setting("enabled") + " On: one log fells the whole tree",
                                EnumPlay.MINE,
                                true,
                                vein,
                                "veinminer toggle")),
                new Pair(
                        "leaves",
                        "Leaves of a felled tree",
                        EnumScene.OAK,
                        none,
                        new Side(
                                setting("fast_leaf_decay") + " Off: the leaves stay up",
                                EnumPlay.MINE_AND_KEEP_LEAVES,
                                true,
                                vein,
                                "veinminer config fast_leaf_decay disable"),
                        new Side(
                                setting("fast_leaf_decay") + " On: the leaves fall in seconds",
                                EnumPlay.MINE_AND_DROP_LEAVES,
                                true,
                                vein,
                                "veinminer config fast_leaf_decay enable")),
                new Pair(
                        "raw-gold",
                        "A gold vein holding raw gold blocks",
                        EnumScene.RAW_GOLD,
                        none,
                        new Side(
                                setting("better_ores") + " Off: same block only",
                                EnumPlay.MINE,
                                true,
                                Station::sameBlock,
                                "veinminer config better_ores disable"),
                        new Side(
                                setting("better_ores") + " On: raw gold joins",
                                EnumPlay.MINE,
                                true,
                                vein,
                                "veinminer config better_ores enable")),
                new Pair(
                        "better-trees",
                        "A tree with stripped logs and wood",
                        EnumScene.STRIPPED_OAK,
                        none,
                        new Side(
                                setting("better_trees") + " Off: only oak logs join",
                                EnumPlay.MINE,
                                true,
                                Station::sameBlock,
                                "veinminer config better_trees disable"),
                        new Side(
                                setting("better_trees") + " On: stripped wood joins",
                                EnumPlay.MINE,
                                true,
                                vein,
                                "veinminer config better_trees enable")),
                new Pair(
                        "adjacency",
                        "A vein that runs diagonally",
                        EnumScene.DIAGONAL_IRON,
                        none,
                        new Side(
                                choice("faces") + ": diagonal ores stay",
                                EnumPlay.MINE,
                                true,
                                Station::faces,
                                "veinminer config adjacency faces"),
                        new Side(
                                choice("faces_edges_corners") + ": diagonal ores join",
                                EnumPlay.MINE,
                                true,
                                vein,
                                "veinminer config adjacency faces_edges_corners")),
                new Pair(
                        "default-mode",
                        "The mode players start with",
                        EnumScene.IRON,
                        none,
                        new Side(
                                setting("default_mode")
                                        + " "
                                        + choice("never")
                                        + ": one ore breaks",
                                EnumPlay.MINE,
                                false,
                                one,
                                "veinminer config default_mode never"),
                        new Side(
                                setting("default_mode")
                                        + " "
                                        + choice("always")
                                        + ": no need to sneak",
                                EnumPlay.MINE,
                                false,
                                vein,
                                "veinminer config default_mode always")),
                new Pair(
                        "mode",
                        "Choosing your own mode",
                        EnumScene.IRON,
                        none,
                        new Side(
                                "Activation mode " + choice("never") + ": sneaking breaks one ore",
                                EnumPlay.MINE,
                                true,
                                one,
                                "veinminer mode never"),
                        new Side(
                                "Activation mode " + choice("always") + ": mining breaks the vein",
                                EnumPlay.MINE,
                                false,
                                vein,
                                "veinminer mode always")),
                new Pair(
                        "not-sneaking",
                        "Mining veins while standing",
                        EnumScene.IRON,
                        none,
                        new Side(
                                choice("while_not_sneaking") + ": sneaking breaks one ore",
                                EnumPlay.MINE,
                                true,
                                one,
                                "veinminer mode while_not_sneaking"),
                        new Side("Standing up, the whole vein breaks", EnumPlay.MINE, false, vein)),
                new Pair(
                        "whitelist",
                        "Your own whitelist",
                        EnumScene.DIAMOND,
                        none,
                        new Side(
                                "Personal Whitelist Off: the vein breaks",
                                EnumPlay.MINE,
                                true,
                                vein,
                                "veinminer whitelist disable"),
                        new Side(
                                "Only iron ore listed: one diamond ore breaks",
                                EnumPlay.MINE,
                                true,
                                one,
                                "veinminer whitelist add iron_ore",
                                "veinminer whitelist list")),
                new Pair(
                        "allow",
                        "Adding a block for everyone",
                        EnumScene.ANDESITE,
                        none,
                        new Side(
                                "Andesite not in "
                                        + setting("selection_blocks_allow")
                                        + ": one breaks",
                                EnumPlay.MINE,
                                true,
                                one),
                        new Side(
                                "Andesite in "
                                        + setting("selection_blocks_allow")
                                        + ": the vein breaks",
                                EnumPlay.MINE,
                                true,
                                vein,
                                "veinminer config selection blocks allow add andesite")),
                new Pair(
                        "tags",
                        "Adding a whole block tag for everyone",
                        EnumScene.STONE_AND_ANDESITE,
                        none,
                        new Side(
                                "No stone in " + setting("selection_tags_allow") + ": one breaks",
                                EnumPlay.MINE,
                                true,
                                one),
                        new Side(
                                "Stone in "
                                        + setting("selection_tags_allow")
                                        + ": both rocks break",
                                EnumPlay.MINE,
                                true,
                                vein,
                                "veinminer config selection tags allow add"
                                        + " base_stone_overworld")),
                new Pair(
                        "deny",
                        "Denying a block for everyone",
                        EnumScene.DIAMOND,
                        none,
                        new Side(
                                "Diamond ore not in "
                                        + setting("selection_blocks_deny")
                                        + ": all break",
                                EnumPlay.MINE,
                                true,
                                vein),
                        new Side(
                                "Diamond ore in "
                                        + setting("selection_blocks_deny")
                                        + ": one breaks",
                                EnumPlay.MINE,
                                true,
                                one,
                                "veinminer config selection blocks deny add diamond_ore")),
                new Pair(
                        "limit",
                        "Limiting the vein size",
                        EnumScene.IRON_FOR_LIMIT,
                        none,
                        new Side(
                                "Default " + setting("limit_ore") + ": the whole vein breaks",
                                EnumPlay.MINE,
                                true,
                                vein),
                        new Side(
                                "Low " + setting("limit_ore") + ": only a few ores break",
                                EnumPlay.MINE,
                                true,
                                station -> LIMITED_ORES,
                                "veinminer config limit ore " + LIMITED_ORES)),
                new Pair(
                        "protect-tool",
                        "A nearly broken pickaxe",
                        EnumScene.IRON,
                        VeinMinerShowcase::wearPickaxe,
                        new Side(
                                setting("durability_protect_tool") + " Off: the pickaxe breaks",
                                EnumPlay.MINE,
                                true,
                                station -> WORN_DURABILITY,
                                player ->
                                        check(
                                                player.getMainHandItem().isEmpty(),
                                                "The unprotected pickaxe must break"),
                                "veinminer config durability protect_tool disable"),
                        new Side(
                                setting("durability_protect_tool") + " On: the pickaxe survives",
                                EnumPlay.MINE_AND_READ_TOOL,
                                true,
                                station -> WORN_DURABILITY - 1,
                                player -> {
                                    final ItemStack tool = player.getMainHandItem();
                                    check(
                                            tool.getMaxDamage() - tool.getDamageValue() == 1,
                                            "The protected pickaxe must keep 1 durability, has "
                                                    + tool);
                                },
                                "veinminer config durability protect_tool enable")),
                new Pair(
                        "durability-cost",
                        setting("durability_cost") + " of each extra block",
                        EnumScene.IRON,
                        none,
                        new Side(
                                "No " + setting("durability_cost") + ": extra ores are free",
                                EnumPlay.MINE_AND_READ_TOOL,
                                true,
                                vein,
                                player ->
                                        check(
                                                player.getMainHandItem().getDamageValue() == 1,
                                                "Free extra blocks must not wear the pickaxe"),
                                "veinminer config durability cost 0"),
                        new Side(
                                "High " + setting("durability_cost") + ": each ore wears the tool",
                                EnumPlay.MINE_AND_READ_TOOL,
                                true,
                                vein,
                                player ->
                                        check(
                                                player.getMainHandItem().getDamageValue()
                                                        > HIGH_DURABILITY_COST,
                                                "Each extra ore must wear the pickaxe"),
                                "veinminer config durability cost " + HIGH_DURABILITY_COST)),
                new Pair(
                        "exhaustion",
                        setting("exhaustion") + " of each extra block",
                        EnumScene.IRON,
                        player -> player.getFoodData().setSaturation(0.0F),
                        new Side(
                                "No " + setting("exhaustion") + ": your hunger bar stays full",
                                EnumPlay.MINE,
                                true,
                                vein,
                                player ->
                                        check(
                                                player.getFoodData().getFoodLevel()
                                                        >= FoodConstants.MAX_FOOD - 1,
                                                "No exhaustion must keep the player fed"),
                                "veinminer config exhaustion 0"),
                        new Side(
                                "High " + setting("exhaustion") + ": your hunger bar drops",
                                EnumPlay.MINE,
                                true,
                                vein,
                                player ->
                                        check(
                                                player.getFoodData().getFoodLevel()
                                                        <= FoodConstants.MAX_FOOD - 6,
                                                "Exhaustion 4 per ore must cost three haunches"),
                                "veinminer config exhaustion " + HUNGRY_EXHAUSTION)),
                new Pair(
                        "server-switch",
                        "The switch for the whole server",
                        EnumScene.IRON,
                        none,
                        new Side(
                                setting("enabled") + " Off for everyone: one breaks",
                                EnumPlay.MINE,
                                true,
                                one,
                                "veinminer config enabled disable"),
                        new Side(
                                setting("enabled") + " On for everyone: all break",
                                EnumPlay.MINE,
                                true,
                                vein,
                                "veinminer config enabled enable")),
                new Pair(
                        "telekinesis",
                        "Together with the Telekinesis mod",
                        EnumScene.IRON,
                        none,
                        new Side(
                                "Telekinesis Off: the whole vein drops on the ground",
                                EnumPlay.MINE,
                                true,
                                vein,
                                player ->
                                        check(
                                                !player.getInventory().contains(IS_RAW_IRON)
                                                        && !drops(player).isEmpty(),
                                                "The drops must lie in the world"),
                                "telekinesis disable"),
                        new Side(
                                "Telekinesis On: the whole vein goes straight to you",
                                EnumPlay.MINE,
                                true,
                                vein,
                                player ->
                                        check(
                                                player.getInventory().contains(IS_RAW_IRON)
                                                        && drops(player).isEmpty(),
                                                "The drops must reach the player, but there lie "
                                                        + drops(player)),
                                "telekinesis enable")));
    }

    private static String setting(final String key) {
        return translation("config.vein_miner." + key);
    }

    private static String choice(final String key) {
        return translation("config.vein_miner.value." + key);
    }

    private static String translation(final String key) {
        check(Language.getInstance().has(key), "No name for " + key);
        return Language.getInstance().getOrDefault(key);
    }

    private void filmSide(
            final Pair pair, final Side side, final String half, final boolean startsElsewhere) {
        final boolean first = side == pair.off();
        final Station station =
                this.server.computeOnServer(
                        minecraftServer -> this.arrive(minecraftServer, pair, first));
        this.waitForSite(station, standZ(pair.scene()));
        this.context.waitTicks(TOOL_NAME_TICKS);

        final String id = "veinminer." + pair.id() + "." + half;
        ClientGameTestCommands.clearChat(this.context);
        ClientGameTestStages.markStage(id);
        if (startsElsewhere) {
            ClientGameTestStages.allowNewStart(
                    this.context, "A tree is higher than a rock face, so the player stands back");
        }
        ClientGameTestRecorder.showStep(this.context, id, pair.title(), side.subtitle());
        for (String typed : side.commands()) {
            this.type(typed);
        }
        if (side.sneak()) {
            this.context.getInput().holdKey(options -> options.keyShift);
            this.context.waitTicks(SNEAK_SETTLE_TICKS);
        }
        final boolean watchesLeaves =
                side.play() == EnumPlay.MINE_AND_KEEP_LEAVES
                        || side.play() == EnumPlay.MINE_AND_DROP_LEAVES;
        try {
            if (watchesLeaves) {
                this.mineAndWatchLeaves(side.play(), station);
                // Standing up in the scene would move the view while only the sky fills it.
                this.end(id);
            } else {
                ClientGameTestPlayerActions.mine(this.context, station.target());
            }
        } finally {
            if (side.sneak()) {
                this.context.getInput().releaseKey(options -> options.keyShift);
            }
        }
        if (side.play() == EnumPlay.MINE_AND_READ_TOOL) {
            // The view still rises, which must not happen behind the open inventory.
            this.context.waitTicks(SNEAK_SETTLE_TICKS);
            ClientGameTestStages.hold(this::readTool);
        }
        if (!watchesLeaves) {
            this.end(id);
        }
        this.context.waitTicks(HUNGER_TICKS);
        this.server.runOnServer(
                minecraftServer -> {
                    final ServerPlayer player = player(minecraftServer);
                    final ServerLevel level = player.level();
                    final long mined =
                            station.vein().stream()
                                    .filter(pos -> level.getBlockState(pos).isAir())
                                    .count();
                    check(
                            mined == side.mined().applyAsInt(station),
                            id + " broke " + mined + " of " + station);
                    side.check().accept(player);
                });
    }

    private void end(final String id) {
        ClientGameTestStages.endStage(this.context, id);
        if (this.context.computeOnClient(client -> client.gui.screen() != null)) {
            this.context.getInput().pressKey(InputConstants.KEY_ESCAPE);
        }
    }

    /** A stage that only shows what a command answers, at the site of the stage before it. */
    private void filmCommands(
            final String name, final String title, final String subtitle, final String... typed) {
        final String id = "veinminer." + name;
        ClientGameTestCommands.clearChat(this.context);
        ClientGameTestStages.markStage(id);
        ClientGameTestRecorder.showStep(this.context, id, title, subtitle);
        for (String line : typed) {
            this.type(line);
        }
        // A closed chat shows too few lines for these answers, so the player opens it to read.
        this.context.getInput().pressKey(options -> options.keyChat);
        ClientGameTestStages.hold(this.context, READ_TICKS);
        this.context.getInput().pressKey(InputConstants.KEY_ESCAPE);
        this.end(id);
    }

    private void type(final String line) {
        final int before = ClientGameTestCommands.chatLines(this.context).size();
        // The chat screen stands still so that the command can be read.
        ClientGameTestStages.hold(
                () -> {
                    ClientGameTestCommands.typeCommand(this.context, line, TYPE_VISIBLE_TICKS);
                    this.context.waitTicks(COMMAND_SETTLE_TICKS);
                });
        final List<String> lines = ClientGameTestCommands.chatLines(this.context);
        // The chat keeps its newest message first (ChatComponent.java:305).
        final List<String> answers = lines.subList(0, lines.size() - before);
        check(
                answers.size() == ANSWER_ROWS.getOrDefault(line, 1)
                        && SUCCESS.matcher(answers.getLast()).lookingAt()
                        && answers.stream().noneMatch(answer -> answer.contains("could not be")),
                "/" + line + " must succeed, but answered " + answers);
    }

    /** Builds the stage's site and puts the player in front of it, before the stage is filmed. */
    private Station arrive(
            final MinecraftServer minecraftServer, final Pair pair, final boolean first) {
        final ServerPlayer player = player(minecraftServer);
        final ServerLevel level = player.level();
        if (first) {
            resetSettings(player);
        }
        final EnumScene scene = pair.scene();
        final Station station = this.stations.build(level, scene, SITE_X);

        player.setGameMode(GameType.SURVIVAL);
        player.getInventory().clearContent();
        player.getInventory()
                .setItem(
                        0, new ItemStack(scene.wall() ? Items.DIAMOND_PICKAXE : Items.DIAMOND_AXE));
        player.setExperienceLevels(0);
        player.setExperiencePoints(0);
        player.getFoodData().setFoodLevel(FoodConstants.MAX_FOOD);
        player.getFoodData().setSaturation(FoodConstants.START_SATURATION);
        pair.kit().accept(player);
        player.teleportTo(
                level,
                SITE_X + 0.5D,
                this.standY,
                standZ(scene),
                Set.of(),
                180.0F,
                scene.wall() ? 0.0F : TREE_PITCH,
                false);
        player.setDeltaMovement(Vec3.ZERO);
        return station;
    }

    /** Puts back every server and player setting that the film's commands change. */
    private static void resetSettings(final ServerPlayer player) {
        final VeinMinerConfig config = VeinMinerConfigManager.getConfig();
        final VeinMinerConfig defaults = VeinMinerConfig.createDefault();
        config.enableVeinMining = defaults.enableVeinMining;
        config.defaultActivationMode = defaults.defaultActivationMode;
        config.adjacencyMode = defaults.adjacencyMode;
        config.maxOreBlocks = defaults.maxOreBlocks;
        config.betterOreVeinMining = defaults.betterOreVeinMining;
        config.betterTreeVeinMining = defaults.betterTreeVeinMining;
        config.durabilityCostPerBlock = defaults.durabilityCostPerBlock;
        config.stopBeforeBreakingTool = defaults.stopBeforeBreakingTool;
        config.exhaustionCostPerBlock = defaults.exhaustionCostPerBlock;
        config.fastLeafDecayEnabled = defaults.fastLeafDecayEnabled;
        config.whitelist = defaults.whitelist;
        config.allowedTags = defaults.allowedTags;
        config.deniedBlocks = defaults.deniedBlocks;
        VeinMinerPlayerSettings.setEnabled(player, true);
        VeinMinerPlayerSettings.clearPersonalWhitelist(player);
        VeinMinerPlayerSettings.setPersonalWhitelistEnabled(player, false);
        if (VeinMinerPlayerSettings.activationMode(player) != config.defaultActivationMode) {
            VeinMinerPlayerSettings.setActivationMode(player, config.defaultActivationMode);
        }
        turnTelekinesisOff(player);
    }

    private static double standZ(final EnumScene scene) {
        return scene.wall() ? WALL_STAND_Z : TREE_STAND_Z;
    }

    /** Only the pair about Telekinesis turns it on. */
    private static void turnTelekinesisOff(final ServerPlayer player) {
        player.level()
                .getServer()
                .getCommands()
                .performPrefixedCommand(
                        player.createCommandSourceStack().withSuppressedOutput(),
                        "telekinesis disable");
    }

    private void waitForSite(final Station station, final double standZ) {
        this.context.waitFor(
                client ->
                        Math.abs(client.player.getZ() - standZ) < 0.1D
                                && station.vein().stream()
                                        .noneMatch(pos -> client.level.getBlockState(pos).isAir()),
                LOAD_TIMEOUT_TICKS);
        ClientGameTestWaits.waitForWholeView(this.context, RENDER_IDLE_TICKS, LOAD_TIMEOUT_TICKS);
    }

    private void mineAndWatchLeaves(final EnumPlay play, final Station station) {
        ClientGameTestPlayerActions.requireLookingAtBlock(this.context, station.target());
        // Letting go is the scene's last input, which may not lie long before its end (R18).
        this.context.getInput().holdKey(options -> options.keyAttack);
        try {
            this.context.waitFor(
                    client -> client.level.getBlockState(station.target()).isAir(),
                    MINE_TIMEOUT_TICKS);
            this.watchLeaves(play, station);
        } finally {
            this.context.getInput().releaseKey(options -> options.keyAttack);
        }
    }

    private void watchLeaves(final EnumPlay play, final Station station) {
        if (play == EnumPlay.MINE_AND_KEEP_LEAVES) {
            ClientGameTestStages.hold(this.context, WATCH_LEAVES_TICKS);
            check(this.hasLeaves(station), "Without fast decay the leaves must stay up");
        } else if (play == EnumPlay.MINE_AND_DROP_LEAVES) {
            ClientGameTestStages.hold(
                    () ->
                            this.context.waitFor(
                                    client -> !this.hasLeaves(client, station),
                                    LEAVES_TIMEOUT_TICKS));
        }
    }

    /** Opens the inventory and points at the pickaxe, whose tooltip has its durability. */
    private void readTool() {
        this.context.getInput().pressKey(options -> options.keyInventory);
        this.context.waitFor(client -> client.gui.screen() instanceof InventoryScreen);
        ClientGameTestMouse.glideTo(
                this.context,
                this.context.computeOnClient(
                        client -> {
                            final Slot slot =
                                    client.player.inventoryMenu.getSlot(
                                            InventoryMenu.USE_ROW_SLOT_START);
                            return new Vec2(
                                    (client.getWindow().getGuiScaledWidth() - INVENTORY_WIDTH)
                                                    / 2.0F
                                            + slot.x
                                            + SLOT_CENTRE,
                                    (client.getWindow().getGuiScaledHeight() - INVENTORY_HEIGHT)
                                                    / 2.0F
                                            + slot.y
                                            + SLOT_CENTRE);
                        }));
    }

    private boolean hasLeaves(final Station station) {
        return this.context.computeOnClient(client -> this.hasLeaves(client, station));
    }

    private boolean hasLeaves(final Minecraft client, final Station station) {
        return client.level
                .getBlockStates(
                        new AABB(
                                station.siteX() - 3,
                                this.standY,
                                -3,
                                station.siteX() + 4,
                                this.standY + 10,
                                4))
                .anyMatch(state -> state.is(Blocks.OAK_LEAVES));
    }

    private static List<ItemEntity> drops(final ServerPlayer player) {
        return player.level()
                .getEntitiesOfClass(ItemEntity.class, player.getBoundingBox().inflate(DROP_RANGE));
    }

    private static void wearPickaxe(final ServerPlayer player) {
        final ItemStack tool = player.getInventory().getItem(0);
        tool.setDamageValue(tool.getMaxDamage() - WORN_DURABILITY);
    }

    private static ServerPlayer player(final MinecraftServer server) {
        return server.getPlayerList().getPlayers().getFirst();
    }

    private static void command(final MinecraftServer server, final String command) {
        server.getCommands()
                .performPrefixedCommand(
                        server.createCommandSourceStack()
                                .withPermission(PermissionSet.ALL_PERMISSIONS)
                                .withSuppressedOutput(),
                        command);
    }

    private static void check(final boolean condition, final String failure) {
        if (!condition) {
            throw new AssertionError(failure);
        }
    }

    private enum EnumPlay {
        MINE,
        MINE_AND_READ_TOOL,
        MINE_AND_KEEP_LEAVES,
        MINE_AND_DROP_LEAVES
    }

    private record Pair(
            String id,
            String title,
            EnumScene scene,
            Consumer<ServerPlayer> kit,
            Side off,
            Side on) {}

    private record Side(
            String subtitle,
            EnumPlay play,
            boolean sneak,
            ToIntFunction<Station> mined,
            Consumer<ServerPlayer> check,
            List<String> commands) {
        Side(
                final String subtitle,
                final EnumPlay play,
                final boolean sneak,
                final ToIntFunction<Station> mined,
                final Consumer<ServerPlayer> check,
                final String... commands) {
            this(subtitle, play, sneak, mined, check, List.of(commands));
        }

        Side(
                final String subtitle,
                final EnumPlay play,
                final boolean sneak,
                final ToIntFunction<Station> mined,
                final String... commands) {
            this(subtitle, play, sneak, mined, player -> {}, List.of(commands));
        }
    }
}
