package io.github.brainage04.vein_miner.gametest;

import static io.github.brainage04.vein_miner.gametest.VeinMinerTestFixtures.ORIGIN;
import static io.github.brainage04.vein_miner.gametest.VeinMinerTestFixtures.allowBlock;
import static io.github.brainage04.vein_miner.gametest.VeinMinerTestFixtures.resetPlayer;

import com.mojang.brigadier.exceptions.CommandSyntaxException;
import io.github.brainage04.brainagelib.gametest.GameTestPlayer;
import io.github.brainage04.vein_miner.command.VeinMinerCommand;
import io.github.brainage04.vein_miner.config.EnumActivationMode;
import io.github.brainage04.vein_miner.config.VeinMinerConfig;
import io.github.brainage04.vein_miner.config.VeinMinerConfigManager;
import io.github.brainage04.vein_miner.player.VeinMinerPlayerSettings;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.List;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.storage.LevelResource;

public final class VeinMinerBehaviourGameTests {
    public static void playerSettingsFromPreviousVersionLoad(final GameTestHelper helper) {
        final var server = helper.getLevel().getServer();
        final Path file =
                server.getWorldPath(LevelResource.ROOT).resolve("vein-miner-players.json");
        final ServerPlayer player = player(helper);
        try {
            final byte[] original = Files.readAllBytes(file);
            try {
                final String previous =
                        "{\n  \"schemaVersion\": 1,\n  \"players\": {\n    \""
                                + player.getUUID()
                                + "\": {\n      \"enabled\": false,\n      \"activationMode\": \"while_not_sneaking\",\n"
                                + "      \"personalWhitelistEnabled\": true,\n      \"personalWhitelist\": [\n"
                                + "        \"minecraft:diamond_ore\"\n      ]\n    }\n  }\n}";
                Files.writeString(file, previous);
                VeinMinerPlayerSettings.load(server);
                helper.assertTrue(
                        !VeinMinerPlayerSettings.isEnabled(player), "The toggle must load");
                helper.assertTrue(
                        VeinMinerPlayerSettings.activationMode(player)
                                == EnumActivationMode.WHILE_NOT_SNEAKING,
                        "The activation mode must load");
                helper.assertTrue(
                        VeinMinerPlayerSettings.personalWhitelist(player)
                                .equals(List.of("minecraft:diamond_ore")),
                        "The personal whitelist must load");
                VeinMinerPlayerSettings.shutdown(server);
                helper.assertTrue(
                        Files.readString(file).equals(previous),
                        "Saving unchanged settings must keep the file's format");
            } finally {
                Files.write(file, original);
                VeinMinerPlayerSettings.load(server);
            }
        } catch (IOException exception) {
            throw new AssertionError(
                    "Could not exercise the world's player settings file", exception);
        }
        helper.succeed();
    }

    private VeinMinerBehaviourGameTests() {}

    public static void unreadablePlayerSettingsAreNotOverwritten(final GameTestHelper helper) {
        final var server = helper.getLevel().getServer();
        final Path file =
                server.getWorldPath(LevelResource.ROOT).resolve("vein-miner-players.json");
        final ServerPlayer player = player(helper);
        try {
            final byte[] original = Files.readAllBytes(file);
            try {
                for (String document :
                        List.of(
                                "{\"schemaVersion\": 1, \"players\": {",
                                "{\"schemaVersion\": 2, \"players\": {}}")) {
                    final byte[] bytes = document.getBytes(StandardCharsets.UTF_8);
                    Files.write(file, bytes);
                    VeinMinerPlayerSettings.load(server);
                    helper.assertTrue(
                            !VeinMinerPlayerSettings.setEnabled(player, false),
                            "Unreadable settings must not be replaced by a preference change");
                    helper.assertTrue(
                            !VeinMinerPlayerSettings.isEnabled(player),
                            "The unsaved preference must still apply this session");
                    helper.assertTrue(
                            VeinMinerPlayerSettings.removePersonalBlock(player, Blocks.STONE)
                                    == VeinMinerPlayerSettings.EnumWhitelistRemoveResult
                                            .NOT_PRESENT,
                            "Removing an absent block must not count as a change");
                    helper.assertTrue(
                            !VeinMinerPlayerSettings.clearPersonalWhitelist(player),
                            "Clearing must report that it was not saved");
                    VeinMinerPlayerSettings.shutdown(server);
                    helper.assertTrue(
                            Arrays.equals(Files.readAllBytes(file), bytes),
                            "Shutdown must preserve unreadable or newer-schema settings: "
                                    + document);
                }
            } finally {
                Files.write(file, original);
                VeinMinerPlayerSettings.load(server);
            }
        } catch (IOException exception) {
            throw new AssertionError(
                    "Could not exercise the world's player settings file", exception);
        } finally {
            resetPlayer(player);
        }
        helper.succeed();
    }

