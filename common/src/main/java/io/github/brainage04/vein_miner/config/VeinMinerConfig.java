package io.github.brainage04.vein_miner.config;

import io.github.brainage04.vein_miner.VeinMiner;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

public final class VeinMinerConfig {
    public static final int DEFAULT_MAX_ORE_BLOCKS = 128;
    public static final int DEFAULT_MAX_TREE_BLOCKS = 256;
    public static final int DEFAULT_MAX_OTHER_BLOCKS = 64;
    public static final int DEFAULT_LEAF_DECAY_SPEED_MULTIPLIER = 100;
    public static final int DEFAULT_MINIMUM_REMAINING_DURABILITY = 1;
    public static final int DEFAULT_DURABILITY_COST_PER_BLOCK = 1;
    public static final float DEFAULT_EXHAUSTION_COST_PER_BLOCK = 0.005F;
    public static final int MAX_BLOCKS_PER_VEIN = 4096;
    public static final int MAX_LEAF_DECAY_SPEED_MULTIPLIER = 1000;
    public static final int MAX_DURABILITY_COST = 64;
    public static final float MAX_EXHAUSTION_COST = 4.0F;
    public static final int MAX_SELECTION_ENTRIES = 4096;

    public static final TagKey<Block> ORE_CATEGORY_TAG = blockTag("ores");
    public static final TagKey<Block> TREE_CATEGORY_TAG = blockTag("trees");

    public boolean enableVeinMining = true;
    public EnumActivationMode defaultActivationMode = EnumActivationMode.WHILE_SNEAKING;
    public EnumAdjacencyMode adjacencyMode = EnumAdjacencyMode.FACES_EDGES_CORNERS;
    public int maxOreBlocks = DEFAULT_MAX_ORE_BLOCKS;
    public int maxTreeBlocks = DEFAULT_MAX_TREE_BLOCKS;
    public int maxOtherBlocks = DEFAULT_MAX_OTHER_BLOCKS;
    public boolean betterOreVeinMining = true;
    public boolean betterTreeVeinMining = true;
    public boolean stopBeforeBreakingTool = true;
    public int minimumRemainingDurability = DEFAULT_MINIMUM_REMAINING_DURABILITY;
    public int durabilityCostPerBlock = DEFAULT_DURABILITY_COST_PER_BLOCK;
    public float exhaustionCostPerBlock = DEFAULT_EXHAUSTION_COST_PER_BLOCK;
    public boolean fastLeafDecayEnabled = true;
    public int leafDecaySpeedMultiplier = DEFAULT_LEAF_DECAY_SPEED_MULTIPLIER;
    public LinkedHashSet<String> whitelist = new LinkedHashSet<>();
    public LinkedHashSet<String> allowedTags = defaultAllowedTags();
    public LinkedHashSet<String> deniedBlocks = new LinkedHashSet<>();
    public LinkedHashSet<String> deniedTags = new LinkedHashSet<>();

    public static VeinMinerConfig createDefault() {
        return new VeinMinerConfig();
    }

    public List<String> normalize() {
        final List<String> corrections = new ArrayList<>();
        this.maxOreBlocks =
                clamp(
                        "maxOreBlocks",
                        this.maxOreBlocks,
                        1,
                        MAX_BLOCKS_PER_VEIN,
                        DEFAULT_MAX_ORE_BLOCKS,
                        corrections);
        this.maxTreeBlocks =
                clamp(
                        "maxTreeBlocks",
                        this.maxTreeBlocks,
                        1,
                        MAX_BLOCKS_PER_VEIN,
                        DEFAULT_MAX_TREE_BLOCKS,
                        corrections);
        this.maxOtherBlocks =
                clamp(
                        "maxOtherBlocks",
                        this.maxOtherBlocks,
                        1,
                        MAX_BLOCKS_PER_VEIN,
                        DEFAULT_MAX_OTHER_BLOCKS,
                        corrections);
        this.leafDecaySpeedMultiplier =
                clamp(
                        "leafDecaySpeedMultiplier",
                        this.leafDecaySpeedMultiplier,
                        1,
                        MAX_LEAF_DECAY_SPEED_MULTIPLIER,
                        DEFAULT_LEAF_DECAY_SPEED_MULTIPLIER,
                        corrections);
        this.durabilityCostPerBlock =
                clamp(
                        "durabilityCostPerBlock",
                        this.durabilityCostPerBlock,
                        0,
                        MAX_DURABILITY_COST,
                        DEFAULT_DURABILITY_COST_PER_BLOCK,
                        corrections);
        this.minimumRemainingDurability =
                clamp(
                        "minimumRemainingDurability",
                        this.minimumRemainingDurability,
                        0,
                        MAX_BLOCKS_PER_VEIN,
                        DEFAULT_MINIMUM_REMAINING_DURABILITY,
                        corrections);
        if (!Float.isFinite(this.exhaustionCostPerBlock)
                || this.exhaustionCostPerBlock < 0.0F
                || this.exhaustionCostPerBlock > MAX_EXHAUSTION_COST) {
            corrections.add(
                    "exhaustionCostPerBlock reset to "
                            + DEFAULT_EXHAUSTION_COST_PER_BLOCK
                            + " (allowed range: 0.0-"
                            + MAX_EXHAUSTION_COST
                            + ")");
            this.exhaustionCostPerBlock = DEFAULT_EXHAUSTION_COST_PER_BLOCK;
        }
        if (this.defaultActivationMode == null) {
            this.defaultActivationMode = EnumActivationMode.WHILE_SNEAKING;
            corrections.add("defaultActivationMode reset to while_sneaking");
        }
        if (this.adjacencyMode == null) {
            this.adjacencyMode = EnumAdjacencyMode.FACES_EDGES_CORNERS;
            corrections.add("adjacencyMode reset to faces_edges_corners");
        }
        if (this.allowedTags == null) {
            this.allowedTags = defaultAllowedTags();
            corrections.add("allowedTags reset to defaults");
        }

        this.whitelist = normalizeIdentifiers("whitelist", this.whitelist, corrections);
        this.allowedTags = normalizeIdentifiers("allowedTags", this.allowedTags, corrections);
        this.deniedBlocks = normalizeIdentifiers("deniedBlocks", this.deniedBlocks, corrections);
        this.deniedTags = normalizeIdentifiers("deniedTags", this.deniedTags, corrections);
        return List.copyOf(corrections);
    }

