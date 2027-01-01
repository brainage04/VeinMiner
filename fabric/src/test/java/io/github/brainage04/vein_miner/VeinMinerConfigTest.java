package io.github.brainage04.vein_miner;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.brainage04.vein_miner.config.EnumActivationMode;
import io.github.brainage04.vein_miner.config.EnumAdjacencyMode;
import io.github.brainage04.vein_miner.config.VeinMinerConfig;
import java.util.LinkedHashSet;
import java.util.List;
import org.junit.jupiter.api.Test;

class VeinMinerConfigTest {
    @Test
    void invalidValuesAreResetToSafeDefaults() {
        final VeinMinerConfig config = VeinMinerConfig.createDefault();
        config.maxOreBlocks = VeinMinerConfig.MAX_BLOCKS_PER_VEIN + 1;
        config.maxTreeBlocks = 0;
        config.maxOtherBlocks = -1;
        config.leafDecaySpeedMultiplier = Integer.MAX_VALUE;
        config.durabilityCostPerBlock = -1;
        config.minimumRemainingDurability = -1;
        config.exhaustionCostPerBlock = Float.NaN;
        config.defaultActivationMode = null;
        config.adjacencyMode = null;
        config.allowedTags = null;
        config.whitelist = new LinkedHashSet<>(List.of("minecraft:diamond_ore", "not valid"));

        final List<String> corrections = config.normalize();

        assertFalse(corrections.isEmpty());
        assertEquals(VeinMinerConfig.DEFAULT_MAX_ORE_BLOCKS, config.maxOreBlocks);
        assertEquals(VeinMinerConfig.DEFAULT_MAX_TREE_BLOCKS, config.maxTreeBlocks);
        assertEquals(VeinMinerConfig.DEFAULT_MAX_OTHER_BLOCKS, config.maxOtherBlocks);
        assertEquals(
                VeinMinerConfig.DEFAULT_LEAF_DECAY_SPEED_MULTIPLIER,
                config.leafDecaySpeedMultiplier);
        assertEquals(1, config.durabilityCostPerBlock);
        assertEquals(1, config.minimumRemainingDurability);
        assertEquals(0.005F, config.exhaustionCostPerBlock);
        assertEquals(EnumActivationMode.WHILE_SNEAKING, config.defaultActivationMode);
        assertEquals(EnumAdjacencyMode.FACES_EDGES_CORNERS, config.adjacencyMode);
        assertEquals(
                List.of("vein_miner:ores", "vein_miner:trees"),
                config.allowedTags.stream().toList());
        assertEquals(List.of("minecraft:diamond_ore"), config.whitelist.stream().toList());
    }

    @Test
    void adjacencyModesHaveDistinctNeighborhoods() {
        assertTrue(EnumAdjacencyMode.FACES.includes(1, 0, 0));
        assertFalse(EnumAdjacencyMode.FACES.includes(1, 1, 0));
        assertTrue(EnumAdjacencyMode.FACES_EDGES.includes(1, 1, 0));
        assertFalse(EnumAdjacencyMode.FACES_EDGES.includes(1, 1, 1));
        assertTrue(EnumAdjacencyMode.FACES_EDGES_CORNERS.includes(1, 1, 1));
    }
}
