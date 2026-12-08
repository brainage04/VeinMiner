package io.github.brainage04.vein_miner.command;

import static net.minecraft.commands.Commands.argument;
import static net.minecraft.commands.Commands.literal;

import com.mojang.brigadier.Command;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.ArgumentType;
import com.mojang.brigadier.arguments.FloatArgumentType;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.builder.RequiredArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.suggestion.SuggestionProvider;
import com.mojang.brigadier.suggestion.Suggestions;
import com.mojang.brigadier.suggestion.SuggestionsBuilder;
import io.github.brainage04.brainagelib.confirmation.ConfirmationWindow;
import io.github.brainage04.brainagelib.feedback.ModFeedback;
import io.github.brainage04.brainagelib.help.HelpPage;
import io.github.brainage04.vein_miner.VeinMiner;
import io.github.brainage04.vein_miner.config.EnumActivationMode;
import io.github.brainage04.vein_miner.config.EnumAdjacencyMode;
import io.github.brainage04.vein_miner.config.VeinMinerConfig;
import io.github.brainage04.vein_miner.config.VeinMinerConfigManager;
import io.github.brainage04.vein_miner.player.VeinMinerPlayerSettings;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.function.Consumer;
import java.util.function.Supplier;
import net.minecraft.SharedConstants;
import net.minecraft.commands.CommandBuildContext;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.commands.arguments.IdentifierArgument;
import net.minecraft.commands.arguments.blocks.BlockStateArgument;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.block.Block;

public final class VeinMinerCommand {
    private static final int LIST_PAGE_SIZE = 10;
    private static final ModFeedback FEEDBACK = ModFeedback.create(VeinMiner.MOD_NAME);
    private static final HelpPage HELP =
            HelpPage.create(FEEDBACK, "veinminer")
                    .line("/veinminer - show your Vein Miner status")
                    .line(
                            "/veinminer toggle, enable or disable - turn vein mining on or off for you")
                    .line(
                            "/veinminer mode <while_sneaking|while_not_sneaking|always|never>"
                                    + " - choose when vein mining starts")
                    .line(
                            "/veinminer whitelist enable or disable - mine veins only of the blocks"
                                    + " on your own list")
                    .line("/veinminer whitelist add or remove <block> - change your list")
                    .line("/veinminer whitelist list [page] or clear - show or empty your list")
                    .line("/veinminer admin - server settings, for operators");
    private static final int GLOBAL_WHITELIST_CLEAR_SECONDS = 10;
    private static final ConfirmationWindow<UUID> GLOBAL_WHITELIST_CLEAR =
            new ConfirmationWindow<>(
                    GLOBAL_WHITELIST_CLEAR_SECONDS * SharedConstants.TICKS_PER_SECOND,
                    ConfirmationWindow.Boundary.EXCLUSIVE);

    private VeinMinerCommand() {}

    public static void initialize(
            final CommandDispatcher<CommandSourceStack> dispatcher,
            final CommandBuildContext buildContext) {
        final Entry<Block> block =
                new Entry<>(
                        "block",
                        () -> BlockStateArgument.block(buildContext),
                        (context, name) ->
                                BlockStateArgument.getBlock(context, name).getState().getBlock());
        final Entry<Identifier> tag =
                new Entry<>("tag", IdentifierArgument::id, IdentifierArgument::getId);
        dispatcher.register(
                literal("veinminer")
                        .executes(context -> showStatus(context.getSource()))
                        .then(literal("help").executes(context -> HELP.show(context.getSource())))
                        .then(
                                literal("status")
                                        .executes(context -> showStatus(context.getSource())))
                        .then(
                                literal("toggle")
                                        .executes(context -> togglePersonal(context.getSource())))
                        .then(
                                literal("enable")
                                        .executes(
                                                context -> setPersonal(context.getSource(), true)))
                        .then(
                                literal("disable")
                                        .executes(
                                                context -> setPersonal(context.getSource(), false)))
                        .then(personalModeCommands())
                        .then(personalWhitelistCommands(block))
                        .then(adminCommands(block, tag)));
    }

