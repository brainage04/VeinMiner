package io.github.brainage04.vein_miner;

import static io.github.brainage04.vein_miner.gametest.VeinMinerTestFixtures.ORIGIN;
import static io.github.brainage04.vein_miner.gametest.VeinMinerTestFixtures.configureOreMining;
import static io.github.brainage04.vein_miner.gametest.VeinMinerTestFixtures.createPlayer;
import static io.github.brainage04.vein_miner.gametest.VeinMinerTestFixtures.resetPlayer;

import io.github.brainage04.vein_miner.config.VeinMinerConfig;
import io.github.brainage04.vein_miner.config.VeinMinerConfigManager;
import io.github.brainage04.vein_miner.gametest.VeinMinerTestFixtures.ConfigSnapshot;
import java.util.function.Consumer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.Tool;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;

/** Another mod refusing or releasing the break through NeoForge's BreakBlockEvent. */
public final class VeinMinerNeoForgePolicyGameTests {
    private VeinMinerNeoForgePolicyGameTests() {}

    public static void refusedOriginAtHighestPriorityMinesNoVein(final GameTestHelper context) {
        refusedOriginMinesNoVein(context, EventPriority.HIGHEST);
    }

    public static void refusedOriginAtLowestPriorityMinesNoVein(final GameTestHelper context) {
        refusedOriginMinesNoVein(context, EventPriority.LOWEST);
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
        final BlockPos denied = context.absolutePos(ORIGIN.east());
        final Consumer<PlayerEvent.HarvestCheck> denial =
                event -> {
                    if (event.getPos().equals(denied)) {
                        event.setCanHarvest(false);
                    }
                };
        try {
            configureOreMining(config, 3);
            context.setBlock(ORIGIN, Blocks.DIAMOND_ORE);
            context.setBlock(ORIGIN.east(), Blocks.DIAMOND_ORE);
            context.setBlock(ORIGIN.west(), Blocks.DIAMOND_ORE);
            NeoForge.EVENT_BUS.addListener(PlayerEvent.HarvestCheck.class, denial);

            context.assertTrue(
                    player.gameMode.destroyBlock(context.absolutePos(ORIGIN)),
                    "The origin itself is harvestable.");
            context.assertBlockPresent(Blocks.DIAMOND_ORE, ORIGIN.east());
            context.assertBlockNotPresent(Blocks.DIAMOND_ORE, ORIGIN.west());
        } finally {
            NeoForge.EVENT_BUS.unregister(denial);
            snapshot.restore(config);
            resetPlayer(player);
        }
        context.succeed();
    }

    private static void refusedOriginMinesNoVein(
            final GameTestHelper context, final EventPriority priority) {
        final VeinMinerConfig config = VeinMinerConfigManager.getConfig();
        final ConfigSnapshot snapshot = new ConfigSnapshot(config);
        final ServerPlayer player = createPlayer(context, Items.DIAMOND_PICKAXE);
        try {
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
            resetPlayer(player);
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
