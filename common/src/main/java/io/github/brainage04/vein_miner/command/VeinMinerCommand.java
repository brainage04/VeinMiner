package io.github.brainage04.vein_miner.command;

import static net.minecraft.commands.Commands.argument;
import static net.minecraft.commands.Commands.literal;

import com.mojang.brigadier.Command;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.ArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.builder.RequiredArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.suggestion.SuggestionProvider;
import io.github.brainage04.brainagelib.command.ConfigCommand;
import io.github.brainage04.brainagelib.confirmation.ConfirmationWindow;
import io.github.brainage04.brainagelib.feedback.AnswerRows;
import io.github.brainage04.brainagelib.feedback.AnswerRows.Cell;
import io.github.brainage04.brainagelib.feedback.AnswerRows.Link;
import io.github.brainage04.brainagelib.feedback.ModFeedback;
import io.github.brainage04.brainagelib.help.HelpPage;
import io.github.brainage04.brainagelib.platform.IServerPlatform;
import io.github.brainage04.vein_miner.VeinMiner;
import io.github.brainage04.vein_miner.config.EnumActivationMode;
import io.github.brainage04.vein_miner.config.EnumAdjacencyMode;
import io.github.brainage04.vein_miner.config.SettingNames;
import io.github.brainage04.vein_miner.config.VeinMinerConfig;
import io.github.brainage04.vein_miner.config.VeinMinerConfigManager;
import io.github.brainage04.vein_miner.player.VeinMinerPlayerSettings;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Supplier;
import net.minecraft.SharedConstants;
import net.minecraft.commands.CommandBuildContext;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.FloatArgument;
import net.minecraft.commands.arguments.IdentifierArgument;
import net.minecraft.commands.arguments.IntegerArgument;
import net.minecraft.commands.arguments.blocks.BlockStateArgument;
import net.minecraft.commands.suggestions.SuggestionContext;
import net.minecraft.commands.suggestions.SuggestionProviders;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.block.Block;

public final class VeinMinerCommand {
    private static final String NOT_SAVED =
            " It could not be saved, so it lasts for this session only.";
    private static final int LIST_PAGE_SIZE = 10;
    private static final ModFeedback FEEDBACK = ModFeedback.create(VeinMiner.MOD_NAME);
    private static final HelpPage HELP =
            HelpPage.create(FEEDBACK, "veinminer")
                    .command("/veinminer", "show your VeinMiner status")
                    .command(
                            "/veinminer <enable|disable|toggle>",
                            "turn it on or off",
                            "Only for you.")
                    .command(
                            "/veinminer mode <mode>",
                            "choose when vein mining starts",
                            "while_sneaking, while_not_sneaking, always or never")
                    .command(
                            "/veinminer whitelist <enable|disable>",
                            "use your own list",
                            "Vein mining then breaks only the blocks on your list.")
                    .command("/veinminer whitelist <add|remove> <block>", "change your list")
                    .command(
                            "/veinminer whitelist <list|clear>",
                            "show or empty your list",
                            "list [page]: ten blocks a page")
                    .operatorCommand("/veinminer config", "show the server settings");
    private static final int GLOBAL_WHITELIST_CLEAR_SECONDS = 10;
    private static final ConfirmationWindow<UUID> GLOBAL_WHITELIST_CLEAR =
            new ConfirmationWindow<>(
                    GLOBAL_WHITELIST_CLEAR_SECONDS * SharedConstants.TICKS_PER_SECOND,
                    ConfirmationWindow.EnumBoundary.EXCLUSIVE);

    private static final String CONFIG_COMMAND = "/veinminer config ";
    private static final String PER_ADDITIONAL_BLOCK = "per additional block";

    private VeinMinerCommand() {}

