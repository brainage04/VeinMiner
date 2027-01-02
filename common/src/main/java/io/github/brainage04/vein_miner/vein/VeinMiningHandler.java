package io.github.brainage04.vein_miner.vein;

import io.github.brainage04.vein_miner.VeinMiner;
import io.github.brainage04.vein_miner.config.VeinMinerConfig;
import io.github.brainage04.vein_miner.config.VeinMinerConfig.EnumBlockCategory;
import io.github.brainage04.vein_miner.config.VeinMinerConfigManager;
import io.github.brainage04.vein_miner.player.VeinMinerPlayerSettings;
import it.unimi.dsi.fastutil.longs.LongArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.BooleanSupplier;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerChunkCache;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

public final class VeinMiningHandler {
    private static final String CONVENTION_TAG_NAMESPACE = "c";
    private static final String CONVENTION_ORE_TAG_PREFIX = "ores/";
    private static final String CONVENTION_RAW_STORAGE_TAG_PREFIX = "storage_blocks/raw_";
    private static final ThreadLocal<BreakFrame> BREAK = new ThreadLocal<>();

    // Only a top-level destroyBlock can start a vein. A listener may itself destroy
    // blocks during either the origin or an extra break. Those calls must neither
    // replace the pending origin nor inherit the extra block's costs.
    private static final class BreakFrame {
        final boolean origin;
        final @Nullable MiningContext costs;
        @Nullable MiningContext nextCosts;
        @Nullable PendingVein pending;
        @Nullable ItemStack miningTool;

        BreakFrame(@Nullable final BreakFrame parent) {
            this.origin = parent == null;
            this.costs = parent == null ? null : parent.nextCosts;
        }
    }

    private VeinMiningHandler() {}

    public static boolean duringBlockBreak(
            final ServerPlayer player, final BlockPos pos, final BooleanSupplier destroy) {
        final BreakFrame parent = BREAK.get();
        final BreakFrame frame = new BreakFrame(parent);
        BREAK.set(frame);
        try {
            final boolean destroyed = destroy.getAsBoolean();
            final PendingVein pending = frame.pending;
            if (destroyed
                    && pending != null
                    && pending.player == player
                    && pending.originPos.equals(pos)
                    && player.level() == pending.level
                    // NeoForge can report success even if onDestroyedByPlayer kept the block.
                    && !pending.level.getBlockState(pos).is(pending.originState.getBlock())) {
                mineConnectedBlocks(pending, frame);
            }
            return destroyed;
        } finally {
            if (parent == null) {
                BREAK.remove();
            } else {
                BREAK.set(parent);
            }
        }
    }

    public static boolean isMiningAdditionalBlock() {
        final BreakFrame frame = BREAK.get();
        return frame != null && frame.costs != null;
    }

    public static void mineWithConfiguredWear(final ItemStack tool, final Runnable mineBlock) {
        final BreakFrame frame = BREAK.get();
        if (frame == null || frame.costs == null) {
            mineBlock.run();
            return;
        }
        final ItemStack previous = frame.miningTool;
        frame.miningTool = tool;
        try {
            mineBlock.run();
        } finally {
            frame.miningTool = previous;
        }
    }

    public static int toolWear(final ItemStack tool, final int amount) {
        final BreakFrame frame = BREAK.get();
        return frame == null || frame.costs == null || tool != frame.miningTool || amount <= 0
                ? amount
                : frame.costs.durabilityCost;
    }

    public static float additionalBlockExhaustionCost() {
        final BreakFrame frame = BREAK.get();
        return frame == null || frame.costs == null ? 0.0F : frame.costs.exhaustionCost;
    }

    public static boolean beforeBlockBreak(
            final Level world,
            final Player player,
            final BlockPos pos,
            final BlockState state,
            @Nullable final net.minecraft.world.level.block.entity.BlockEntity blockEntity) {
        final BreakFrame frame = BREAK.get();
        if (frame == null
                || !frame.origin
                || !(world instanceof ServerLevel level)
                || !(player instanceof ServerPlayer serverPlayer)) {
            return true;
        }

        final VeinMinerConfig config = VeinMinerConfigManager.getConfig();
        if (!config.enableVeinMining
                || !VeinMinerPlayerSettings.shouldActivate(serverPlayer)
                || !config.isBlockWhitelisted(state)
                || !VeinMinerPlayerSettings.allowsBlock(serverPlayer, state)
                || !VeinMiner.platform().canHarvest(serverPlayer, level, pos, state)) {
            return true;
        }

        final ItemStack held = serverPlayer.getMainHandItem();
        frame.pending =
                new PendingVein(
                        level, serverPlayer, pos.immutable(), state, held.isEmpty() ? null : held);
        return true;
    }

