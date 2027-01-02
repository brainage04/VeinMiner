package io.github.brainage04.vein_miner;

import static io.github.brainage04.vein_miner.gametest.VeinMinerTestFixtures.ORIGIN;
import static io.github.brainage04.vein_miner.gametest.VeinMinerTestFixtures.configureOreMining;
import static io.github.brainage04.vein_miner.gametest.VeinMinerTestFixtures.createPlayer;
import static io.github.brainage04.vein_miner.gametest.VeinMinerTestFixtures.resetPlayer;

import io.github.brainage04.brainagelib.gametest.GameTestPlayer;
import io.github.brainage04.vein_miner.config.VeinMinerConfig;
import io.github.brainage04.vein_miner.config.VeinMinerConfigManager;
import io.github.brainage04.vein_miner.gametest.VeinMinerTestFixtures.ConfigSnapshot;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.Tool;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.listener.EventListener;
import net.minecraftforge.eventbus.api.listener.Priority;

/** Another mod refusing or releasing the break through Forge's BlockEvent.BreakEvent. */
public final class VeinMinerForgePolicyGameTests {
    private VeinMinerForgePolicyGameTests() {}

    public static void refusedOriginAtHighestPriorityMinesNoVein(final GameTestHelper context) {
        refusedOriginMinesNoVein(context, Priority.HIGHEST);
    }

    public static void refusedOriginAtLowestPriorityMinesNoVein(final GameTestHelper context) {
        refusedOriginMinesNoVein(context, Priority.LOWEST);
    }

    public static void releasedPreCancelledBreakMinesTheVein(final GameTestHelper context) {
        final VeinMinerConfig config = VeinMinerConfigManager.getConfig();
        final ConfigSnapshot snapshot = new ConfigSnapshot(config);
        final ServerPlayer player = createPlayer(context, GameType.CREATIVE, creativeOnlyTool());
        try {
            configureOreMining(config, 2);
            context.setBlock(ORIGIN, Blocks.DIAMOND_ORE);
            context.setBlock(ORIGIN.east(), Blocks.DIAMOND_ORE);
            VeinMinerBreakInterference.releaseCanceled();

            context.assertTrue(
                    player.gameMode.destroyBlock(context.absolutePos(ORIGIN)),
                    "Another mod's release must let the break through.");
            context.assertBlockNotPresent(Blocks.DIAMOND_ORE, ORIGIN);
            context.assertBlockNotPresent(Blocks.DIAMOND_ORE, ORIGIN.east());
        } finally {
            VeinMinerBreakInterference.stop();
            snapshot.restore(config);
            resetPlayer(player);
        }
        context.succeed();
    }

    public static void blockAnotherModMakesUnharvestableIsNotMined(final GameTestHelper context) {
        final VeinMinerConfig config = VeinMinerConfigManager.getConfig();
        final ConfigSnapshot snapshot = new ConfigSnapshot(config);
        final ServerPlayer player = createPlayer(context, Items.DIAMOND_PICKAXE);
        final EventListener denial =
                PlayerEvent.HarvestCheck.BUS.addListener(
                        event -> {
                            if (event.getTargetBlock().is(Blocks.DEEPSLATE_DIAMOND_ORE)) {
                                event.setCanHarvest(false);
                            }
                        });
        try {
            configureOreMining(config, 3);
            context.setBlock(ORIGIN, Blocks.DIAMOND_ORE);
            context.setBlock(ORIGIN.east(), Blocks.DEEPSLATE_DIAMOND_ORE);
            context.setBlock(ORIGIN.west(), Blocks.DIAMOND_ORE);

            context.assertTrue(
                    player.gameMode.destroyBlock(context.absolutePos(ORIGIN)),
                    "The origin itself is harvestable.");
            context.assertBlockPresent(Blocks.DEEPSLATE_DIAMOND_ORE, ORIGIN.east());
            context.assertBlockNotPresent(Blocks.DIAMOND_ORE, ORIGIN.west());
        } finally {
            PlayerEvent.HarvestCheck.BUS.removeListener(denial);
            snapshot.restore(config);
            resetPlayer(player);
        }
        context.succeed();
    }

    private static void refusedOriginMinesNoVein(
            final GameTestHelper context, final byte priority) {
        final VeinMinerConfig config = VeinMinerConfigManager.getConfig();
        final ConfigSnapshot snapshot = new ConfigSnapshot(config);
        try (GameTestPlayer joined =
                GameTestPlayer.join(
                        context, "VmRefuse" + (priority == Priority.HIGHEST ? "Hi" : "Lo"))) {
            final ServerPlayer player = joined.player();
            player.setGameMode(GameType.SURVIVAL);
            player.setItemInHand(
                    net.minecraft.world.InteractionHand.MAIN_HAND,
                    new ItemStack(Items.DIAMOND_PICKAXE));
            player.setShiftKeyDown(true);
            configureOreMining(config, 2);
            context.setBlock(ORIGIN, Blocks.DIAMOND_ORE);
            context.setBlock(ORIGIN.east(), Blocks.DIAMOND_ORE);
            VeinMinerBreakInterference.refuseAt(priority, context.absolutePos(ORIGIN));

            context.assertFalse(
                    player.gameMode.destroyBlock(context.absolutePos(ORIGIN)),
                    "Another mod's refusal must stop the break.");
            context.assertBlockPresent(Blocks.DIAMOND_ORE, ORIGIN);
            context.assertBlockPresent(Blocks.DIAMOND_ORE, ORIGIN.east());
        } finally {
            VeinMinerBreakInterference.stop();
            snapshot.restore(config);
        }
        context.succeed();
    }

    private static ItemStack creativeOnlyTool() {
        final ItemStack pickaxe = new ItemStack(Items.DIAMOND_PICKAXE);
        final Tool tool = pickaxe.get(DataComponents.TOOL);
        pickaxe.set(
                DataComponents.TOOL,
                new Tool(tool.rules(), tool.defaultMiningSpeed(), tool.damagePerBlock(), false));
        return pickaxe;
    }
}
