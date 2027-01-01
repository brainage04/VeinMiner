package io.github.brainage04.vein_miner.config;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class VeinMinerConfigManagerTest {
    private static final Set<String> KEYS =
            Set.of(
                    "enabled",
                    "default_mode",
                    "adjacency",
                    "limit_ore",
                    "limit_tree",
                    "limit_other",
                    "durability_cost",
                    "durability_minimum_remaining",
                    "durability_protect_tool",
                    "exhaustion",
                    "better_ores",
                    "better_trees",
                    "fast_leaf_decay",
                    "fast_leaf_decay_multiplier",
                    "selection_blocks_allow",
                    "selection_blocks_deny",
                    "selection_tags_allow",
                    "selection_tags_deny");

    @TempDir Path directory;

    @Test
    void defaultFileUsesOneKeyPerCommandSetting() throws IOException {
        VeinMinerConfigManager.initialize(this.directory);

        final JsonObject saved =
                JsonParser.parseString(Files.readString(this.directory.resolve("vein_miner.json")))
                        .getAsJsonObject();
        assertEquals(KEYS, saved.keySet());
    }

    @Test
    void everyKeyIsReadFromTheFile() throws IOException {
        final JsonObject document = new JsonObject();
        document.addProperty("enabled", false);
        document.addProperty("default_mode", "always");
        document.addProperty("adjacency", "faces");
        document.addProperty("limit_ore", 11);
        document.addProperty("limit_tree", 12);
        document.addProperty("limit_other", 13);
        document.addProperty("durability_cost", 2);
        document.addProperty("durability_minimum_remaining", 3);
        document.addProperty("durability_protect_tool", false);
        document.addProperty("exhaustion", 0.5F);
        document.addProperty("better_ores", false);
        document.addProperty("better_trees", false);
        document.addProperty("fast_leaf_decay", false);
        document.addProperty("fast_leaf_decay_multiplier", 7);
        document.add("selection_blocks_allow", array("minecraft:diamond_ore"));
        document.add("selection_blocks_deny", array("minecraft:stone"));
        document.add("selection_tags_allow", array("minecraft:logs"));
        document.add("selection_tags_deny", array("minecraft:planks"));
        assertEquals(KEYS, document.keySet());
        Files.writeString(this.directory.resolve("vein_miner.json"), document.toString());

        VeinMinerConfigManager.initialize(this.directory);

        final VeinMinerConfig config = VeinMinerConfigManager.getConfig();
        assertFalse(config.enableVeinMining);
        assertEquals(EnumActivationMode.ALWAYS, config.defaultActivationMode);
        assertEquals(EnumAdjacencyMode.FACES, config.adjacencyMode);
        assertEquals(11, config.maxOreBlocks);
        assertEquals(12, config.maxTreeBlocks);
        assertEquals(13, config.maxOtherBlocks);
        assertEquals(2, config.durabilityCostPerBlock);
        assertEquals(3, config.minimumRemainingDurability);
        assertFalse(config.stopBeforeBreakingTool);
        assertEquals(0.5F, config.exhaustionCostPerBlock);
        assertFalse(config.betterOreVeinMining);
        assertFalse(config.betterTreeVeinMining);
        assertFalse(config.fastLeafDecayEnabled);
        assertEquals(7, config.leafDecaySpeedMultiplier);
        assertEquals(List.of("minecraft:diamond_ore"), List.copyOf(config.whitelist));
        assertEquals(List.of("minecraft:stone"), List.copyOf(config.deniedBlocks));
        assertEquals(List.of("minecraft:logs"), List.copyOf(config.allowedTags));
        assertEquals(List.of("minecraft:planks"), List.copyOf(config.deniedTags));
    }

    private static JsonArray array(final String... values) {
        final JsonArray array = new JsonArray();
        for (final String value : values) {
            array.add(value);
        }
        return array;
    }

    @Test
    void savedConfigLoadsAndSavesWithALineBreak() throws IOException {
        final VeinMinerConfig written = VeinMinerConfig.createDefault();
        written.maxOreBlocks = 17;
        final String previous =
                new GsonBuilder()
                        .setPrettyPrinting()
                        .disableHtmlEscaping()
                        .create()
                        .toJson(written);
        final Path path = this.directory.resolve("vein_miner.json");
        Files.writeString(path, previous);

        VeinMinerConfigManager.initialize(this.directory);
        assertEquals(17, VeinMinerConfigManager.getConfig().maxOreBlocks);
        assertTrue(VeinMinerConfigManager.saveToDisk());
        assertEquals(previous + "\n", Files.readString(path));
    }

    @Test
    void configWithAllowedTagsKeepsThem() throws IOException {
        final Path path = this.directory.resolve("vein_miner.json");
        Files.writeString(
                path,
                "{\"selection_blocks_allow\":[\"minecraft:diamond_ore\"],\"selection_tags_allow\":[\"minecraft:logs\"]}");

        VeinMinerConfigManager.initialize(this.directory);
        assertEquals(
                List.of("minecraft:logs"),
                List.copyOf(VeinMinerConfigManager.getConfig().allowedTags));
    }

    @Test
    void missingKeysKeepTheirDefaults() throws IOException {
        final Path path = this.directory.resolve("vein_miner.json");
        Files.writeString(path, "{\"selection_blocks_allow\":[\"minecraft:diamond_ore\"]}");

        VeinMinerConfigManager.initialize(this.directory);
        assertEquals(
                List.copyOf(VeinMinerConfig.createDefault().allowedTags),
                List.copyOf(VeinMinerConfigManager.getConfig().allowedTags));
        assertEquals(
                VeinMinerConfig.DEFAULT_MAX_ORE_BLOCKS,
                VeinMinerConfigManager.getConfig().maxOreBlocks);
    }

    @Test
    void unknownKeysFailTheLoadAndLeaveTheFileUntouched() throws IOException {
        final Path path = this.directory.resolve("vein_miner.json");
        final String oldFormat = "{\"enableVeinMining\": false}";
        Files.writeString(path, oldFormat);

        VeinMinerConfigManager.initialize(this.directory);
        assertFalse(VeinMinerConfigManager.reloadFromDisk());
        assertFalse(VeinMinerConfigManager.saveToDisk());
        assertEquals(oldFormat, Files.readString(path));
    }

    @Test
    void theFailedLoadNamesTheUnknownKeys() {
        final JsonParseException refused =
                assertThrows(
                        JsonParseException.class,
                        () ->
                                VeinMinerConfigManager.GSON.fromJson(
                                        "{\"limit_ore\": 9, \"ores\": 1, \"logs\": 2}",
                                        VeinMinerConfig.class));

        assertEquals("Unknown keys: logs, ores", refused.getMessage());
    }

    @Test
    void aNumberTooLargeForItsSettingIsCorrected() throws IOException {
        Files.writeString(this.directory.resolve("vein_miner.json"), "{\"exhaustion\": 1e40}");

        VeinMinerConfigManager.initialize(this.directory);

        assertTrue(VeinMinerConfigManager.reloadFromDisk());
        assertEquals(
                VeinMinerConfig.DEFAULT_EXHAUSTION_COST_PER_BLOCK,
                VeinMinerConfigManager.getConfig().exhaustionCostPerBlock);
    }

    @Test
    void reloadWithAnUnknownKeyKeepsTheValuesInEffect() throws IOException {
        final Path path = this.directory.resolve("vein_miner.json");
        Files.writeString(path, "{\"limit_ore\": 9, \"enabled\": false}");
        VeinMinerConfigManager.initialize(this.directory);

        final String mixed = "{\"limit_ore\": 21, \"enableVeinMining\": true}";
        Files.writeString(path, mixed);
        assertFalse(VeinMinerConfigManager.reloadFromDisk());
        assertEquals(9, VeinMinerConfigManager.getConfig().maxOreBlocks);
        assertFalse(VeinMinerConfigManager.getConfig().enableVeinMining);
        assertFalse(VeinMinerConfigManager.saveToDisk());
        assertEquals(mixed, Files.readString(path));
    }

    @Test
    void configThatFailedToLoadIsNotOverwrittenUntilAReloadSucceeds() throws IOException {
        final Path path = this.directory.resolve("vein_miner.json");
        Files.writeString(path, "{\"limit_ore\": ");

        VeinMinerConfigManager.initialize(this.directory);
        VeinMinerConfigManager.getConfig().maxOreBlocks = 5;
        assertFalse(VeinMinerConfigManager.saveToDisk());
        assertEquals("{\"limit_ore\": ", Files.readString(path));

        Files.writeString(path, "{\"limit_ore\": 9}");
        assertTrue(VeinMinerConfigManager.reloadFromDisk());
        assertEquals(9, VeinMinerConfigManager.getConfig().maxOreBlocks);
        assertTrue(VeinMinerConfigManager.saveToDisk());
    }

    @Test
    void reloadOfAnUnreadableFileKeepsTheValuesInEffect() throws IOException {
        final Path path = this.directory.resolve("vein_miner.json");
        Files.writeString(path, "{\"limit_ore\": 9}");
        VeinMinerConfigManager.initialize(this.directory);

        final String broken = "{\"limit_ore\": ";
        Files.writeString(path, broken);
        assertFalse(VeinMinerConfigManager.reloadFromDisk());
        assertEquals(9, VeinMinerConfigManager.getConfig().maxOreBlocks);
        assertFalse(VeinMinerConfigManager.saveToDisk());
        assertEquals(broken, Files.readString(path));
    }

    @Test
    void reloadAfterDeletingTheFileRestoresDefaultsAndRecreatesIt() throws IOException {
        final Path path = this.directory.resolve("vein_miner.json");

        VeinMinerConfigManager.initialize(this.directory);
        assertTrue(Files.exists(path), "A missing config must be created with the defaults");
        VeinMinerConfigManager.getConfig().maxOreBlocks = 5;
        assertTrue(VeinMinerConfigManager.saveToDisk());

        Files.delete(path);
        assertTrue(VeinMinerConfigManager.reloadFromDisk());
        assertEquals(
                VeinMinerConfig.DEFAULT_MAX_ORE_BLOCKS,
                VeinMinerConfigManager.getConfig().maxOreBlocks);
        assertTrue(Files.exists(path), "A reload must recreate a deleted config");
    }

    @Test
    void denyListLongerThanTheCommandLimitIsKept() throws IOException {
        final Path path = this.directory.resolve("vein_miner.json");
        final JsonArray denied = new JsonArray();
        for (int index = 0; index < VeinMinerConfig.MAX_SELECTION_ENTRIES; index++) {
            denied.add("minecraft:block_" + index);
        }
        denied.add("minecraft:diamond_ore");
        final JsonObject document = new JsonObject();
        document.add("selection_blocks_deny", denied);
        Files.writeString(path, document.toString());

        VeinMinerConfigManager.initialize(this.directory);

        assertTrue(
                VeinMinerConfigManager.getConfig().deniedBlocks.contains("minecraft:diamond_ore"));
        assertEquals(document.toString(), Files.readString(path));
    }
}
