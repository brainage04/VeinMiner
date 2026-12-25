package io.github.brainage04.vein_miner.gametest;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.suggestion.Suggestion;
import io.github.brainage04.brainagelib.gametest.CapturedCommandOutput;
import io.github.brainage04.brainagelib.gametest.CommandAnswers;
import io.github.brainage04.brainagelib.gametest.GameTestPlayer;
import io.github.brainage04.vein_miner.command.VeinMinerCommand;
import io.github.brainage04.vein_miner.config.VeinMinerConfig;
import io.github.brainage04.vein_miner.config.VeinMinerConfigManager;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.permissions.LevelBasedPermissionSet;
import net.minecraft.world.level.GameType;

public final class VeinMinerCommandGameTests {
    private static final String TAGS = "veinminer config selection tags ";

    /** Every command, once. */
    private static final List<String> COMMANDS =
            List.of(
                    "veinminer",
                    "veinminer help",
                    "veinminer status",
                    "veinminer toggle",
                    "veinminer enable",
                    "veinminer disable",
                    "veinminer mode while_sneaking",
                    "veinminer mode while_not_sneaking",
                    "veinminer mode always",
                    "veinminer mode never",
                    "veinminer whitelist",
                    "veinminer whitelist add iron_ore",
                    "veinminer whitelist remove iron_ore",
                    "veinminer whitelist list",
                    "veinminer whitelist list 2",
                    "veinminer whitelist clear",
                    "veinminer whitelist enable",
                    "veinminer whitelist disable",
                    "veinminer config",
                    "veinminer config status",
                    "veinminer config enabled",
                    "veinminer config enabled status",
                    "veinminer config enabled enable",
                    "veinminer config enabled disable",
                    "veinminer config enabled toggle",
                    "veinminer config default_mode",
                    "veinminer config default_mode status",
                    "veinminer config default_mode while_sneaking",
                    "veinminer config default_mode while_not_sneaking",
                    "veinminer config default_mode always",
                    "veinminer config default_mode never",
                    "veinminer config adjacency",
                    "veinminer config adjacency status",
                    "veinminer config adjacency faces",
                    "veinminer config adjacency faces_edges",
                    "veinminer config adjacency faces_edges_corners",
                    "veinminer config limit",
                    "veinminer config limit status",
                    "veinminer config limit ore",
                    "veinminer config limit ore status",
                    "veinminer config limit ore 8",
                    "veinminer config limit tree",
                    "veinminer config limit tree status",
                    "veinminer config limit tree 8",
                    "veinminer config limit other",
                    "veinminer config limit other status",
                    "veinminer config limit other 8",
                    "veinminer config durability",
                    "veinminer config durability status",
                    "veinminer config durability cost",
                    "veinminer config durability cost status",
                    "veinminer config durability cost 1",
                    "veinminer config durability minimum_remaining",
                    "veinminer config durability minimum_remaining status",
                    "veinminer config durability minimum_remaining 1",
                    "veinminer config durability protect_tool",
                    "veinminer config durability protect_tool status",
                    "veinminer config durability protect_tool enable",
                    "veinminer config durability protect_tool disable",
                    "veinminer config durability protect_tool toggle",
                    "veinminer config exhaustion",
                    "veinminer config exhaustion status",
                    "veinminer config exhaustion 0.5",
                    "veinminer config better_ores",
                    "veinminer config better_ores status",
                    "veinminer config better_ores enable",
                    "veinminer config better_ores disable",
                    "veinminer config better_ores toggle",
                    "veinminer config better_trees",
                    "veinminer config better_trees status",
                    "veinminer config better_trees enable",
                    "veinminer config better_trees disable",
                    "veinminer config better_trees toggle",
                    "veinminer config fast_leaf_decay",
                    "veinminer config fast_leaf_decay status",
                    "veinminer config fast_leaf_decay enable",
                    "veinminer config fast_leaf_decay disable",
                    "veinminer config fast_leaf_decay toggle",
                    "veinminer config fast_leaf_decay multiplier",
                    "veinminer config fast_leaf_decay multiplier status",
                    "veinminer config fast_leaf_decay multiplier 10",
                    "veinminer config selection",
                    "veinminer config selection status",
                    "veinminer config selection blocks allow add stone",
                    "veinminer config selection blocks allow remove stone",
                    "veinminer config selection blocks allow list",
                    "veinminer config selection blocks allow list 2",
                    "veinminer config selection blocks deny add stone",
                    "veinminer config selection blocks deny remove stone",
                    "veinminer config selection blocks deny list",
                    "veinminer config selection blocks deny list 2",
                    "veinminer config selection blocks allow clear",
                    "veinminer config selection tags allow add minecraft:logs",
                    "veinminer config selection tags allow remove minecraft:logs",
                    "veinminer config selection tags allow list",
                    "veinminer config selection tags allow list 2",
                    "veinminer config selection tags deny add minecraft:logs",
                    "veinminer config selection tags deny remove minecraft:logs",
                    "veinminer config selection tags deny list",
                    "veinminer config selection tags deny list 2",
                    "veinminer config reload");