    private static LiteralArgumentBuilder<CommandSourceStack> personalModeCommands() {
        return literal("mode")
                .then(
                        literal("while_sneaking")
                                .executes(
                                        context ->
                                                setPersonalMode(
                                                        context.getSource(),
                                                        EnumActivationMode.WHILE_SNEAKING)))
                .then(
                        literal("while_not_sneaking")
                                .executes(
                                        context ->
                                                setPersonalMode(
                                                        context.getSource(),
                                                        EnumActivationMode.WHILE_NOT_SNEAKING)))
                .then(
                        literal("always")
                                .executes(
                                        context ->
                                                setPersonalMode(
                                                        context.getSource(),
                                                        EnumActivationMode.ALWAYS)))
                .then(
                        literal("never")
                                .executes(
                                        context ->
                                                setPersonalMode(
                                                        context.getSource(),
                                                        EnumActivationMode.NEVER)));
    }

    private static LiteralArgumentBuilder<CommandSourceStack> personalWhitelistCommands(
            final Entry<Block> block) {
        return listCommands(
                literal("whitelist")
                        .executes(context -> showPersonalWhitelistStatus(context.getSource()))
                        .then(
                                literal("enable")
                                        .executes(
                                                context ->
                                                        setPersonalWhitelistEnabled(
                                                                context.getSource(), true)))
                        .then(
                                literal("disable")
                                        .executes(
                                                context ->
                                                        setPersonalWhitelistEnabled(
                                                                context.getSource(), false))),
                block,
                null,
                null,
                VeinMinerCommand::addPersonalBlock,
                VeinMinerCommand::removePersonalBlock,
                context -> clearPersonalWhitelist(context.getSource()),
                VeinMinerCommand::listPersonalWhitelist);
    }