    public static void activationAndTogglesControlConnectedMining(final GameTestHelper helper) {
        final VeinMinerConfig config = VeinMinerConfigManager.getConfig();
        final boolean enabled = config.enableVeinMining;
        final int limit = config.maxOreBlocks;
        final var deniedBlocks = new LinkedHashSet<>(config.deniedBlocks);
        final var deniedTags = new LinkedHashSet<>(config.deniedTags);
        final var whitelist = new LinkedHashSet<>(config.whitelist);
        final ServerPlayer player = player(helper);
        try {
            config.enableVeinMining = true;
            config.maxOreBlocks = 2;
            config.deniedBlocks.clear();
            config.deniedTags.clear();
            allowBlock(config, Blocks.DIAMOND_ORE);
            for (EnumActivationMode mode : EnumActivationMode.values()) {
                VeinMinerPlayerSettings.setActivationMode(player, mode);
                for (boolean sneaking : new boolean[] {false, true}) {
                    player.setShiftKeyDown(sneaking);
                    final boolean expected =
                            switch (mode) {
                                case ALWAYS -> true;
                                case NEVER -> false;
                                case WHILE_SNEAKING -> sneaking;
                                case WHILE_NOT_SNEAKING -> !sneaking;
                            };
                    minePair(helper, player, expected);
                }
            }
            VeinMinerPlayerSettings.setActivationMode(player, EnumActivationMode.ALWAYS);
            VeinMinerPlayerSettings.setEnabled(player, false);
            minePair(helper, player, false);
            VeinMinerPlayerSettings.setEnabled(player, true);
            config.enableVeinMining = false;
            minePair(helper, player, false);
            config.enableVeinMining = true;
            player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.WOODEN_PICKAXE));
            minePair(helper, player, false);
        } finally {
            config.enableVeinMining = enabled;
            config.maxOreBlocks = limit;
            config.deniedBlocks = deniedBlocks;
            config.deniedTags = deniedTags;
            config.whitelist = whitelist;
            resetPlayer(player);
        }
        helper.succeed();
    }

    public static void personalCommandsPersistAndCannotOverrideServerDenials(
            final GameTestHelper helper) {
        final VeinMinerConfig config = VeinMinerConfigManager.getConfig();
        final var whitelist = new LinkedHashSet<>(config.whitelist);
        final var deniedBlocks = new LinkedHashSet<>(config.deniedBlocks);
        final var deniedTags = new LinkedHashSet<>(config.deniedTags);
        final GameTestPlayer fixture =
                GameTestPlayer.join(helper, "VmCommands").gameMode(GameType.SURVIVAL);
        final ServerPlayer player = fixture.player();
        final CommandSourceStack source = player.createCommandSourceStack();
        try {
            config.deniedBlocks.clear();
            config.deniedTags.clear();
            allowBlock(config, Blocks.DIAMOND_ORE);
            run(source, "veinminer whitelist add minecraft:diamond_ore");
            helper.assertTrue(
                    VeinMinerPlayerSettings.isPersonalWhitelistEnabled(player),
                    "Adding a block must enable the personal filter");
            run(source, "veinminer mode while_not_sneaking");
            run(source, "veinminer disable");
            helper.assertTrue(
                    fixture.received("[Vein Miner] Your Vein Miner toggle is now disabled."),
                    "The player must be told about the change, got " + fixture.messageTexts());
            run(source, "veinminer help");
            helper.assertTrue(
                    fixture.received("[Vein Miner] Player commands:")
                            && fixture.received(
                                    "[Vein Miner] /veinminer whitelist add or remove <block> - change your list"),
                    "Help must list the player commands, got " + fixture.messageTexts());
            VeinMinerPlayerSettings.load(helper.getLevel().getServer());
            helper.assertTrue(
                    !VeinMinerPlayerSettings.isEnabled(player),
                    "Disabled preference must survive reload");
            helper.assertTrue(
                    VeinMinerPlayerSettings.activationMode(player)
                            == EnumActivationMode.WHILE_NOT_SNEAKING,
                    "Activation mode must survive reload");
            helper.assertTrue(
                    VeinMinerPlayerSettings.allowsBlock(
                            player, Blocks.DIAMOND_ORE.defaultBlockState()),
                    "Personal whitelist must survive reload");
            run(source, "veinminer whitelist clear");
            helper.assertTrue(
                    !VeinMinerPlayerSettings.allowsBlock(
                            player, Blocks.DIAMOND_ORE.defaultBlockState()),
                    "An enabled empty filter must reject blocks");
            config.deniedBlocks.add("minecraft:diamond_ore");
            helper.assertTrue(
                    execute(source, "veinminer whitelist add minecraft:diamond_ore") == 0,
                    "A personal command must not admit a server-denied block");
            run(source, "veinminer whitelist disable");
            helper.assertTrue(
                    VeinMinerPlayerSettings.allowsBlock(
                            player, Blocks.DIAMOND_ORE.defaultBlockState()),
                    "Disabling the personal filter must restore its pass-through");
        } finally {
            config.whitelist = whitelist;
            config.deniedBlocks = deniedBlocks;
            config.deniedTags = deniedTags;
            resetPlayer(player);
            fixture.close();
        }
        helper.succeed();
    }

    public static void adminCommandsPersistSettingsAndRejectInvalidLimits(
            final GameTestHelper helper) {
        final VeinMinerConfig config = VeinMinerConfigManager.getConfig();
        final boolean enabled = config.enableVeinMining;
        final int ore = config.maxOreBlocks;
        final int tree = config.maxTreeBlocks;
        final int other = config.maxOtherBlocks;
        final CommandSourceStack source =
                helper.getLevel().getServer().createCommandSourceStack().withSuppressedOutput();
        final ServerPlayer player = player(helper);
        try {
            run(source, "veinminer admin disable");
            run(source, "veinminer admin limit ore 7");
            run(source, "veinminer admin limit tree 9");
            run(source, "veinminer admin limit other 3");
            config.enableVeinMining = true;
            config.maxOreBlocks = 1;
            run(source, "veinminer admin reload");
            final VeinMinerConfig reloaded = VeinMinerConfigManager.getConfig();
            helper.assertTrue(
                    !reloaded.enableVeinMining
                            && reloaded.maxOreBlocks == 7
                            && reloaded.maxTreeBlocks == 9
                            && reloaded.maxOtherBlocks == 3,
                    "Admin settings must be saved and reloaded independently");
            expectRejected(source, "veinminer admin limit ore 0");
            expectRejected(source, "veinminer admin limit ore 4097");
            expectRejected(player.createCommandSourceStack(), "veinminer admin enable");
            helper.assertTrue(
                    !reloaded.enableVeinMining && reloaded.maxOreBlocks == 7,
                    "Rejected commands must leave policy unchanged");
        } finally {
            final VeinMinerConfig current = VeinMinerConfigManager.getConfig();
            current.enableVeinMining = enabled;
            current.maxOreBlocks = ore;
            current.maxTreeBlocks = tree;
            current.maxOtherBlocks = other;
            VeinMinerConfigManager.saveToDisk();
            resetPlayer(player);
        }
        helper.succeed();
    }

    public static void globalClearConfirmationDoesNotSurviveShutdown(final GameTestHelper helper) {
        final VeinMinerConfig config = VeinMinerConfigManager.getConfig();
        final var whitelist = new LinkedHashSet<>(config.whitelist);
        final ServerPlayer player = player(helper);
        final CommandSourceStack source =
                helper.getLevel()
                        .getServer()
                        .createCommandSourceStack()
                        .withEntity(player)
                        .withSuppressedOutput();
        try {
            allowBlock(config, Blocks.DIAMOND_ORE);
            run(source, "veinminer admin selection blocks allow clear");
            helper.assertTrue(!config.whitelist.isEmpty(), "First clear must request confirmation");
            VeinMinerCommand.shutdown(source.getServer());
            run(source, "veinminer admin selection blocks allow clear");
            helper.assertTrue(
                    !config.whitelist.isEmpty(),
                    "A previous server's confirmation must not clear this server's whitelist");
            run(source, "veinminer admin selection blocks allow clear");
            helper.assertTrue(
                    config.whitelist.isEmpty(),
                    "Second clear in the same session must clear the whitelist");
        } finally {
            VeinMinerCommand.shutdown(source.getServer());
            config.whitelist = whitelist;
            VeinMinerConfigManager.saveToDisk();
            resetPlayer(player);
        }
        helper.succeed();
    }

    private static ServerPlayer player(final GameTestHelper helper) {
        final ServerPlayer player = (ServerPlayer) helper.makeMockServerPlayer(GameType.SURVIVAL);
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.DIAMOND_PICKAXE));
        VeinMinerPlayerSettings.setEnabled(player, true);
        VeinMinerPlayerSettings.setPersonalWhitelistEnabled(player, false);
        return player;
    }

    private static void minePair(
            final GameTestHelper helper, final ServerPlayer player, final boolean connectedMined) {
        helper.setBlock(ORIGIN, Blocks.DIAMOND_ORE);
        helper.setBlock(ORIGIN.east(), Blocks.DIAMOND_ORE);
        helper.assertTrue(
                player.gameMode.destroyBlock(helper.absolutePos(ORIGIN)),
                "Original block must be mined normally");
        helper.assertTrue(
                helper.getBlockState(ORIGIN.east()).isAir() == connectedMined,
                "Connected mining did not match the activation/tool policy");
    }

    private static int execute(final CommandSourceStack source, final String command) {
        try {
            return source.getServer().getCommands().getDispatcher().execute(command, source);
        } catch (CommandSyntaxException exception) {
            throw new AssertionError("Unexpected rejection of /" + command, exception);
        }
    }

    private static void run(final CommandSourceStack source, final String command) {
        if (execute(source, command) != 1) {
            throw new AssertionError("Command failed: /" + command);
        }
    }

    private static void expectRejected(final CommandSourceStack source, final String command) {
        try {
            source.getServer().getCommands().getDispatcher().execute(command, source);
            throw new AssertionError("Command should have been rejected: /" + command);
        } catch (CommandSyntaxException expected) {
        }
    }
}