    private VeinMinerCommandGameTests() {}

    public static void selectionTagCommandsAcceptNamespacedIds(final GameTestHelper helper) {
        final MinecraftServer server = helper.getLevel().getServer();
        final CommandDispatcher<CommandSourceStack> dispatcher =
                server.getCommands().getDispatcher();
        final CommandSourceStack source = server.createCommandSourceStack();
        final VeinMinerConfig config = VeinMinerConfigManager.getConfig();
        final LinkedHashSet<String> allowed = new LinkedHashSet<>(config.allowedTags);
        final LinkedHashSet<String> denied = new LinkedHashSet<>(config.deniedTags);
        try {
            config.allowedTags.clear();
            config.deniedTags.clear();

            run(dispatcher, source, TAGS + "allow add c:ores");
            run(dispatcher, source, TAGS + "allow add planks");
            run(dispatcher, source, TAGS + "deny add minecraft:logs");
            assertSelection(List.of("c:ores", "minecraft:planks"), config.allowedTags, "allowed");
            assertSelection(List.of("minecraft:logs"), config.deniedTags, "denied");
            run(dispatcher, source, TAGS + "allow list");
            run(dispatcher, source, TAGS + "deny list 1");

            final List<String> removable = suggestions(dispatcher, source, TAGS + "allow remove ");
            assertTrue(
                    removable.equals(List.of("c:ores", "minecraft:planks")),
                    "Expected remove to suggest the allowed tags, got " + removable);
            assertTrue(
                    suggestions(dispatcher, source, TAGS + "deny add minecraft:lo")
                            .contains("minecraft:logs"),
                    "Expected add to suggest block tags");

            run(dispatcher, source, TAGS + "allow remove c:ores");
            run(dispatcher, source, TAGS + "allow remove minecraft:planks");
            run(dispatcher, source, TAGS + "deny remove logs");
            assertSelection(List.of(), config.allowedTags, "allowed");
            assertSelection(List.of(), config.deniedTags, "denied");
        } finally {
            config.allowedTags = allowed;
            config.deniedTags = denied;
            VeinMinerConfigManager.saveToDisk();
        }
        helper.succeed();
    }