    public static void initialize(
            final CommandDispatcher<CommandSourceStack> dispatcher,
            final CommandBuildContext buildContext) {
        final Entry<Block> block =
                new Entry<>(
                        "block",
                        BlockStateArgument::block,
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
                        .then(configCommands(block, tag)));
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

    private static void requireAllowed(final CommandSourceStack source)
            throws CommandSyntaxException {
        if (!ConfigCommand.mayChangeSettings(source)) {
            throw CommandSyntaxException.BUILT_IN_EXCEPTIONS.dispatcherUnknownCommand().create();
        }
    }

    private static LiteralArgumentBuilder<CommandSourceStack> configCommands(
            final Entry<Block> block, final Entry<Identifier> tag) {
        return literal("config")
                .requires(IServerPlatform.get().settingsPermission())
                .executes(context -> showConfig(context.getSource()))
                .then(literal("status").executes(context -> showConfig(context.getSource())))
                .then(
                        booleanSetting(
                                "enabled",
                                "enabled",
                                config -> config.enableVeinMining,
                                (config, value) -> config.enableVeinMining = value))
                .then(literal("reload").executes(context -> reload(context.getSource())))
                .then(
                        enumSetting(
                                "default_mode",
                                "default_mode",
                                EnumActivationMode.values(),
                                EnumActivationMode::serializedName,
                                config -> config.defaultActivationMode,
                                (config, mode) -> config.defaultActivationMode = mode))
                .then(
                        enumSetting(
                                "adjacency",
                                "adjacency",
                                EnumAdjacencyMode.values(),
                                EnumAdjacencyMode::serializedName,
                                config -> config.adjacencyMode,
                                (config, mode) -> config.adjacencyMode = mode))
                .then(
                        literal("limit")
                                .executes(context -> showLimits(context.getSource()))
                                .then(
                                        literal("status")
                                                .executes(
                                                        context -> showLimits(context.getSource())))
                                .then(
                                        valueSetting(
                                                "ore",
                                                "blocks",
                                                IntegerArgument.integer(
                                                        1, VeinMinerConfig.MAX_BLOCKS_PER_VEIN),
                                                Integer.class,
                                                "limit_ore",
                                                VeinMinerCommand::blocks,
                                                config -> config.maxOreBlocks,
                                                (config, value) -> config.maxOreBlocks = value))
                                .then(
                                        valueSetting(
                                                "tree",
                                                "blocks",
                                                IntegerArgument.integer(
                                                        1, VeinMinerConfig.MAX_BLOCKS_PER_VEIN),
                                                Integer.class,
                                                "limit_tree",
                                                VeinMinerCommand::blocks,
                                                config -> config.maxTreeBlocks,
                                                (config, value) -> config.maxTreeBlocks = value))
                                .then(
                                        valueSetting(
                                                "other",
                                                "blocks",
                                                IntegerArgument.integer(
                                                        1, VeinMinerConfig.MAX_BLOCKS_PER_VEIN),
                                                Integer.class,
                                                "limit_other",
                                                VeinMinerCommand::blocks,
                                                config -> config.maxOtherBlocks,
                                                (config, value) -> config.maxOtherBlocks = value)))
                .then(
                        literal("durability")
                                .executes(context -> showCosts(context.getSource()))
                                .then(
                                        literal("status")
                                                .executes(
                                                        context -> showCosts(context.getSource())))
                                .then(
                                        valueSetting(
                                                "cost",
                                                "points",
                                                IntegerArgument.integer(
                                                        0, VeinMinerConfig.MAX_DURABILITY_COST),
                                                Integer.class,
                                                "durability_cost",
                                                value -> value + " " + PER_ADDITIONAL_BLOCK,
                                                config -> config.durabilityCostPerBlock,
                                                (config, value) ->
                                                        config.durabilityCostPerBlock = value))
                                .then(
                                        valueSetting(
                                                "minimum_remaining",
                                                "points",
                                                IntegerArgument.integer(
                                                        0, VeinMinerConfig.MAX_BLOCKS_PER_VEIN),
                                                Integer.class,
                                                "durability_minimum_remaining",
                                                String::valueOf,
                                                config -> config.minimumRemainingDurability,
                                                (config, value) ->
                                                        config.minimumRemainingDurability = value))
                                .then(
                                        booleanSetting(
                                                "protect_tool",
                                                "durability_protect_tool",
                                                config -> config.stopBeforeBreakingTool,
                                                (config, value) ->
                                                        config.stopBeforeBreakingTool = value)))
                .then(
                        valueSetting(
                                "exhaustion",
                                "amount",
                                FloatArgument.floatArg(0.0F, VeinMinerConfig.MAX_EXHAUSTION_COST),
                                Float.class,
                                "exhaustion",
                                value -> value + " " + PER_ADDITIONAL_BLOCK,
                                config -> config.exhaustionCostPerBlock,
                                (config, value) -> config.exhaustionCostPerBlock = value))
                .then(
                        booleanSetting(
                                "better_ores",
                                "better_ores",
                                config -> config.betterOreVeinMining,
                                (config, value) -> config.betterOreVeinMining = value))
                .then(
                        booleanSetting(
                                "better_trees",
                                "better_trees",
                                config -> config.betterTreeVeinMining,
                                (config, value) -> config.betterTreeVeinMining = value))
                .then(
                        booleanSetting(
                                        "fast_leaf_decay",
                                        "fast_leaf_decay",
                                        config -> config.fastLeafDecayEnabled,
                                        (config, value) -> config.fastLeafDecayEnabled = value)
                                .then(
                                        valueSetting(
                                                "multiplier",
                                                "amount",
                                                IntegerArgument.integer(
                                                        1,
                                                        VeinMinerConfig
                                                                .MAX_LEAF_DECAY_SPEED_MULTIPLIER),
                                                Integer.class,
                                                "fast_leaf_decay_multiplier",
                                                value -> value + "x",
                                                config -> config.leafDecaySpeedMultiplier,
                                                (config, value) ->
                                                        config.leafDecaySpeedMultiplier = value)))
                .then(
                        literal("selection")
                                .executes(context -> showSelection(context.getSource()))
                                .then(
                                        literal("status")
                                                .executes(
                                                        context ->
                                                                showSelection(context.getSource())))
                                .then(
                                        literal("blocks")
                                                .then(blockSelectionCommands("allow", block, false))
                                                .then(blockSelectionCommands("deny", block, true)))
                                .then(
                                        literal("tags")
                                                .then(tagSelectionCommands("allow", tag, false))
                                                .then(tagSelectionCommands("deny", tag, true))));
    }

    private static LiteralArgumentBuilder<CommandSourceStack> booleanSetting(
            final String name,
            final String key,
            final Function<VeinMinerConfig, Boolean> getter,
            final BiConsumer<VeinMinerConfig, Boolean> setter) {
        final Command<CommandSourceStack> status =
                context ->
                        show(
                                context.getSource(),
                                onOffCell(key, getter.apply(VeinMinerConfigManager.getConfig())));
        return literal(name)
                .executes(status)
                .then(literal("status").executes(status))
                .then(
                        literal("enable")
                                .executes(
                                        context ->
                                                setBoolean(context.getSource(), key, setter, true)))
                .then(
                        literal("disable")
                                .executes(
                                        context ->
                                                setBoolean(
                                                        context.getSource(), key, setter, false)))
                .then(
                        literal("toggle")
                                .executes(
                                        context ->
                                                setBoolean(
                                                        context.getSource(),
                                                        key,
                                                        setter,
                                                        !getter.apply(
                                                                VeinMinerConfigManager
                                                                        .getConfig()))));
    }

    private static int setBoolean(
            final CommandSourceStack source,
            final String key,
            final BiConsumer<VeinMinerConfig, Boolean> setter,
            final boolean enabled)
            throws CommandSyntaxException {
        return updateConfig(
                source,
                config -> setter.accept(config, enabled),
                AnswerRows.nowOnOff(SettingNames.setting(key), enabled));
    }

    private static <E extends Enum<E>> LiteralArgumentBuilder<CommandSourceStack> enumSetting(
            final String name,
            final String key,
            final E[] values,
            final Function<E, String> nameOf,
            final Function<VeinMinerConfig, E> getter,
            final BiConsumer<VeinMinerConfig, E> setter) {
        final Command<CommandSourceStack> status =
                context ->
                        show(
                                context.getSource(),
                                cell(
                                        key,
                                        SettingNames.value(
                                                nameOf.apply(
                                                        getter.apply(
                                                                VeinMinerConfigManager
                                                                        .getConfig())))));
        final LiteralArgumentBuilder<CommandSourceStack> node =
                literal(name).executes(status).then(literal("status").executes(status));
        for (final E value : values) {
            node.then(
                    literal(nameOf.apply(value))
                            .executes(
                                    context ->
                                            updateConfig(
                                                    context.getSource(),
                                                    config -> setter.accept(config, value),
                                                    SettingNames.setting(key)
                                                            .append(" is now ")
                                                            .append(
                                                                    SettingNames.value(
                                                                            nameOf.apply(value)))
                                                            .append("."))));
        }
        return node;
    }

    private static <T> LiteralArgumentBuilder<CommandSourceStack> valueSetting(
            final String name,
            final String argumentName,
            final ArgumentType<T> type,
            final Class<T> valueType,
            final String key,
            final Function<T, String> text,
            final Function<VeinMinerConfig, T> getter,
            final BiConsumer<VeinMinerConfig, T> setter) {
        final Command<CommandSourceStack> status =
                context ->
                        show(
                                context.getSource(),
                                cell(
                                        key,
                                        Component.literal(
                                                text.apply(
                                                        getter.apply(
                                                                VeinMinerConfigManager
                                                                        .getConfig())))));
        return literal(name)
                .executes(status)
                .then(literal("status").executes(status))
                .then(
                        argument(argumentName, type)
                                .executes(
                                        context -> {
                                            final T value =
                                                    context.getArgument(argumentName, valueType);
                                            return updateConfig(
                                                    context.getSource(),
                                                    config -> setter.accept(config, value),
                                                    SettingNames.setting(key)
                                                            .append(
                                                                    " is now "
                                                                            + text.apply(value)
                                                                            + "."));
                                        }));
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
                (source, page) -> {
                    requireAllowed(source);
                    return listSelection(
                            source,
                            denied ? "Denied blocks" : "Explicitly allowed blocks",
                            sorted(blockSelection(denied)),
                            VeinMinerCommand::labelOf,
                            page);
                });
    }

