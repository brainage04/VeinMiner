package io.github.brainage04.vein_miner;

import io.github.brainage04.vein_miner.gametest.VeinMinerBehaviourGameTests;
import io.github.brainage04.vein_miner.gametest.VeinMinerCommandGameTests;
import io.github.brainage04.vein_miner.gametest.VeinMinerPolicyGameTests;
import io.github.brainage04.vein_miner.leaf.VeinMinerLeafGameTests;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;

public class VeinMinerPolicyGameTest {
    @GameTest
    public void queuedDecayHonoursDisableAndShutdown(final GameTestHelper context) {
        VeinMinerLeafGameTests.queuedDecayHonoursDisableAndShutdown(context);
    }

    @GameTest
    public void queuedDecayHonoursRandomTickRuleAndLeafState(final GameTestHelper context) {
        VeinMinerLeafGameTests.queuedDecayHonoursRandomTickRuleAndLeafState(context);
    }

    @GameTest
    public void unreadablePlayerSettingsAreNotOverwritten(final GameTestHelper context) {
        VeinMinerBehaviourGameTests.unreadablePlayerSettingsAreNotOverwritten(context);
    }

    @GameTest
    public void playerSettingsFromPreviousVersionLoad(final GameTestHelper context) {
        VeinMinerBehaviourGameTests.playerSettingsFromPreviousVersionLoad(context);
    }

    @GameTest
    public void globalClearConfirmationDoesNotSurviveShutdown(final GameTestHelper context) {
        VeinMinerBehaviourGameTests.globalClearConfirmationDoesNotSurviveShutdown(context);
    }

    @GameTest
    public void activationAndTogglesControlConnectedMining(final GameTestHelper context) {
        VeinMinerBehaviourGameTests.activationAndTogglesControlConnectedMining(context);
    }

    @GameTest
    public void personalCommandsPersistAndCannotOverrideServerDenials(
            final GameTestHelper context) {
        VeinMinerBehaviourGameTests.personalCommandsPersistAndCannotOverrideServerDenials(context);
    }

    @GameTest
    public void configCommandsPersistSettingsAndRejectInvalidLimits(final GameTestHelper context) {
        VeinMinerBehaviourGameTests.configCommandsPersistSettingsAndRejectInvalidLimits(context);
    }

    @GameTest
    public void faceAdjacencyLeavesDiagonalOreIntact(final GameTestHelper context) {
        VeinMinerPolicyGameTests.faceAdjacencyLeavesDiagonalOreIntact(context);
    }

    @GameTest
    public void categoryLimitCapsConnectedOreCount(final GameTestHelper context) {
        VeinMinerPolicyGameTests.categoryLimitCapsConnectedOreCount(context);
    }

    @GameTest
    public void blocksBeyondTheWorldBorderAreNotMined(final GameTestHelper context) {
        VeinMinerPolicyGameTests.blocksBeyondTheWorldBorderAreNotMined(context);
    }

    @GameTest
    public void borderMovedDuringTheVeinStopsTheVeinThere(final GameTestHelper context) {
        VeinMinerPolicyGameTests.borderMovedDuringTheVeinStopsTheVeinThere(
                context, VeinMinerFabricBreakInterference.INSTANCE);
    }

    @GameTest
    public void refusedExtraBlockStaysWhileTheRestIsMined(final GameTestHelper context) {
        VeinMinerPolicyGameTests.refusedExtraBlockStaysWhileTheRestIsMined(
                context, VeinMinerFabricBreakInterference.INSTANCE);
    }

    @GameTest
    public void veinSearchLeavesUnloadedChunksUnloaded(final GameTestHelper context) {
        VeinMinerPolicyGameTests.veinSearchLeavesUnloadedChunksUnloaded(context);
    }

    @GameTest
    public void additionalBlocksUseConfiguredCostsAndAwardMiningStats(
            final GameTestHelper context) {
        VeinMinerPolicyGameTests.additionalBlocksUseConfiguredCostsAndAwardMiningStats(context);
    }

    @GameTest
    public void toolProtectionStopsBeforeLastDurabilityPoint(final GameTestHelper context) {
        VeinMinerPolicyGameTests.toolProtectionStopsBeforeLastDurabilityPoint(context);
    }

    @GameTest
    public void betterTreeMiningConnectsStrippedWoodFamily(final GameTestHelper context) {
        VeinMinerPolicyGameTests.betterTreeMiningConnectsStrippedWoodFamily(context);
    }

    @GameTest
    public void betterOreMiningConnectsRawOreBlocks(final GameTestHelper context) {
        VeinMinerPolicyGameTests.betterOreMiningConnectsRawOreBlocks(context);
    }

    @GameTest
    public void selectionTagCommandsAcceptNamespacedIds(final GameTestHelper context) {
        VeinMinerCommandGameTests.selectionTagCommandsAcceptNamespacedIds(context);
    }

    @GameTest
    public void denyTagOverridesAllowedBlock(final GameTestHelper context) {
        VeinMinerPolicyGameTests.denyTagOverridesAllowedBlock(context);
    }

    @GameTest
    public void personalWhitelistFurtherNarrowsServerSelection(final GameTestHelper context) {
        VeinMinerPolicyGameTests.personalWhitelistFurtherNarrowsServerSelection(context);
    }

    @GameTest
    public void fastLeafDecayHasAnIndependentMasterSwitch(final GameTestHelper context) {
        VeinMinerPolicyGameTests.fastLeafDecayHasAnIndependentMasterSwitch(context);
    }

    @GameTest
    public void playerToggleIsPersistedInConfigStorage(final GameTestHelper context) {
        VeinMinerPolicyGameTests.playerToggleIsPersistedInConfigStorage(context);
    }

    @GameTest
    public void combinedServerHelpIncludesVeinMiner(final GameTestHelper context) {
        VeinMinerPolicyGameTests.combinedServerHelpIncludesVeinMiner(context);
    }
}