    private static boolean canMine(
            final ServerPlayer player,
            final ServerLevel level,
            final BlockPos pos,
            final BlockState state) {
        // destroyBlock is also callable directly, without the normal mining-time
        // check. An allowed tag must not turn an unbreakable block into loot.
        return (player.getAbilities().instabuild || state.getDestroySpeed(level, pos) >= 0)
                && VeinMiner.platform().canHarvest(player, level, pos, state);
    }

    private static void mineConnectedBlocks(final PendingVein pending, final BreakFrame frame) {
        final VeinMinerConfig config = VeinMinerConfigManager.getConfig();
        if (!config.enableVeinMining
                || !pending.player.mayInteract(pending.level, pending.originPos)
                || !config.isBlockWhitelisted(pending.originState)
                || !VeinMinerPlayerSettings.allowsBlock(pending.player, pending.originState)) {
            return;
        }
        final VeinMinerConfig.Selection selection = config.selection();
        final EnumBlockCategory category = config.category(pending.originState);
        final int maxBlocks =
                Math.min(config.maxBlocks(category), VeinMinerConfig.MAX_BLOCKS_PER_VEIN);
        if (maxBlocks <= 1) {
            return;
        }

        final ServerLevel level = pending.level;
        final ServerChunkCache chunkSource = level.getChunkSource();
        final Set<String> originOreFamilies =
                category == EnumBlockCategory.ORE && config.betterOreVeinMining
                        ? conventionOreFamilies(pending.originState)
                        : Set.of();
        final List<TagKey<Block>> originTags =
                category == EnumBlockCategory.OTHER
                        ? selection.allowedTags().stream().filter(pending.originState::is).toList()
                        : List.of();
        final VeinSearch.ILoadedChunks chunks =
                (chunkX, chunkZ) -> chunkSource.getChunkNow(chunkX, chunkZ) != null;
        final LongArrayList connected =
                VeinSearch.connectedBlocks(
                        pending.originPos,
                        maxBlocks,
                        config.adjacencyMode,
                        // getChunkNow returns a chunk only when it is present at FULL and its
                        // ticket still allows FULL (ServerChunkCache.java:175-203,
                        // GenerationChunkHolder.java:260-262), so a chunk with a ticket that is
                        // still loading or generating does not count.
                        chunks,
                        neighborPos -> {
                            if (!pending.player.mayInteract(level, neighborPos)) {
                                return false;
                            }
                            final BlockState neighborState = level.getBlockState(neighborPos);
                            return selection.allows(neighborState)
                                    && VeinMinerPlayerSettings.allowsBlock(
                                            pending.player, neighborState)
                                    && isEquivalentTarget(
                                            pending.originState,
                                            neighborState,
                                            category,
                                            config,
                                            originOreFamilies,
                                            originTags)
                                    && canMine(pending.player, level, neighborPos, neighborState);
                        });

        final MiningContext context =
                new MiningContext(config.durabilityCostPerBlock, config.exhaustionCostPerBlock);
        for (long packedPos : connected) {
            // Listeners on earlier breaks may move the player, change policy,
            // revoke a chunk ticket, switch tools, or move the world border.
            final ServerPlayer player = pending.player;
            if (player.level() != level
                    || !player.isAlive()
                    || player.isSpectator()
                    || VeinMinerConfigManager.getConfig() != config
                    || !config.enableVeinMining
                    || config.durabilityCostPerBlock != context.durabilityCost
                    || config.exhaustionCostPerBlock != context.exhaustionCost
                    || !VeinMinerPlayerSettings.shouldActivate(player)) {
                break;
            }
            final ItemStack tool = player.getMainHandItem();
            if (pending.tool == null ? !tool.isEmpty() : tool != pending.tool || tool.isEmpty()) {
                break;
            }
            if (!player.getAbilities().instabuild && !canAffordAdditionalBlock(tool, config)) {
                break;
            }
            final BlockPos targetPos = BlockPos.of(packedPos);
            if (!player.mayInteract(level, targetPos)
                    || !VeinSearch.isAreaLoaded(chunks, targetPos)) {
                continue;
            }
            final BlockState targetState = level.getBlockState(targetPos);
            if (!config.isBlockWhitelisted(targetState)
                    || !VeinMinerPlayerSettings.allowsBlock(player, targetState)
                    || !isEquivalentTarget(
                            pending.originState,
                            targetState,
                            category,
                            config,
                            originOreFamilies,
                            originTags)
                    || !canMine(player, level, targetPos, targetState)) {
                continue;
            }

            frame.nextCosts = context;
            try {
                player.gameMode.destroyBlock(targetPos);
            } finally {
                frame.nextCosts = null;
            }
        }
    }