    private static LiteralArgumentBuilder<CommandSourceStack> adminCommands(
            final Entry<Block> block, final Entry<Identifier> tag) {
        return literal("admin")
                .requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS))
                .executes(context -> showAdminStatus(context.getSource()))
                .then(literal("toggle").executes(context -> toggleGlobal(context.getSource())))
                .then(literal("enable").executes(context -> setGlobal(context.getSource(), true)))
                .then(literal("disable").executes(context -> setGlobal(context.getSource(), false)))
                .then(literal("reload").executes(context -> reload(context.getSource())))
                .then(
                        literal("default_mode")
                                .then(
                                        literal("while_sneaking")
                                                .executes(
                                                        context ->
                                                                setDefaultMode(
                                                                        context.getSource(),
                                                                        EnumActivationMode
                                                                                .WHILE_SNEAKING)))
                                .then(
                                        literal("while_not_sneaking")
                                                .executes(
                                                        context ->
                                                                setDefaultMode(
                                                                        context.getSource(),
                                                                        EnumActivationMode
                                                                                .WHILE_NOT_SNEAKING)))
                                .then(
                                        literal("always")
                                                .executes(
                                                        context ->
                                                                setDefaultMode(
                                                                        context.getSource(),
                                                                        EnumActivationMode.ALWAYS)))
                                .then(
                                        literal("never")
                                                .executes(
                                                        context ->
                                                                setDefaultMode(
                                                                        context.getSource(),
                                                                        EnumActivationMode.NEVER))))
                .then(
                        literal("adjacency")
                                .then(
                                        literal("faces")
                                                .executes(
                                                        context ->
                                                                setAdjacency(
                                                                        context.getSource(),
                                                                        EnumAdjacencyMode.FACES)))
                                .then(
                                        literal("faces_edges")
                                                .executes(
                                                        context ->
                                                                setAdjacency(
                                                                        context.getSource(),
                                                                        EnumAdjacencyMode
                                                                                .FACES_EDGES)))
                                .then(
                                        literal("faces_edges_corners")
                                                .executes(
                                                        context ->
                                                                setAdjacency(
                                                                        context.getSource(),
                                                                        EnumAdjacencyMode
                                                                                .FACES_EDGES_CORNERS))))
                .then(
                        literal("limit")
                                .then(limitCommand("ore", VeinMinerConfig.EnumBlockCategory.ORE))
                                .then(limitCommand("tree", VeinMinerConfig.EnumBlockCategory.TREE))
                                .then(
                                        limitCommand(
                                                "other", VeinMinerConfig.EnumBlockCategory.OTHER)))
                .then(
                        literal("durability")
                                .then(
                                        literal("cost")
                                                .then(
                                                        argument(
                                                                        "points",
                                                                        IntegerArgumentType.integer(
                                                                                0,
                                                                                VeinMinerConfig
                                                                                        .MAX_DURABILITY_COST))
                                                                .executes(
                                                                        context ->
                                                                                setDurabilityCost(
                                                                                        context
                                                                                                .getSource(),
                                                                                        IntegerArgumentType
                                                                                                .getInteger(
                                                                                                        context,
                                                                                                        "points")))))
                                .then(
                                        literal("minimum_remaining")
                                                .then(
                                                        argument(
                                                                        "points",
                                                                        IntegerArgumentType.integer(
                                                                                0,
                                                                                VeinMinerConfig
                                                                                        .MAX_BLOCKS_PER_VEIN))
                                                                .executes(
                                                                        context ->
                                                                                setMinimumDurability(
                                                                                        context
                                                                                                .getSource(),
                                                                                        IntegerArgumentType
                                                                                                .getInteger(
                                                                                                        context,
                                                                                                        "points")))))
                                .then(
                                        literal("protect_tool")
                                                .then(
                                                        literal("enable")
                                                                .executes(
                                                                        context ->
                                                                                setToolProtection(
                                                                                        context
                                                                                                .getSource(),
                                                                                        true)))
                                                .then(
                                                        literal("disable")
                                                                .executes(
                                                                        context ->
                                                                                setToolProtection(
                                                                                        context
                                                                                                .getSource(),
                                                                                        false)))))
                .then(
                        literal("exhaustion")
                                .then(
                                        argument(
                                                        "amount",
                                                        FloatArgumentType.floatArg(
                                                                0.0F,
                                                                VeinMinerConfig
                                                                        .MAX_EXHAUSTION_COST))
                                                .executes(
                                                        context ->
                                                                setExhaustionCost(
                                                                        context.getSource(),
                                                                        FloatArgumentType.getFloat(
                                                                                context,
                                                                                "amount")))))
                .then(
                        literal("better_ores")
                                .then(
                                        literal("enable")
                                                .executes(
                                                        context ->
                                                                setBetterOres(
                                                                        context.getSource(), true)))
                                .then(
                                        literal("disable")
                                                .executes(
                                                        context ->
                                                                setBetterOres(
                                                                        context.getSource(),
                                                                        false))))
                .then(
                        literal("better_trees")
                                .then(
                                        literal("enable")
                                                .executes(
                                                        context ->
                                                                setBetterTrees(
                                                                        context.getSource(), true)))
                                .then(
                                        literal("disable")
                                                .executes(
                                                        context ->
                                                                setBetterTrees(
                                                                        context.getSource(),
                                                                        false))))
                .then(
                        literal("fast_leaf_decay")
                                .then(
                                        literal("enable")
                                                .executes(
                                                        context ->
                                                                setFastLeafDecay(
                                                                        context.getSource(), true)))
                                .then(
                                        literal("disable")
                                                .executes(
                                                        context ->
                                                                setFastLeafDecay(
                                                                        context.getSource(),
                                                                        false)))
                                .then(
                                        literal("multiplier")
                                                .then(
                                                        argument(
                                                                        "amount",
                                                                        IntegerArgumentType.integer(
                                                                                1,
                                                                                VeinMinerConfig
                                                                                        .MAX_LEAF_DECAY_SPEED_MULTIPLIER))
                                                                .executes(
                                                                        context ->
                                                                                setLeafDecayMultiplier(
                                                                                        context
                                                                                                .getSource(),
                                                                                        IntegerArgumentType
                                                                                                .getInteger(
                                                                                                        context,
                                                                                                        "amount"))))))
                .then(
                        literal("selection")
                                .then(
                                        literal("blocks")
                                                .then(blockSelectionCommands("allow", block, false))
                                                .then(blockSelectionCommands("deny", block, true)))
                                .then(
                                        literal("tags")
                                                .then(tagSelectionCommands("allow", tag, false))
                                                .then(tagSelectionCommands("deny", tag, true))));
    }

    private static LiteralArgumentBuilder<CommandSourceStack> limitCommand(
            final String name, final VeinMinerConfig.EnumBlockCategory category) {
        return literal(name)
                .then(
                        argument(
                                        "blocks",
                                        IntegerArgumentType.integer(
                                                1, VeinMinerConfig.MAX_BLOCKS_PER_VEIN))
                                .executes(
                                        context ->
                                                setLimit(
                                                        context.getSource(),
                                                        category,
                                                        IntegerArgumentType.getInteger(
                                                                context, "blocks"))));
    }

    private static LiteralArgumentBuilder<CommandSourceStack> blockSelectionCommands(
            final String name, final Entry<Block> block, final boolean denied) {
        return listCommands(
                literal(name),
                block,
                null,
                null,
                (source, value) -> addGlobalBlock(source, value, denied),
                (source, value) -> removeGlobalBlock(source, value, denied),
                denied ? null : context -> clearGlobalWhitelist(context.getSource()),
                (source, page) ->
                        listSelection(
                                source,
                                denied ? "Denied blocks" : "Explicitly allowed blocks",
                                sorted(blockSelection(denied)),
                                page));
    }

    private static LiteralArgumentBuilder<CommandSourceStack> tagSelectionCommands(
            final String name, final Entry<Identifier> tag, final boolean denied) {
        return listCommands(
                literal(name),
                tag,
                VeinMinerCommand::suggestBlockTags,
                (context, builder) -> suggestSelectedTags(builder, denied),
                (source, value) -> addGlobalTag(source, value, denied),
                (source, value) -> removeGlobalTag(source, value, denied),
                null,
                (source, page) ->
                        listSelection(
                                source,
                                denied ? "Denied block tags" : "Allowed block tags",
                                sorted(tagSelection(denied)),
                                page));
    }

    private static LinkedHashSet<String> blockSelection(final boolean denied) {
        final VeinMinerConfig config = VeinMinerConfigManager.getConfig();
        return denied ? config.deniedBlocks : config.whitelist;
    }

    private static LinkedHashSet<String> tagSelection(final boolean denied) {
        final VeinMinerConfig config = VeinMinerConfigManager.getConfig();
        return denied ? config.deniedTags : config.allowedTags;
    }

    /**
     * Adds {@code add <entry>}, {@code remove <entry>}, {@code clear} when given, and {@code list
     * [page]} to the node of one of the five block lists.
     */
    private static <T> LiteralArgumentBuilder<CommandSourceStack> listCommands(
            final LiteralArgumentBuilder<CommandSourceStack> node,
            final Entry<T> entry,
            final SuggestionProvider<CommandSourceStack> addSuggestions,
            final SuggestionProvider<CommandSourceStack> removeSuggestions,
            final ISourceAction<T> add,
            final ISourceAction<T> remove,
            final Command<CommandSourceStack> clear,
            final ISourceAction<Integer> list) {
        node.then(literal("add").then(entry.argument(addSuggestions, add)))
                .then(literal("remove").then(entry.argument(removeSuggestions, remove)));
        if (clear != null) {
            node.then(literal("clear").executes(clear));
        }
        return node.then(
                literal("list")
                        .executes(context -> list.run(context.getSource(), 1))
                        .then(
                                argument("page", IntegerArgumentType.integer(1))
                                        .executes(
                                                context ->
                                                        list.run(
                                                                context.getSource(),
                                                                IntegerArgumentType.getInteger(
                                                                        context, "page")))));
    }

    @FunctionalInterface
    private interface ISourceAction<T> {
        int run(CommandSourceStack source, T value) throws CommandSyntaxException;
    }

    @FunctionalInterface
    private interface IArgumentReader<T> {
        T read(CommandContext<CommandSourceStack> context, String name);
    }

    /** What a block list holds: the argument's name, its type and how to read the entry. */
    private record Entry<T>(
            String name, Supplier<ArgumentType<?>> type, IArgumentReader<T> reader) {
        private RequiredArgumentBuilder<CommandSourceStack, ?> argument(
                final SuggestionProvider<CommandSourceStack> suggestions,
                final ISourceAction<T> action) {
            return Commands.argument(this.name, this.type.get())
                    .suggests(suggestions)
                    .executes(
                            context ->
                                    action.run(
                                            context.getSource(),
                                            this.reader.read(context, this.name)));
        }
    }

    public static void shutdown(final MinecraftServer server) {
        GLOBAL_WHITELIST_CLEAR.clear();
    }

    public static void tick(final MinecraftServer server) {
        GLOBAL_WHITELIST_CLEAR.expire(
                server.getTickCount(),
                id -> {
                    final ServerPlayer player = server.getPlayerList().getPlayer(id);
                    if (player != null) {
                        FEEDBACK.neutral(player, "Global whitelist clear cancelled.");
                    }
                });
    }

    private static int showStatus(final CommandSourceStack source) {
        final VeinMinerConfig config = VeinMinerConfigManager.getConfig();
        final ServerPlayer player;
        try {
            player = source.getPlayerOrException();
        } catch (CommandSyntaxException exception) {
            return showAdminStatus(source);
        }

        FEEDBACK.neutral(player, "Status");
        FEEDBACK.neutral(
                player,
                "Global mining: %s | Your toggle: %s | Effective: %s",
                onOff(config.enableVeinMining),
                onOff(VeinMinerPlayerSettings.isEnabled(player)),
                onOff(config.enableVeinMining && VeinMinerPlayerSettings.isEnabled(player)));
        FEEDBACK.neutral(
                player,
                "Activation: %s | Personal whitelist: %s (%d blocks)",
                VeinMinerPlayerSettings.activationMode(player).serializedName(),
                onOff(VeinMinerPlayerSettings.isPersonalWhitelistEnabled(player)),
                VeinMinerPlayerSettings.personalWhitelist(player).size());
        FEEDBACK.neutral(
                player, "Use /veinminer toggle, /veinminer mode <mode>, or /veinminer whitelist.");
        FEEDBACK.neutral(player, "Operator controls (if permitted): /veinminer admin");
        return 1;
    }

    private static int showAdminStatus(final CommandSourceStack source) {
        final VeinMinerConfig config = VeinMinerConfigManager.getConfig();
        FEEDBACK.neutral(
                source,
                "Server config: global=%s, default mode=%s, adjacency=%s",
                onOff(config.enableVeinMining),
                config.defaultActivationMode.serializedName(),
                config.adjacencyMode.serializedName());
        FEEDBACK.neutral(
                source,
                "Limits: ore=%d, tree=%d, other=%d",
                config.maxOreBlocks,
                config.maxTreeBlocks,
                config.maxOtherBlocks);
        FEEDBACK.neutral(
                source,
                "Costs/additional block: durability=%d, exhaustion=%s, protect tool=%s at %d remaining",
                config.durabilityCostPerBlock,
                config.exhaustionCostPerBlock,
                onOff(config.stopBeforeBreakingTool),
                config.minimumRemainingDurability);
        FEEDBACK.neutral(
                source,
                "Selection: %d blocks + %d tags allowed; %d blocks + %d tags denied",
                config.whitelist.size(),
                config.allowedTags.size(),
                config.deniedBlocks.size(),
                config.deniedTags.size());
        FEEDBACK.neutral(
                source,
                "Trees=%s, ores=%s, fast leaf decay=%s (%dx). Use /veinminer admin <setting>.",
                onOff(config.betterTreeVeinMining),
                onOff(config.betterOreVeinMining),
                onOff(config.fastLeafDecayEnabled),
                config.leafDecaySpeedMultiplier);
        return 1;
    }

    private static int togglePersonal(final CommandSourceStack source)
            throws CommandSyntaxException {
        final ServerPlayer player = source.getPlayerOrException();
        return setPersonal(source, !VeinMinerPlayerSettings.isEnabled(player));
    }

    private static int setPersonal(final CommandSourceStack source, final boolean enabled)
            throws CommandSyntaxException {
        final ServerPlayer player = source.getPlayerOrException();
        final boolean saved = VeinMinerPlayerSettings.setEnabled(player, enabled);
        FEEDBACK.click(player);
        if (!saved) {
            return FEEDBACK.failure(
                    source,
                    "Your Vein Miner toggle changed for this session but could not be saved.");
        }
        return FEEDBACK.success(source, "Your Vein Miner toggle is now %s.", false, onOff(enabled));
    }

    private static int setPersonalMode(
            final CommandSourceStack source, final EnumActivationMode mode)
            throws CommandSyntaxException {
        final ServerPlayer player = source.getPlayerOrException();
        final boolean saved = VeinMinerPlayerSettings.setActivationMode(player, mode);
        FEEDBACK.click(player);
        if (!saved) {
            return FEEDBACK.failure(
                    source,
                    "Your activation mode changed for this session but could not be saved.");
        }
        return FEEDBACK.success(
                source, "Your activation mode is now %s.", false, mode.serializedName());
    }

    private static int showPersonalWhitelistStatus(final CommandSourceStack source)
            throws CommandSyntaxException {
        final ServerPlayer player = source.getPlayerOrException();
        return FEEDBACK.neutral(
                source,
                "Personal whitelist: %s, %d/%d blocks. Use add, remove, list, clear, enable, or disable.",
                onOff(VeinMinerPlayerSettings.isPersonalWhitelistEnabled(player)),
                VeinMinerPlayerSettings.personalWhitelist(player).size(),
                VeinMinerPlayerSettings.MAX_PERSONAL_WHITELIST_SIZE);
    }

    private static int setPersonalWhitelistEnabled(
            final CommandSourceStack source, final boolean enabled) throws CommandSyntaxException {
        final ServerPlayer player = source.getPlayerOrException();
        final boolean saved = VeinMinerPlayerSettings.setPersonalWhitelistEnabled(player, enabled);
        FEEDBACK.click(player);
        if (!saved) {
            return FEEDBACK.failure(
                    source, "Personal whitelist changed for this session but could not be saved.");
        }
        return FEEDBACK.success(source, "Personal whitelist is now %s.", false, onOff(enabled));
    }

    private static int addPersonalBlock(final CommandSourceStack source, final Block block)
            throws CommandSyntaxException {
        final ServerPlayer player = source.getPlayerOrException();
        final String blockId = BuiltInRegistries.BLOCK.getKey(block).toString();
        return switch (VeinMinerPlayerSettings.addPersonalBlock(player, block)) {
            case ADDED ->
                    FEEDBACK.success(
                            source,
                            "Added %s to your personal whitelist and enabled the filter.",
                            false,
                            blockId);
            case ADDED_NOT_SAVED ->
                    FEEDBACK.failure(
                            source,
                            "Added %s to your personal whitelist for this session but could not be saved.",
                            blockId);
            case ALREADY_PRESENT ->
                    FEEDBACK.failure(source, "%s is already in your personal whitelist.", blockId);
            case NOT_GLOBALLY_ALLOWED ->
                    FEEDBACK.failure(
                            source, "%s is not allowed by the server selection policy.", blockId);
            case LIMIT_REACHED ->
                    FEEDBACK.failure(
                            source,
                            "Personal whitelist limit reached (%d blocks).",
                            VeinMinerPlayerSettings.MAX_PERSONAL_WHITELIST_SIZE);
        };
    }

    private static int removePersonalBlock(final CommandSourceStack source, final Block block)
            throws CommandSyntaxException {
        final ServerPlayer player = source.getPlayerOrException();
        final String blockId = BuiltInRegistries.BLOCK.getKey(block).toString();
        return switch (VeinMinerPlayerSettings.removePersonalBlock(player, block)) {
            case REMOVED ->
                    FEEDBACK.success(
                            source, "Removed %s from your personal whitelist.", false, blockId);
            case REMOVED_NOT_SAVED ->
                    FEEDBACK.failure(
                            source,
                            "Removed %s from your personal whitelist for this session but could not be saved.",
                            blockId);
            case NOT_PRESENT ->
                    FEEDBACK.failure(source, "%s is not in your personal whitelist.", blockId);
        };
    }

    private static int clearPersonalWhitelist(final CommandSourceStack source)
            throws CommandSyntaxException {
        final ServerPlayer player = source.getPlayerOrException();
        if (!VeinMinerPlayerSettings.clearPersonalWhitelist(player)) {
            return FEEDBACK.failure(
                    source, "Personal whitelist cleared for this session but could not be saved.");
        }
        return FEEDBACK.success(
                source, "Personal whitelist cleared; the empty filter remains enabled.", false);
    }

    private static int listPersonalWhitelist(final CommandSourceStack source, final int page)
            throws CommandSyntaxException {
        final ServerPlayer player = source.getPlayerOrException();
        return listSelection(
                source,
                "Your personal whitelist",
                VeinMinerPlayerSettings.personalWhitelist(player),
                page);
    }

    private static int toggleGlobal(final CommandSourceStack source) {
        return setGlobal(source, !VeinMinerConfigManager.getConfig().enableVeinMining);
    }

    private static int setGlobal(final CommandSourceStack source, final boolean enabled) {
        return updateConfig(
                source,
                config -> config.enableVeinMining = enabled,
                "Server-wide Vein Miner is now " + onOff(enabled) + ".");
    }

    private static int setDefaultMode(
            final CommandSourceStack source, final EnumActivationMode mode) {
        return updateConfig(
                source,
                config -> config.defaultActivationMode = mode,
                "Default player activation mode set to " + mode.serializedName() + ".");
    }

    private static int setAdjacency(final CommandSourceStack source, final EnumAdjacencyMode mode) {
        return updateConfig(
                source,
                config -> config.adjacencyMode = mode,
                "Adjacency mode set to " + mode.serializedName() + ".");
    }

    private static int setLimit(
            final CommandSourceStack source,
            final VeinMinerConfig.EnumBlockCategory category,
            final int blocks) {
        return updateConfig(
                source,
                config -> {
                    switch (category) {
                        case ORE -> config.maxOreBlocks = blocks;
                        case TREE -> config.maxTreeBlocks = blocks;
                        case OTHER -> config.maxOtherBlocks = blocks;
                    }
                },
                category.name().toLowerCase() + " limit set to " + blocks + " blocks.");
    }

    private static int setDurabilityCost(final CommandSourceStack source, final int points) {
        return updateConfig(
                source,
                config -> config.durabilityCostPerBlock = points,
                "Durability cost set to " + points + " per additional block.");
    }

    private static int setMinimumDurability(final CommandSourceStack source, final int points) {
        return updateConfig(
                source,
                config -> config.minimumRemainingDurability = points,
                "Minimum preserved durability set to " + points + ".");
    }

    private static int setToolProtection(final CommandSourceStack source, final boolean enabled) {
        return updateConfig(
                source,
                config -> config.stopBeforeBreakingTool = enabled,
                "Tool-break protection is now " + onOff(enabled) + ".");
    }

    private static int setExhaustionCost(final CommandSourceStack source, final float amount) {
        return updateConfig(
                source,
                config -> config.exhaustionCostPerBlock = amount,
                "Exhaustion cost set to " + amount + " per additional block.");
    }

    private static int setBetterOres(final CommandSourceStack source, final boolean enabled) {
        return updateConfig(
                source,
                config -> config.betterOreVeinMining = enabled,
                "Cross-variant ore mining is now " + onOff(enabled) + ".");
    }

    private static int setBetterTrees(final CommandSourceStack source, final boolean enabled) {
        return updateConfig(
                source,
                config -> config.betterTreeVeinMining = enabled,
                "Tree-family mining is now " + onOff(enabled) + ".");
    }

    private static int setFastLeafDecay(final CommandSourceStack source, final boolean enabled) {
        return updateConfig(
                source,
                config -> config.fastLeafDecayEnabled = enabled,
                "Fast leaf decay is now " + onOff(enabled) + ".");
    }

    private static int setLeafDecayMultiplier(final CommandSourceStack source, final int amount) {
        return updateConfig(
                source,
                config -> config.leafDecaySpeedMultiplier = amount,
                "Fast leaf decay multiplier set to " + amount + "x.");
    }

    private static int addGlobalBlock(
            final CommandSourceStack source, final Block block, final boolean denied) {
        final Identifier id = BuiltInRegistries.BLOCK.getKey(block);
        final LinkedHashSet<String> selection = blockSelection(denied);
        final String value = id.toString();
        if (id == BuiltInRegistries.BLOCK.getDefaultKey() || selection.contains(value)) {
            return FEEDBACK.failure(source, "%s is already in that selection.", id);
        }
        if (selection.size() >= VeinMinerConfig.MAX_SELECTION_ENTRIES) {
            return FEEDBACK.failure(
                    source,
                    "That selection already contains the maximum of %d entries.",
                    VeinMinerConfig.MAX_SELECTION_ENTRIES);
        }
        selection.add(value);
        return saveSelectionChange(source, "%s %s.", denied ? "Denied" : "Allowed", id);
    }

    private static int removeGlobalBlock(
            final CommandSourceStack source, final Block block, final boolean denied) {
        final Identifier id = BuiltInRegistries.BLOCK.getKey(block);
        final LinkedHashSet<String> selection = blockSelection(denied);
        if (!selection.remove(id.toString())) {
            return FEEDBACK.failure(source, "%s is not in that selection.", id);
        }
        return saveSelectionChange(
                source,
                "Removed %s from the %s block selection.",
                id,
                denied ? "denied" : "allowed");
    }

    private static CompletableFuture<Suggestions> suggestBlockTags(
            final CommandContext<CommandSourceStack> context, final SuggestionsBuilder builder) {
        return SharedSuggestionProvider.suggestResource(
                context.getSource()
                        .registryAccess()
                        .lookupOrThrow(Registries.BLOCK)
                        .listTagIds()
                        .map(TagKey::location),
                builder);
    }

    private static CompletableFuture<Suggestions> suggestSelectedTags(
            final SuggestionsBuilder builder, final boolean denied) {
        return SharedSuggestionProvider.suggestResource(
                tagSelection(denied).stream().map(Identifier::tryParse).filter(Objects::nonNull),
                builder);
    }

    private static int addGlobalTag(
            final CommandSourceStack source, final Identifier tagId, final boolean denied) {
        final LinkedHashSet<String> selection = tagSelection(denied);
        final String value = tagId.toString();
        if (selection.contains(value)) {
            return FEEDBACK.failure(source, "%s is already in that tag selection.", tagId);
        }
        if (selection.size() >= VeinMinerConfig.MAX_SELECTION_ENTRIES) {
            return FEEDBACK.failure(
                    source,
                    "That tag selection already contains the maximum of %d entries.",
                    VeinMinerConfig.MAX_SELECTION_ENTRIES);
        }
        selection.add(value);
        return saveSelectionChange(
                source, "%s block tag #%s.", denied ? "Denied" : "Allowed", tagId);
    }

    private static int removeGlobalTag(
            final CommandSourceStack source, final Identifier tagId, final boolean denied) {
        final LinkedHashSet<String> selection = tagSelection(denied);
        if (!selection.remove(tagId.toString())) {
            return FEEDBACK.failure(source, "#%s is not in that tag selection.", tagId);
        }
        return saveSelectionChange(
                source,
                "Removed block tag #%s from the %s selection.",
                tagId,
                denied ? "denied" : "allowed");
    }

    private static int clearGlobalWhitelist(final CommandSourceStack source) {
        // Console and command blocks have no player to confirm with, so they clear straight away.
        if (!(source.getEntity() instanceof ServerPlayer player)) {
            VeinMinerConfigManager.getConfig().whitelist.clear();
            return saveSelectionChange(source, "Explicit allowed-block whitelist cleared.");
        }
        if (GLOBAL_WHITELIST_CLEAR.requestOrConfirm(
                        player.getUUID(), source.getServer().getTickCount())
                == ConfirmationWindow.Outcome.CONFIRMED) {
            VeinMinerConfigManager.getConfig().whitelist.clear();
            return saveSelectionChange(source, "Explicit allowed-block whitelist cleared.");
        }
        return FEEDBACK.neutral(
                source,
                "Run this command again within "
                        + GLOBAL_WHITELIST_CLEAR_SECONDS
                        + " seconds to clear the global explicit-block whitelist.");
    }

    private static int listSelection(
            final CommandSourceStack source,
            final String title,
            final List<String> entries,
            final int requestedPage) {
        if (entries.isEmpty()) {
            return FEEDBACK.neutral(source, title + " is empty.");
        }
        final int pageCount = (entries.size() + LIST_PAGE_SIZE - 1) / LIST_PAGE_SIZE;
        if (requestedPage > pageCount) {
            return FEEDBACK.failure(
                    source,
                    "Page %d does not exist; valid pages are 1-%d.",
                    requestedPage,
                    pageCount);
        }
        final int start = (requestedPage - 1) * LIST_PAGE_SIZE;
        final int end = Math.min(start + LIST_PAGE_SIZE, entries.size());
        FEEDBACK.neutral(
                source,
                "%s (%d entries, page %d/%d):",
                title,
                entries.size(),
                requestedPage,
                pageCount);
        for (int index = start; index < end; index++) {
            FEEDBACK.neutral(source, Component.literal(" - " + entries.get(index)));
        }
        return 1;
    }

    private static int updateConfig(
            final CommandSourceStack source,
            final Consumer<VeinMinerConfig> change,
            final String message) {
        change.accept(VeinMinerConfigManager.getConfig());
        if (!VeinMinerConfigManager.saveToDisk()) {
            return FEEDBACK.failure(
                    source, "Setting changed in memory but could not be saved. Check server logs.");
        }
        return FEEDBACK.success(source, message, true);
    }

    private static int saveSelectionChange(
            final CommandSourceStack source, final String message, final Object... arguments) {
        if (!VeinMinerConfigManager.saveToDisk()) {
            return FEEDBACK.failure(
                    source,
                    "Selection changed in memory but could not be saved. Check server logs.");
        }
        return FEEDBACK.success(source, message, true, arguments);
    }

    private static int reload(final CommandSourceStack source) {
        if (!VeinMinerConfigManager.reloadFromDisk()) {
            return FEEDBACK.failure(
                    source,
                    "Failed to reload config. Current in-memory settings were preserved; check server logs.");
        }
        return FEEDBACK.success(source, "Vein Miner config reloaded from disk.", true);
    }

    private static List<String> sorted(final LinkedHashSet<String> values) {
        return values.stream().sorted().toList();
    }

    private static String onOff(final boolean enabled) {
        return enabled ? "enabled" : "disabled";
    }
}
