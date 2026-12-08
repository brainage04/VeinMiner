package io.github.brainage04.vein_miner.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import io.github.brainage04.vein_miner.vein.VeinMiningHandler;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.Block;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(Block.class)
public abstract class BlockMiningCostMixin {
    @WrapOperation(
            method = "playerDestroy",
            at =
                    @At(
                            value = "INVOKE",
                            target =
                                    "Lnet/minecraft/server/level/ServerPlayer;causeFoodExhaustion(F)V"))
    private void playerDestroy$applyConfiguredExhaustionCost(
            final ServerPlayer player, final float amount, final Operation<Void> original) {
        if (VeinMiningHandler.isMiningAdditionalBlock()) {
            player.causeFoodExhaustion(VeinMiningHandler.additionalBlockExhaustionCost());
        } else {
            original.call(player, amount);
        }
    }
}