    private static boolean canAffordAdditionalBlock(
            final ItemStack tool, final VeinMinerConfig config) {
        if (!config.stopBeforeBreakingTool
                || !tool.isDamageableItem()
                || !tool.has(DataComponents.TOOL)
                || config.durabilityCostPerBlock == 0) {
            return true;
        }
        final int remainingDurability = tool.getMaxDamage() - tool.getDamageValue();
        return remainingDurability - config.durabilityCostPerBlock
                >= config.minimumRemainingDurability;
    }

    private static boolean isEquivalentTarget(
            final BlockState origin,
            final BlockState candidate,
            final EnumBlockCategory category,
            final VeinMinerConfig config,
            final Set<String> originOreFamilies,
            final List<TagKey<Block>> originTags) {
        if (config.category(candidate) != category) {
            return false;
        }
        if (origin.getBlock() == candidate.getBlock()) {
            return true;
        }
        return switch (category) {
            case ORE ->
                    config.betterOreVeinMining
                            && sameOreFamily(origin, candidate, originOreFamilies);
            case TREE -> config.betterTreeVeinMining && sameWoodFamily(origin, candidate);
            case OTHER -> originTags.stream().anyMatch(candidate::is);
        };
    }

    private static boolean sameOreFamily(
            final BlockState first, final BlockState second, final Set<String> firstOreFamilies) {
        if (sharesConventionOreFamily(firstOreFamilies, second)) {
            return true;
        }
        final Identifier firstId = blockId(first);
        final Identifier secondId = blockId(second);
        return firstId.getNamespace().equals(secondId.getNamespace())
                && stripPrefix(firstId.getPath(), "deepslate_")
                        .equals(stripPrefix(secondId.getPath(), "deepslate_"));
    }

    private static boolean sharesConventionOreFamily(
            final Set<String> firstFamilies, final BlockState second) {
        if (firstFamilies.isEmpty()) {
            return false;
        }
        return second.tags()
                .map(tag -> oreFamilyFromTag(tag.location()))
                .anyMatch(family -> family != null && firstFamilies.contains(family));
    }

    private static Set<String> conventionOreFamilies(final BlockState state) {
        final Set<String> families = new HashSet<>();
        state.tags()
                .forEach(
                        tag -> {
                            final String family = oreFamilyFromTag(tag.location());
                            if (family != null) {
                                families.add(family);
                            }
                        });
        return families;
    }

    static @Nullable String oreFamilyFromTag(final Identifier tagId) {
        if (!CONVENTION_TAG_NAMESPACE.equals(tagId.getNamespace())) {
            return null;
        }
        final String path = tagId.getPath();
        final String family;
        if (path.startsWith(CONVENTION_ORE_TAG_PREFIX)) {
            family = path.substring(CONVENTION_ORE_TAG_PREFIX.length());
        } else if (path.startsWith(CONVENTION_RAW_STORAGE_TAG_PREFIX)) {
            family = path.substring(CONVENTION_RAW_STORAGE_TAG_PREFIX.length());
        } else {
            return null;
        }
        return family.isEmpty() || family.indexOf('/') >= 0 ? null : family;
    }

    private static boolean sameWoodFamily(final BlockState first, final BlockState second) {
        final Identifier firstId = blockId(first);
        final Identifier secondId = blockId(second);
        return firstId.getNamespace().equals(secondId.getNamespace())
                && woodFamily(firstId.getPath()).equals(woodFamily(secondId.getPath()));
    }

    private static String woodFamily(final String path) {
        final String normalized = stripPrefix(path, "stripped_");
        for (String suffix : new String[] {"_log", "_wood", "_stem", "_hyphae"}) {
            if (normalized.endsWith(suffix)) {
                return normalized.substring(0, normalized.length() - suffix.length());
            }
        }
        return normalized;
    }

    private static String stripPrefix(final String value, final String prefix) {
        return value.startsWith(prefix) ? value.substring(prefix.length()) : value;
    }

    private static Identifier blockId(final BlockState state) {
        return BuiltInRegistries.BLOCK.getKey(state.getBlock());
    }

    private record PendingVein(
            ServerLevel level,
            ServerPlayer player,
            BlockPos originPos,
            BlockState originState,
            @Nullable ItemStack tool) {}

    private record MiningContext(int durabilityCost, float exhaustionCost) {}
}