    public boolean isBlockWhitelisted(final BlockState state) {
        return this.selection().allows(state);
    }

    /** The block and tag selection with its tag ids parsed, for checking many blocks at once. */
    public Selection selection() {
        return new Selection(
                this.whitelist,
                this.deniedBlocks,
                parseTags(this.allowedTags),
                parseTags(this.deniedTags));
    }

    public EnumBlockCategory category(final BlockState state) {
        if (state.is(ORE_CATEGORY_TAG)) {
            return EnumBlockCategory.ORE;
        }
        if (state.is(TREE_CATEGORY_TAG)) {
            return EnumBlockCategory.TREE;
        }
        return EnumBlockCategory.OTHER;
    }

    public int maxBlocks(final EnumBlockCategory category) {
        return switch (category) {
            case ORE -> this.maxOreBlocks;
            case TREE -> this.maxTreeBlocks;
            case OTHER -> this.maxOtherBlocks;
        };
    }

    public static TagKey<Block> parseBlockTag(final String id) {
        final Identifier identifier = Identifier.tryParse(id);
        return identifier == null ? null : TagKey.create(Registries.BLOCK, identifier);
    }

    public enum EnumBlockCategory {
        ORE,
        TREE,
        OTHER
    }

    public record Selection(
            Set<String> allowedBlocks,
            Set<String> deniedBlocks,
            List<TagKey<Block>> allowedTags,
            List<TagKey<Block>> deniedTags) {
        public boolean allows(final BlockState state) {
            if (matchesId(state, this.deniedBlocks) || matchesAnyTag(state, this.deniedTags)) {
                return false;
            }
            return matchesId(state, this.allowedBlocks) || matchesAnyTag(state, this.allowedTags);
        }
    }

    private static boolean matchesId(final BlockState state, final Set<String> ids) {
        final Identifier blockId = BuiltInRegistries.BLOCK.getKey(state.getBlock());
        return blockId != BuiltInRegistries.BLOCK.getDefaultKey()
                && ids.contains(blockId.toString());
    }

    private static boolean matchesAnyTag(final BlockState state, final List<TagKey<Block>> tags) {
        for (TagKey<Block> tag : tags) {
            if (state.is(tag)) {
                return true;
            }
        }
        return false;
    }

    private static List<TagKey<Block>> parseTags(final Set<String> tagIds) {
        final List<TagKey<Block>> tags = new ArrayList<>(tagIds.size());
        for (String tagId : tagIds) {
            final TagKey<Block> tag = parseBlockTag(tagId);
            if (tag != null) {
                tags.add(tag);
            }
        }
        return tags;
    }

    private static LinkedHashSet<String> defaultAllowedTags() {
        final LinkedHashSet<String> defaults = new LinkedHashSet<>();
        defaults.add(ORE_CATEGORY_TAG.location().toString());
        defaults.add(TREE_CATEGORY_TAG.location().toString());
        return defaults;
    }

    private static TagKey<Block> blockTag(final String path) {
        return TagKey.create(
                Registries.BLOCK, Identifier.fromNamespaceAndPath(VeinMiner.MOD_ID, path));
    }

    private static int clamp(
            final String name,
            final int value,
            final int minimum,
            final int maximum,
            final int defaultValue,
            final List<String> corrections) {
        if (value >= minimum && value <= maximum) {
            return value;
        }
        corrections.add(
                name
                        + " reset to "
                        + defaultValue
                        + " (allowed range: "
                        + minimum
                        + "-"
                        + maximum
                        + ")");
        return defaultValue;
    }

    private static LinkedHashSet<String> normalizeIdentifiers(
            final String name, final LinkedHashSet<String> values, final List<String> corrections) {
        final LinkedHashSet<String> normalized = new LinkedHashSet<>();
        if (values != null) {
            for (String value : values) {
                final Identifier identifier = value == null ? null : Identifier.tryParse(value);
                if (identifier == null) {
                    corrections.add("Removed invalid identifier from " + name + ": " + value);
                } else if (normalized.size() < MAX_SELECTION_ENTRIES) {
                    normalized.add(identifier.toString());
                }
            }
            if (values.size() > MAX_SELECTION_ENTRIES) {
                corrections.add(name + " truncated to " + MAX_SELECTION_ENTRIES + " entries");
            }
        }
        return normalized;
    }
}