    private static LiteralArgumentBuilder<CommandSourceStack> tagSelectionCommands(
            final String name, final Entry<Identifier> tag, final boolean denied) {
        return listCommands(
                literal(name),
                tag,
                suggestBlockTags(),
                suggestSelectedTags(denied),
                (source, value) -> addGlobalTag(source, value, denied),
                (source, value) -> removeGlobalTag(source, value, denied),
                null,
                (source, page) -> {
                    requireAllowed(source);
                    return listSelection(
                            source,
                            denied ? "Denied block tags" : "Allowed block tags",
                            sorted(tagSelection(denied)),
                            Component::literal,
                            page);
                });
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
                                argument("page", IntegerArgument.integer(1))
                                        .executes(
                                                context ->
                                                        list.run(
                                                                context.getSource(),
                                                                IntegerArgument.getInteger(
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
            final RequiredArgumentBuilder<CommandSourceStack, ?> builder =
                    Commands.argument(this.name, this.type.get());
            if (suggestions != null) {
                builder.suggests(suggestions);
            }
            return builder.executes(
                    context ->
                            action.run(context.getSource(), this.reader.read(context, this.name)));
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
        final ServerPlayer player = source.getPlayer();
        if (player == null) {
            return showConfigStatus(source);
        }
        final boolean onServer = VeinMinerConfigManager.getConfig().enableVeinMining;
        final boolean own = VeinMinerPlayerSettings.isEnabled(player);
        final Cell veinMining =
                Cell.onOff(SettingNames.setting("enabled"), onServer && own)
                        .command("/veinminer toggle");
        final List<Link> links = new ArrayList<>();
        if (onServer) {
            links.add(
                    own
                            ? Link.run("Turn off", "/veinminer disable")
                            : Link.run("Turn on", "/veinminer enable"));
        } else {
            veinMining
                    .note("turned off on this server")
                    .hint("Your own setting is " + (own ? "On" : "Off"));
        }
        links.add(Link.suggest("Change mode", "/veinminer mode "));
        links.add(Link.suggest("Whitelist", "/veinminer whitelist "));
        if (ConfigCommand.mayChangeSettings(source)) {
            links.add(Link.run("Server settings", "/veinminer config"));
        }
        return FEEDBACK.rows(
                source,
                AnswerRows.create()
                        .row(veinMining)
                        .row(
                                Cell.of(
                                                SettingNames.setting("mode"),
                                                SettingNames.value(
                                                        VeinMinerPlayerSettings.activationMode(
                                                                        player)
                                                                .serializedName()))
                                        .command("/veinminer mode "))
                        .row(
                                personalWhitelist(player)
                                        .note(
                                                blocks(
                                                        VeinMinerPlayerSettings.personalWhitelist(
                                                                        player)
                                                                .size())))
                        .links(links));
    }

    private static Cell personalWhitelist(final ServerPlayer player) {
        return Cell.onOff(
                        SettingNames.setting("personal_whitelist"),
                        VeinMinerPlayerSettings.isPersonalWhitelistEnabled(player))
                .command("/veinminer whitelist ");
    }

    private static int showConfig(final CommandSourceStack source) throws CommandSyntaxException {
        requireAllowed(source);
        return showConfigStatus(source);
    }

    private static int showConfigStatus(final CommandSourceStack source) {
        final VeinMinerConfig config = VeinMinerConfigManager.getConfig();
        final AnswerRows rows =
                AnswerRows.create()
                        .row(onOffCell("enabled", config.enableVeinMining))
                        .row(
                                cell(
                                        "default_mode",
                                        SettingNames.value(
                                                config.defaultActivationMode.serializedName())))
                        .row(
                                cell(
                                        "adjacency",
                                        SettingNames.value(config.adjacencyMode.serializedName())));
        addLimits(rows, config);
        addCosts(rows, config);
        addSelection(rows, config);
        rows.row(onOffCell("better_ores", config.betterOreVeinMining))
                .row(onOffCell("better_trees", config.betterTreeVeinMining))
                .row(
                        onOffCell("fast_leaf_decay", config.fastLeafDecayEnabled)
                                .note(config.leafDecaySpeedMultiplier + "x"));
        return FEEDBACK.rows(source, rows);
    }

    private static int showLimits(final CommandSourceStack source) throws CommandSyntaxException {
        requireAllowed(source);
        final AnswerRows rows = AnswerRows.create();
        addLimits(rows, VeinMinerConfigManager.getConfig());
        return FEEDBACK.rows(source, rows);
    }

    private static void addLimits(final AnswerRows rows, final VeinMinerConfig config) {
        rows.row(
                cell("limit_ore", config.maxOreBlocks),
                cell("limit_tree", config.maxTreeBlocks),
                cell("limit_other", config.maxOtherBlocks));
    }

    private static int showCosts(final CommandSourceStack source) throws CommandSyntaxException {
        requireAllowed(source);
        final AnswerRows rows = AnswerRows.create();
        addCosts(rows, VeinMinerConfigManager.getConfig());
        return FEEDBACK.rows(source, rows);
    }

    private static void addCosts(final AnswerRows rows, final VeinMinerConfig config) {
        rows.row(
                        cell("durability_cost", config.durabilityCostPerBlock)
                                .hint(PER_ADDITIONAL_BLOCK),
                        cell("exhaustion", config.exhaustionCostPerBlock)
                                .hint(PER_ADDITIONAL_BLOCK))
                .row(
                        onOffCell("durability_protect_tool", config.stopBeforeBreakingTool)
                                .hint(
                                        SettingNames.setting("durability_minimum_remaining")
                                                .append(": " + config.minimumRemainingDurability))
                                .note(
                                        (config.stopBeforeBreakingTool ? "keeps " : "would keep ")
                                                + config.minimumRemainingDurability
                                                + " durability"));
    }

    private static int showSelection(final CommandSourceStack source)
            throws CommandSyntaxException {
        requireAllowed(source);
        final AnswerRows rows = AnswerRows.create();
        addSelection(rows, VeinMinerConfigManager.getConfig());
        return FEEDBACK.rows(source, rows);
    }

    private static void addSelection(final AnswerRows rows, final VeinMinerConfig config) {
        rows.row(
                selectionCell("Allowed", config.whitelist.size(), config.allowedTags.size()),
                selectionCell("Denied", config.deniedBlocks.size(), config.deniedTags.size()));
    }

    private static Cell selectionCell(final String name, final int blocks, final int tags) {
        final List<String> parts = new ArrayList<>();
        if (blocks > 0) {
            parts.add(blocks(blocks));
        }
        if (tags > 0) {
            parts.add(count(tags, "tag", "tags"));
        }
        return Cell.of(Component.literal(name), parts.isEmpty() ? "none" : String.join(", ", parts))
                .command(CONFIG_COMMAND + "selection ");
    }

    private static int show(final CommandSourceStack source, final Cell cell)
            throws CommandSyntaxException {
        requireAllowed(source);
        return FEEDBACK.rows(source, AnswerRows.create().row(cell));
    }

    private static Cell onOffCell(final String key, final boolean on) {
        return Cell.onOff(SettingNames.setting(key), on).command(configCommand(key));
    }

    private static Cell cell(final String key, final Component value) {
        return Cell.of(SettingNames.setting(key), value).command(configCommand(key));
    }

    private static Cell cell(final String key, final Object value) {
        return cell(key, Component.literal(value.toString()));
    }

    /** Settings of one group share the first word of their key, which is a command of its own. */
    private static String configCommand(final String key) {
        for (String group : List.of("limit", "durability")) {
            if (key.startsWith(group + "_")) {
                return CONFIG_COMMAND + group + " " + key.substring(group.length() + 1) + " ";
            }
        }
        return CONFIG_COMMAND + key.replace("_multiplier", " multiplier") + " ";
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
        final MutableComponent change =
                AnswerRows.nowOnOff(Component.literal("Your VeinMiner toggle"), enabled);
        return saved
                ? FEEDBACK.success(source, change, false)
                : FEEDBACK.failure(source, change.append(NOT_SAVED));
    }

    private static int setPersonalMode(
            final CommandSourceStack source, final EnumActivationMode mode)
            throws CommandSyntaxException {
        final ServerPlayer player = source.getPlayerOrException();
        final boolean saved = VeinMinerPlayerSettings.setActivationMode(player, mode);
        final MutableComponent change =
                Component.literal("Your activation mode is now ")
                        .append(SettingNames.value(mode.serializedName()))
                        .append(".");
        return saved
                ? FEEDBACK.success(source, change, false)
                : FEEDBACK.failure(source, change.append(NOT_SAVED));
    }

    private static int showPersonalWhitelistStatus(final CommandSourceStack source)
            throws CommandSyntaxException {
        final ServerPlayer player = source.getPlayerOrException();
        final boolean enabled = VeinMinerPlayerSettings.isPersonalWhitelistEnabled(player);
        return FEEDBACK.rows(
                source,
                AnswerRows.create()
                        .row(
                                personalWhitelist(player)
                                        .note(
                                                "%d/%d blocks"
                                                        .formatted(
                                                                VeinMinerPlayerSettings
                                                                        .personalWhitelist(player)
                                                                        .size(),
                                                                VeinMinerPlayerSettings
                                                                        .MAX_PERSONAL_WHITELIST_SIZE)))
                        .links(
                                List.of(
                                        enabled
                                                ? Link.run(
                                                        "Turn off", "/veinminer whitelist disable")
                                                : Link.run(
                                                        "Turn on", "/veinminer whitelist enable"),
                                        Link.suggest("Add", "/veinminer whitelist add "),
                                        Link.suggest("Remove", "/veinminer whitelist remove "),
                                        Link.run("List", "/veinminer whitelist list"),
                                        Link.suggest("Clear", "/veinminer whitelist clear"))));
    }

    private static int setPersonalWhitelistEnabled(
            final CommandSourceStack source, final boolean enabled) throws CommandSyntaxException {
        final ServerPlayer player = source.getPlayerOrException();
        final boolean saved = VeinMinerPlayerSettings.setPersonalWhitelistEnabled(player, enabled);
        final MutableComponent change =
                AnswerRows.nowOnOff(Component.literal("Personal Whitelist"), enabled);
        return saved
                ? FEEDBACK.success(source, change, false)
                : FEEDBACK.failure(source, change.append(NOT_SAVED));
    }

    private static int addPersonalBlock(final CommandSourceStack source, final Block block)
            throws CommandSyntaxException {
        final ServerPlayer player = source.getPlayerOrException();
        final MutableComponent name = label(block);
        return switch (VeinMinerPlayerSettings.addPersonalBlock(player, block)) {
            case ADDED ->
                    FEEDBACK.success(
                            source,
                            Component.literal("Added ")
                                    .append(name)
                                    .append(" to your personal whitelist and enabled the filter."),
                            false);
            case ADDED_NOT_SAVED ->
                    FEEDBACK.failure(
                            source,
                            Component.literal("Added ")
                                    .append(name)
                                    .append(
                                            " to your personal whitelist for this session but could not be saved."));
            case ALREADY_PRESENT ->
                    FEEDBACK.failure(
                            source, name.append(" is already in your personal whitelist."));
            case NOT_GLOBALLY_ALLOWED ->
                    FEEDBACK.failure(
                            source, name.append(" is not allowed by the server selection policy."));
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
        final MutableComponent name = label(block);
        return switch (VeinMinerPlayerSettings.removePersonalBlock(player, block)) {
            case REMOVED ->
                    FEEDBACK.success(
                            source,
                            Component.literal("Removed ")
                                    .append(name)
                                    .append(" from your personal whitelist."),
                            false);
            case REMOVED_NOT_SAVED ->
                    FEEDBACK.failure(
                            source,
                            Component.literal("Removed ")
                                    .append(name)
                                    .append(
                                            " from your personal whitelist for this session but could not be saved."));
            case NOT_PRESENT ->
                    FEEDBACK.failure(source, name.append(" is not in your personal whitelist."));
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
                VeinMinerCommand::labelOf,
                page);
    }

    private static int addGlobalBlock(
            final CommandSourceStack source, final Block block, final boolean denied)
            throws CommandSyntaxException {
        requireAllowed(source);
        final Identifier id = BuiltInRegistries.BLOCK.getKey(block);
        final LinkedHashSet<String> selection = blockSelection(denied);
        final String value = id.toString();
        if (id == BuiltInRegistries.BLOCK.getDefaultKey() || selection.contains(value)) {
            return FEEDBACK.failure(source, label(block).append(" is already in that selection."));
        }
        if (selection.size() >= VeinMinerConfig.MAX_SELECTION_ENTRIES) {
            return FEEDBACK.failure(
                    source,
                    "That selection already contains the maximum of %d entries.",
                    VeinMinerConfig.MAX_SELECTION_ENTRIES);
        }
        selection.add(value);
        return saveChange(
                source,
                Component.literal(denied ? "Denied " : "Allowed ")
                        .append(label(block))
                        .append("."));
    }

    private static int removeGlobalBlock(
            final CommandSourceStack source, final Block block, final boolean denied)
            throws CommandSyntaxException {
        requireAllowed(source);
        final Identifier id = BuiltInRegistries.BLOCK.getKey(block);
        final LinkedHashSet<String> selection = blockSelection(denied);
        if (!selection.remove(id.toString())) {
            return FEEDBACK.failure(source, label(block).append(" is not in that selection."));
        }
        return saveChange(
                source,
                Component.literal("Removed ")
                        .append(label(block))
                        .append(
                                " from the "
                                        + (denied ? "denied" : "allowed")
                                        + " block selection."));
    }

    private static SuggestionProvider<CommandSourceStack> suggestBlockTags() {
        return SuggestionProviders.serverOnly(
                (server, context, builder) ->
                        SuggestionContext.suggestResource(
                                server.registryAccess()
                                        .lookupOrThrow(Registries.BLOCK)
                                        .listTagIds()
                                        .map(TagKey::location),
                                builder));
    }

    private static SuggestionProvider<CommandSourceStack> suggestSelectedTags(
            final boolean denied) {
        return SuggestionProviders.serverOnly(
                (server, context, builder) ->
                        SuggestionContext.suggestResource(
                                tagSelection(denied).stream()
                                        .map(Identifier::tryParse)
                                        .filter(Objects::nonNull),
                                builder));
    }

    private static int addGlobalTag(
            final CommandSourceStack source, final Identifier tagId, final boolean denied)
            throws CommandSyntaxException {
        requireAllowed(source);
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
        return saveChange(
                source,
                Component.literal(
                        "%s block tag #%s.".formatted(denied ? "Denied" : "Allowed", tagId)));
    }

    private static int removeGlobalTag(
            final CommandSourceStack source, final Identifier tagId, final boolean denied)
            throws CommandSyntaxException {
        requireAllowed(source);
        final LinkedHashSet<String> selection = tagSelection(denied);
        if (!selection.remove(tagId.toString())) {
            return FEEDBACK.failure(source, "#%s is not in that tag selection.", tagId);
        }
        return saveChange(
                source,
                Component.literal(
                        "Removed block tag #%s from the %s selection."
                                .formatted(tagId, denied ? "denied" : "allowed")));
    }

    private static int clearGlobalWhitelist(final CommandSourceStack source)
            throws CommandSyntaxException {
        requireAllowed(source);
        if (!(source.getEntity() instanceof ServerPlayer player)) {
            VeinMinerConfigManager.getConfig().whitelist.clear();
            return saveChange(
                    source, Component.literal("Explicit allowed-block whitelist cleared."));
        }
        if (GLOBAL_WHITELIST_CLEAR.requestOrConfirm(
                        player.getUUID(), source.getServer().getTickCount())
                == ConfirmationWindow.EnumOutcome.CONFIRMED) {
            VeinMinerConfigManager.getConfig().whitelist.clear();
            return saveChange(
                    source, Component.literal("Explicit allowed-block whitelist cleared."));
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
            final Function<String, Component> label,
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
        final AnswerRows rows =
                AnswerRows.create()
                        .heading(
                                "%s (%s, page %d/%d):"
                                        .formatted(
                                                title,
                                                count(entries.size(), "entry", "entries"),
                                                requestedPage,
                                                pageCount));
        for (final String entry : entries.subList(start, end)) {
            rows.entry(label.apply(entry));
        }
        return FEEDBACK.rows(source, rows);
    }

    private static MutableComponent label(final Block block) {
        return AnswerRows.withId(block.getName(), BuiltInRegistries.BLOCK.getKey(block).toString());
    }

    private static Component labelOf(final String id) {
        return BuiltInRegistries.BLOCK
                .getOptional(Identifier.parse(id))
                .<Component>map(VeinMinerCommand::label)
                // The settings may list a block of a mod that is no longer installed.
                .orElseGet(() -> Component.literal(id));
    }

    private static int updateConfig(
            final CommandSourceStack source,
            final Consumer<VeinMinerConfig> change,
            final MutableComponent message)
            throws CommandSyntaxException {
        requireAllowed(source);
        change.accept(VeinMinerConfigManager.getConfig());
        return saveChange(source, message);
    }

    private static int saveChange(final CommandSourceStack source, final MutableComponent message) {
        if (!VeinMinerConfigManager.saveToDisk()) {
            return FEEDBACK.failure(
                    source, message.append(NOT_SAVED).append(" Check the server logs."));
        }
        return FEEDBACK.success(source, message, true);
    }

    private static int reload(final CommandSourceStack source) throws CommandSyntaxException {
        requireAllowed(source);
        final boolean configReloaded = VeinMinerConfigManager.reloadFromDisk();
        final boolean playersReloaded = VeinMinerPlayerSettings.reload();
        if (!configReloaded || !playersReloaded) {
            return FEEDBACK.failure(
                    source,
                    "Failed to reload %s. Check the server logs.",
                    failedFiles(configReloaded, playersReloaded));
        }
        return FEEDBACK.success(source, "VeinMiner config and player settings reloaded.", true);
    }

    private static String failedFiles(final boolean configReloaded, final boolean playersReloaded) {
        if (configReloaded) {
            return VeinMinerPlayerSettings.FILE_NAME;
        }
        return playersReloaded
                ? VeinMinerConfigManager.FILE_NAME
                : VeinMinerConfigManager.FILE_NAME + " and " + VeinMinerPlayerSettings.FILE_NAME;
    }

    private static List<String> sorted(final LinkedHashSet<String> values) {
        return values.stream().sorted().toList();
    }

    private static String blocks(final int count) {
        return count(count, "block", "blocks");
    }

    private static String count(final int count, final String one, final String many) {
        return count + " " + (count == 1 ? one : many);
    }
}
