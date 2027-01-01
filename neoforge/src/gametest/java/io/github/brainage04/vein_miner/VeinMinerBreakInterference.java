package io.github.brainage04.vein_miner;

import io.github.brainage04.vein_miner.gametest.VeinMinerTestFixtures.IBreakInterference;
import net.minecraft.core.BlockPos;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.level.block.BreakBlockEvent;

/// Stands in for another mod at the two ends of the bus: it refuses one chosen block, runs an
/// action before one chosen break, or lets a break the game pre-cancelled through. A test arms it
/// before its break and stops it afterwards.
@EventBusSubscriber(modid = VeinMiner.MOD_ID)
public final class VeinMinerBreakInterference {
    /// The shared GameTests' interference: another mod listening at the highest priority.
    static final IBreakInterference AT_HIGHEST_PRIORITY =
            new IBreakInterference() {
                @Override
                public void refuseAt(final BlockPos pos) {
                    VeinMinerBreakInterference.refuseAt(EventPriority.HIGHEST, pos);
                }

                @Override
                public void runBefore(final BlockPos pos, final Runnable action) {
                    VeinMinerBreakInterference.stop();
                    actionPos = pos;
                    VeinMinerBreakInterference.action = action;
                }

                @Override
                public void stop() {
                    VeinMinerBreakInterference.stop();
                }
            };

    private static EventPriority refusalPriority;
    private static BlockPos refusedPos;
    private static boolean releasesCanceled;
    private static BlockPos actionPos;
    private static Runnable action;

    private VeinMinerBreakInterference() {}

    static void refuseAt(final EventPriority priority, final BlockPos pos) {
        stop();
        refusalPriority = priority;
        refusedPos = pos;
    }

    static void releaseCanceled() {
        stop();
        releasesCanceled = true;
    }

    static void stop() {
        refusalPriority = null;
        refusedPos = null;
        releasesCanceled = false;
        actionPos = null;
        action = null;
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void interfereFirst(final BreakBlockEvent event) {
        interfere(EventPriority.HIGHEST, event);
    }

    @SubscribeEvent(priority = EventPriority.LOWEST, receiveCanceled = true)
    public static void interfereLast(final BreakBlockEvent event) {
        interfere(EventPriority.LOWEST, event);
    }

    private static void interfere(final EventPriority priority, final BreakBlockEvent event) {
        if (action != null
                && priority == EventPriority.HIGHEST
                && event.getPos().equals(actionPos)) {
            final Runnable pending = action;
            action = null;
            pending.run();
        }

        if (refusedPos != null
                && priority == refusalPriority
                && event.getPos().equals(refusedPos)) {
            event.setCanceled(true);
        }

        if (releasesCanceled) {
            event.setCanceled(false);
        }
    }
}