    public static void blockMessagesShowNamesAndIds(final GameTestHelper helper) {
        final CommandDispatcher<CommandSourceStack> dispatcher =
                helper.getLevel().getServer().getCommands().getDispatcher();
        final VeinMinerConfig config = VeinMinerConfigManager.getConfig();
        final LinkedHashSet<String> allowed = config.whitelist;
        final LinkedHashSet<String> denied = config.deniedBlocks;
        final LinkedHashSet<String> allowedTags = config.allowedTags;
        final LinkedHashSet<String> deniedTags = config.deniedTags;
        final int oreLimit = config.maxOreBlocks;
        final GameTestPlayer fixture =
                GameTestPlayer.join(helper, "VmNames").gameMode(GameType.SURVIVAL);
        final CommandSourceStack source =
                fixture.player()
                        .createCommandSourceStack()
                        .withPermission(LevelBasedPermissionSet.GAMEMASTER);
        final List<String> wrong = new ArrayList<>();
        try {
            VeinMinerTestFixtures.resetPlayer(fixture.player());
            config.whitelist = new LinkedHashSet<>(List.of("gone_mod:gone_ore"));
            config.deniedBlocks = new LinkedHashSet<>();
            config.allowedTags = new LinkedHashSet<>();
            config.deniedTags = new LinkedHashSet<>();
            final String allow = "veinminer config selection blocks allow ";
            final String deny = "veinminer config selection blocks deny ";
            final String personal = "veinminer whitelist ";
            for (final Map.Entry<String, String> expected :
                    List.of(
                            Map.entry(
                                    allow + "add iron_ore",
                                    "Allowed Iron Ore (minecraft:iron_ore)."),
                            Map.entry(
                                    allow + "add iron_ore",
                                    "Iron Ore (minecraft:iron_ore) is already in that selection."),
                            Map.entry(allow + "add torch", "Allowed Torch (minecraft:torch)."),
                            Map.entry(
                                    allow + "add wall_torch",
                                    "Allowed Torch (minecraft:wall_torch)."),
                            Map.entry(
                                    allow + "list",
                                    "Explicitly allowed blocks (4 entries, page 1/1):"
                                            + "\n- gone_mod:gone_ore"
                                            + "\n- Iron Ore (minecraft:iron_ore)"
                                            + "\n- Torch (minecraft:torch)"
                                            + "\n- Torch (minecraft:wall_torch)"),
                            Map.entry(
                                    personal + "add iron_ore",
                                    "Added Iron Ore (minecraft:iron_ore) to your personal whitelist, which is now in use."),
                            Map.entry(
                                    personal + "add iron_ore",
                                    "Iron Ore (minecraft:iron_ore) is already in your personal whitelist."),
                            Map.entry(
                                    personal + "add stone",
                                    "Stone (minecraft:stone) is not allowed by the server selection policy."),
                            Map.entry(
                                    personal + "list",
                                    "Your personal whitelist (1 entry, page 1/1):\n- Iron Ore (minecraft:iron_ore)"),
                            Map.entry(
                                    "veinminer config selection",
                                    "Allowed: 4 blocks   Denied: none"),
                            Map.entry("veinminer config limit ore 1", "Ore Limit is now 1 block."),
                            Map.entry("veinminer config limit ore", "Ore Limit: 1 block"),
                            Map.entry("veinminer config limit ore 2", "Ore Limit is now 2 blocks."),
                            Map.entry(
                                    personal + "remove iron_ore",
                                    "Removed Iron Ore (minecraft:iron_ore) from your personal whitelist."),
                            Map.entry(
                                    personal + "remove iron_ore",
                                    "Iron Ore (minecraft:iron_ore) is not in your personal whitelist."),
                            Map.entry(
                                    allow + "remove iron_ore",
                                    "Removed Iron Ore (minecraft:iron_ore) from the allowed block selection."),
                            Map.entry(
                                    allow + "remove iron_ore",
                                    "Iron Ore (minecraft:iron_ore) is not in that selection."),
                            Map.entry(
                                    deny + "add iron_ore", "Denied Iron Ore (minecraft:iron_ore)."),
                            Map.entry(
                                    "veinminer config selection",
                                    "Allowed: 3 blocks   Denied: 1 block"),
                            Map.entry(
                                    deny + "remove iron_ore",
                                    "Removed Iron Ore (minecraft:iron_ore) from the denied block selection."))) {
                fixture.clearMessages();
                execute(dispatcher, source, expected.getKey());
                if (!String.join("\n", fixture.messageTexts())
                        .equals("[VeinMiner] " + expected.getValue())) {
                    wrong.add("/" + expected.getKey() + ": " + fixture.messageTexts());
                }
            }
            assertTrue(wrong.isEmpty(), "Expected names and IDs, got " + wrong);
            assertTrue(
                    suggestions(dispatcher, source, allow + "add minecraft:iron_o")
                            .contains("minecraft:iron_ore"),
                    "Expected completion to suggest the ID that has to be typed");
            assertUnknownBlockIsNamedAsTyped(dispatcher, source, allow + "add no_such_block");
        } finally {
            config.whitelist = allowed;
            config.deniedBlocks = denied;
            config.allowedTags = allowedTags;
            config.deniedTags = deniedTags;
            config.maxOreBlocks = oreLimit;
            VeinMinerConfigManager.saveToDisk();
            VeinMinerTestFixtures.resetPlayer(fixture.player());
            fixture.close();
        }
        helper.succeed();
    }

    public static void everyCommandAnswersInTheSharedStyle(final GameTestHelper helper) {
        final VeinMinerConfig config = VeinMinerConfigManager.getConfig();
        final VeinMinerTestFixtures.ConfigSnapshot snapshot =
                new VeinMinerTestFixtures.ConfigSnapshot(config);
        final GameTestPlayer fixture =
                GameTestPlayer.join(helper, "VmAnswers").gameMode(GameType.SURVIVAL);
        try {
            CommandAnswers.check(fixture, Set.of("veinminer"), COMMANDS);
        } finally {
            VeinMinerCommand.shutdown(helper.getLevel().getServer());
            snapshot.restore(VeinMinerConfigManager.getConfig());
            VeinMinerConfigManager.saveToDisk();
            VeinMinerTestFixtures.resetPlayer(fixture.player());
            fixture.close();
        }
        helper.succeed();
    }

