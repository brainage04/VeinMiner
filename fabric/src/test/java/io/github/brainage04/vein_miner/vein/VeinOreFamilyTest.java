package io.github.brainage04.vein_miner.vein;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import net.minecraft.resources.Identifier;
import org.junit.jupiter.api.Test;

class VeinOreFamilyTest {
    @Test
    void conventionOreAndRawStorageTagsShareTheSameFamily() {
        assertEquals(
                "iron",
                VeinMiningHandler.oreFamilyFromTag(
                        Identifier.fromNamespaceAndPath("c", "ores/iron")));
        assertEquals(
                "iron",
                VeinMiningHandler.oreFamilyFromTag(
                        Identifier.fromNamespaceAndPath("c", "storage_blocks/raw_iron")));
        assertEquals(
                "copper",
                VeinMiningHandler.oreFamilyFromTag(
                        Identifier.fromNamespaceAndPath("c", "ores/copper")));
        assertEquals(
                "copper",
                VeinMiningHandler.oreFamilyFromTag(
                        Identifier.fromNamespaceAndPath("c", "storage_blocks/raw_copper")));
    }

    @Test
    void unrelatedTagsReturnNoOreFamily() {
        assertNull(
                VeinMiningHandler.oreFamilyFromTag(Identifier.fromNamespaceAndPath("c", "ores")));
        assertNull(
                VeinMiningHandler.oreFamilyFromTag(
                        Identifier.fromNamespaceAndPath("c", "storage_blocks/iron")));
        assertNull(
                VeinMiningHandler.oreFamilyFromTag(
                        Identifier.fromNamespaceAndPath("c", "storage_blocks/raw_")));
        assertNull(
                VeinMiningHandler.oreFamilyFromTag(
                        Identifier.fromNamespaceAndPath("c", "ores/iron/extra")));
        assertNull(
                VeinMiningHandler.oreFamilyFromTag(
                        Identifier.fromNamespaceAndPath("minecraft", "iron_ores")));
    }
}
