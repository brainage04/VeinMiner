package io.github.brainage04.vein_miner;

import io.github.brainage04.vein_miner.gametest.VeinMinerBehaviourGameTests;
import io.github.brainage04.vein_miner.gametest.VeinMinerCommandGameTests;
import io.github.brainage04.vein_miner.gametest.VeinMinerMiningGameTests;
import io.github.brainage04.vein_miner.gametest.VeinMinerPolicyGameTests;
import io.github.brainage04.vein_miner.leaf.VeinMinerLeafGameTests;
import java.util.function.Consumer;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.Identifier;
import net.minecraftforge.eventbus.api.listener.SubscribeEvent;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.registries.RegisterEvent;

@Mod.EventBusSubscriber(modid = VeinMiner.MOD_ID, bus = Mod.EventBusSubscriber.Bus.MOD)
public final class VeinMinerForgeGameTest {
    private VeinMinerForgeGameTest() {}

    @SubscribeEvent
    public static void registerTestFunctions(final RegisterEvent event) {
        register(
                event,
                "item_without_mining_wear_stays_undamaged",
                VeinMinerPolicyGameTests::itemWithoutMiningWearStaysUndamaged);
        register(
                event,
                "block_another_mod_makes_unharvestable_is_not_mined",
                VeinMinerForgePolicyGameTests::blockAnotherModMakesUnharvestableIsNotMined);
        register(
                event,
                "origin_still_present_mines_no_vein",
                VeinMinerPolicyGameTests::originStillPresentMinesNoVein);
        register(
                event,
                "bare_hand_logs_and_explicitly_allowed_leaves_vein_mine",
                VeinMinerPolicyGameTests::bareHandLogsAndExplicitlyAllowedLeavesVeinMine);
        register(
                event,
                "blocks_of_one_allowed_tag_break_together",
                VeinMinerPolicyGameTests::blocksOfOneAllowedTagBreakTogether);
        register(
                event,
                "changed_mid_vein_block_skips_only_that_branch",
                helper ->
                        VeinMinerPolicyGameTests.changedMidVeinBlockSkipsOnlyThatBranch(
                                helper, VeinMinerBreakInterference.AT_HIGHEST_PRIORITY));
        register(
                event,
                "tool_breaking_mid_vein_stops_additional_blocks",
                helper ->
                        VeinMinerPolicyGameTests.toolBreakingMidVeinStopsAdditionalBlocks(
                                helper, VeinMinerBreakInterference.AT_HIGHEST_PRIORITY));
        register(
                event,
                "listener_breaks_do_not_start_veins_or_inherit_costs",
                helper ->
                        VeinMinerPolicyGameTests.listenerBreaksDoNotStartVeinsOrInheritCosts(
                                helper, VeinMinerBreakInterference.AT_HIGHEST_PRIORITY));
        register(
                event,
                "policy_changes_stop_queued_breaks",
                helper ->
                        VeinMinerPolicyGameTests.policyChangesStopQueuedBreaks(
                                helper, VeinMinerBreakInterference.AT_HIGHEST_PRIORITY));
        register(
                event,
                "bare_hand_vein_stops_on_tool_change",
                helper ->
                        VeinMinerPolicyGameTests.bareHandVeinStopsOnToolChange(
                                helper, VeinMinerBreakInterference.AT_HIGHEST_PRIORITY));
        register(
                event,
                "allowed_tag_cannot_mine_bedrock_in_survival",
                VeinMinerPolicyGameTests::allowedTagCannotMineBedrockInSurvival);
        register(
                event,
                "creative_does_not_spend_durability_or_drop_loot",
                VeinMinerPolicyGameTests::creativeDoesNotSpendDurabilityOrDropLoot);
        register(
                event,
                "queued_decay_honours_disable_and_shutdown",
                VeinMinerLeafGameTests::queuedDecayHonoursDisableAndShutdown);
        register(
                event,
                "queued_decay_honours_random_tick_rule_and_leaf_state",
                VeinMinerLeafGameTests::queuedDecayHonoursRandomTickRuleAndLeafState);
        register(
                event,
                "unreadable_player_settings_are_not_overwritten",
                VeinMinerBehaviourGameTests::unreadablePlayerSettingsAreNotOverwritten);
        register(
                event,
                "player_settings_from_previous_version_load",
                VeinMinerBehaviourGameTests::playerSettingsFromPreviousVersionLoad);
        register(
                event,
                "global_clear_confirmation_does_not_survive_shutdown",
                VeinMinerBehaviourGameTests::globalClearConfirmationDoesNotSurviveShutdown);
        register(
                event,
                "activation_and_toggles_control_connected_mining",
                VeinMinerBehaviourGameTests::activationAndTogglesControlConnectedMining);
        register(
                event,
                "personal_commands_persist_and_cannot_override_server_denials",
                VeinMinerBehaviourGameTests::personalCommandsPersistAndCannotOverrideServerDenials);
        register(
                event,
                "config_commands_persist_settings_and_reject_invalid_limits",
                VeinMinerBehaviourGameTests::configCommandsPersistSettingsAndRejectInvalidLimits);
        register(
                event,
                "connected_ore_vein_drops_respect_telekinesis_compatibility",
                helper ->
                        VeinMinerMiningGameTests
                                .connectedOreVeinDropsRespectTelekinesisCompatibility(
                                        helper, telekinesisLoaded()));
        register(
                event,
                "equivalent_ore_block_types_form_one_vein",
                helper ->
                        VeinMinerMiningGameTests.equivalentOreBlockTypesFormOneVein(
                                helper, telekinesisLoaded()));
        register(
                event,
                "face_adjacency_leaves_diagonal_ore_intact",
                VeinMinerPolicyGameTests::faceAdjacencyLeavesDiagonalOreIntact);
        register(
                event,
                "refused_origin_at_highest_priority_mines_no_vein",
                VeinMinerForgePolicyGameTests::refusedOriginAtHighestPriorityMinesNoVein);
        register(
                event,
                "refused_origin_at_lowest_priority_mines_no_vein",
                VeinMinerForgePolicyGameTests::refusedOriginAtLowestPriorityMinesNoVein);
        register(
                event,
                "released_pre_cancelled_break_mines_the_vein",
                VeinMinerForgePolicyGameTests::releasedPreCancelledBreakMinesTheVein);
        register(
                event,
                "category_limit_caps_connected_ore_count",
                VeinMinerPolicyGameTests::categoryLimitCapsConnectedOreCount);
        register(
                event,
                "blocks_beyond_the_world_border_are_not_mined",
                VeinMinerPolicyGameTests::blocksBeyondTheWorldBorderAreNotMined);
        register(
                event,
                "border_moved_during_the_vein_stops_the_vein_there",
                helper ->
                        VeinMinerPolicyGameTests.borderMovedDuringTheVeinStopsTheVeinThere(
                                helper, VeinMinerBreakInterference.AT_HIGHEST_PRIORITY));
        register(
                event,
                "refused_extra_block_stays_while_the_rest_is_mined",
                helper ->
                        VeinMinerPolicyGameTests.refusedExtraBlockStaysWhileTheRestIsMined(
                                helper, VeinMinerBreakInterference.AT_HIGHEST_PRIORITY));
        register(
                event,
                "vein_search_leaves_unloaded_chunks_unloaded",
                VeinMinerPolicyGameTests::veinSearchLeavesUnloadedChunksUnloaded);
        register(
                event,
                "additional_blocks_use_configured_costs_and_award_mining_stats",
                VeinMinerPolicyGameTests::additionalBlocksUseConfiguredCostsAndAwardMiningStats);
        register(
                event,
                "tool_protection_stops_before_last_durability_point",
                VeinMinerPolicyGameTests::toolProtectionStopsBeforeLastDurabilityPoint);
        register(
                event,
                "better_tree_mining_connects_stripped_wood_family",
                VeinMinerPolicyGameTests::betterTreeMiningConnectsStrippedWoodFamily);
        register(
                event,
                "better_ore_mining_connects_raw_ore_blocks",
                VeinMinerPolicyGameTests::betterOreMiningConnectsRawOreBlocks);
        register(
                event,
                "block_messages_show_names_and_ids",
                VeinMinerCommandGameTests::blockMessagesShowNamesAndIds);
        register(
                event,
                "every_command_answers_in_the_shared_style",
                VeinMinerCommandGameTests::everyCommandAnswersInTheSharedStyle);
        register(
                event,
                "the_status_offers_only_what_the_player_may_use",
                VeinMinerCommandGameTests::theStatusOffersOnlyWhatThePlayerMayUse);
        register(
                event,
                "selection_tag_commands_accept_namespaced_ids",
                VeinMinerCommandGameTests::selectionTagCommandsAcceptNamespacedIds);
        register(
                event,
                "deny_tag_overrides_allowed_block",
                VeinMinerPolicyGameTests::denyTagOverridesAllowedBlock);
        register(
                event,
                "personal_whitelist_further_narrows_server_selection",
                VeinMinerPolicyGameTests::personalWhitelistFurtherNarrowsServerSelection);
        register(
                event,
                "fast_leaf_decay_has_an_independent_master_switch",
                VeinMinerPolicyGameTests::fastLeafDecayHasAnIndependentMasterSwitch);
        register(
                event,
                "player_toggle_is_persisted_in_config_storage",
                VeinMinerPolicyGameTests::playerToggleIsPersistedInConfigStorage);
        register(
                event,
                "combined_server_help_includes_vein_miner",
                VeinMinerPolicyGameTests::combinedServerHelpIncludesVeinMiner);
    }

    private static boolean telekinesisLoaded() {
        return ModList.isLoaded("telekinesis");
    }

    private static void register(
            final RegisterEvent event, final String path, final Consumer<GameTestHelper> function) {
        event.register(
                BuiltInRegistries.TEST_FUNCTION.key(),
                Identifier.fromNamespaceAndPath(VeinMiner.MOD_ID, path),
                () -> function);
    }
}