    public static void theStatusOffersOnlyWhatThePlayerMayUse(final GameTestHelper helper) {
        final CommandDispatcher<CommandSourceStack> dispatcher =
                helper.getLevel().getServer().getCommands().getDispatcher();
        final VeinMinerConfig config = VeinMinerConfigManager.getConfig();
        final boolean enabled = config.enableVeinMining;
        final boolean protectsTool = config.stopBeforeBreakingTool;
        final int minimum = config.minimumRemainingDurability;
        final GameTestPlayer fixture =
                GameTestPlayer.join(helper, "VmStatus").gameMode(GameType.SURVIVAL);
        final CapturedCommandOutput console = new CapturedCommandOutput();
        try {
            final ServerPlayer player = fixture.player();
            VeinMinerTestFixtures.resetPlayer(player);
            config.enableVeinMining = true;
            final CommandSourceStack guest = player.createCommandSourceStack();
            final CommandSourceStack operator =
                    guest.withPermission(LevelBasedPermissionSet.GAMEMASTER);
            assertLastLine(
                    fixture,
                    dispatcher,
                    operator,
                    "[Turn off] [Change mode] [Whitelist] [Server settings]");
            assertLastLine(fixture, dispatcher, guest, "[Turn off] [Change mode] [Whitelist]");
            execute(dispatcher, guest, "veinminer disable");
            assertLastLine(fixture, dispatcher, guest, "[Turn on] [Change mode] [Whitelist]");
            execute(dispatcher, guest, "veinminer enable");
            config.enableVeinMining = false;
            assertLastLine(fixture, dispatcher, guest, "[Change mode] [Whitelist]");
            assertTrue(
                    fixture.received("[VeinMiner] Vein Mining: Off (turned off on this server)"),
                    "Expected the reason, got " + fixture.messageTexts());
            execute(dispatcher, console.source(helper.getLevel().getServer()), "veinminer");
            assertTrue(
                    !console.text().contains("[Change mode]"),
                    "The console cannot click, got " + console.text());
            config.stopBeforeBreakingTool = false;
            config.minimumRemainingDurability = 7;
            execute(
                    dispatcher,
                    console.source(helper.getLevel().getServer()),
                    "veinminer config durability");
            assertTrue(
                    console.text().contains("Off (would keep 7 durability)"),
                    "The console cannot read hover text, got " + console.text());
        } finally {
            config.enableVeinMining = enabled;
            config.stopBeforeBreakingTool = protectsTool;
            config.minimumRemainingDurability = minimum;
            VeinMinerTestFixtures.resetPlayer(fixture.player());
            fixture.close();
        }
        helper.succeed();
    }

    private static void assertLastLine(
            final GameTestPlayer fixture,
            final CommandDispatcher<CommandSourceStack> dispatcher,
            final CommandSourceStack source,
            final String expected) {
        fixture.clearMessages();
        execute(dispatcher, source, "veinminer");
        assertTrue(
                fixture.messageTexts().getLast().equals(expected),
                "Expected " + expected + ", got " + fixture.messageTexts());
    }

    private static void assertUnknownBlockIsNamedAsTyped(
            final CommandDispatcher<CommandSourceStack> dispatcher,
            final CommandSourceStack source,
            final String command) {
        try {
            dispatcher.execute(command, source);
        } catch (CommandSyntaxException exception) {
            assertTrue(
                    exception.getMessage().contains("minecraft:no_such_block"),
                    "Expected the error to name the block, got " + exception.getMessage());
            return;
        }
        throw new AssertionError("/" + command + " must be rejected");
    }

    private static int execute(
            final CommandDispatcher<CommandSourceStack> dispatcher,
            final CommandSourceStack source,
            final String command) {
        try {
            return dispatcher.execute(command, source);
        } catch (CommandSyntaxException exception) {
            throw new AssertionError(
                    "/" + command + " was rejected: " + exception.getMessage(), exception);
        }
    }

    private static void run(
            final CommandDispatcher<CommandSourceStack> dispatcher,
            final CommandSourceStack source,
            final String command) {
        assertTrue(execute(dispatcher, source, command) == 1, "/" + command + " did not succeed");
    }

    private static List<String> suggestions(
            final CommandDispatcher<CommandSourceStack> dispatcher,
            final CommandSourceStack source,
            final String partialCommand) {
        return dispatcher
                .getCompletionSuggestions(dispatcher.parse(partialCommand, source))
                .join()
                .getList()
                .stream()
                .map(Suggestion::getText)
                .toList();
    }

    private static void assertSelection(
            final List<String> expected, final LinkedHashSet<String> actual, final String name) {
        assertTrue(
                List.copyOf(actual).equals(expected),
                "Expected " + name + " tags " + expected + ", got " + actual);
    }

    private static void assertTrue(final boolean condition, final String message) {
        if (!condition) {
            throw new AssertionError(message);
        }
    }
}
