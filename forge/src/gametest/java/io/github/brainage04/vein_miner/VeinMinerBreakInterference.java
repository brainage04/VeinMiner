package io.github.brainage04.vein_miner;

import io.github.brainage04.vein_miner.gametest.VeinMinerTestFixtures.IBreakInterference;
import net.minecraft.core.BlockPos;
import net.minecraftforge.common.util.Result;
import net.minecraftforge.event.level.BlockEvent;
import net.minecraftforge.eventbus.api.listener.Priority;
import net.minecraftforge.eventbus.api.listener.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid = VeinMiner.MOD_ID, bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class VeinMinerBreakInterference {
    static final IBreakInterference AT_HIGHEST_PRIORITY =
            new IBreakInterference() {
                @Override
                public void refuseAt(final BlockPos pos) {
                    VeinMinerBreakInterference.refuseAt(Priority.HIGHEST, pos);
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

    private static Byte refusalPriority;
    private static BlockPos refusedPos;
    private static boolean releasesCanceled;
    private static BlockPos actionPos;
    private static Runnable action;

    private VeinMinerBreakInterference() {}

    static void refuseAt(final byte priority, final BlockPos pos) {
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

    @SubscribeEvent(priority = Priority.HIGHEST)
    public static void interfereFirst(final BlockEvent.BreakEvent event) {
        interfere(Priority.HIGHEST, event);
    }

    @SubscribeEvent(priority = Priority.LOWEST)
    public static void interfereLast(final BlockEvent.BreakEvent event) {
        interfere(Priority.LOWEST, event);
    }

    private static void interfere(final byte priority, final BlockEvent.BreakEvent event) {
        if (action != null && priority == Priority.HIGHEST && event.getPos().equals(actionPos)) {
            final Runnable pending = action;
            action = null;
            pending.run();
        }

        if (refusedPos != null
                && refusalPriority != null
                && priority == refusalPriority
                && event.getPos().equals(refusedPos)) {
            event.setResult(Result.DENY);
        }

        if (releasesCanceled) {
            event.setResult(Result.ALLOW);
        }
    }
}
