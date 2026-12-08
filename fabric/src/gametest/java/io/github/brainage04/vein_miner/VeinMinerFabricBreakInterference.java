package io.github.brainage04.vein_miner;

import io.github.brainage04.vein_miner.gametest.VeinMinerTestFixtures.IBreakInterference;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.minecraft.core.BlockPos;

/** Stands in for another mod listening to Fabric's {@code PlayerBlockBreakEvents.BEFORE}. */
final class VeinMinerFabricBreakInterference implements IBreakInterference {
    static final VeinMinerFabricBreakInterference INSTANCE = new VeinMinerFabricBreakInterference();

    private BlockPos refusedPos;
    private BlockPos actionPos;
    private Runnable action;

    private VeinMinerFabricBreakInterference() {
        PlayerBlockBreakEvents.BEFORE.register(
                (level, player, pos, state, blockEntity) -> this.interfere(pos));
    }

    @Override
    public void refuseAt(final BlockPos pos) {
        this.stop();
        this.refusedPos = pos;
    }

    @Override
    public void runBefore(final BlockPos pos, final Runnable action) {
        this.stop();
        this.actionPos = pos;
        this.action = action;
    }

    @Override
    public void stop() {
        this.refusedPos = null;
        this.actionPos = null;
        this.action = null;
    }

    private boolean interfere(final BlockPos pos) {
        if (this.action != null && pos.equals(this.actionPos)) {
            final Runnable pending = this.action;
            this.action = null;
            pending.run();
        }
        return !pos.equals(this.refusedPos);
    }
}
