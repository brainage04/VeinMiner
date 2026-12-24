package io.github.brainage04.vein_miner.mixin;

import io.github.brainage04.vein_miner.vein.VeinMiningHandler;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

@Mixin(ItemStack.class)
public abstract class ItemStackWearMixin {
    @ModifyVariable(
            method =
                    "hurtAndBreak(ILnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/world/entity/EquipmentSlot;)V",
            at = @At("HEAD"),
            argsOnly = true)
    private int veinMiner$applyConfiguredWear(final int amount) {
        return VeinMiningHandler.toolWear((ItemStack) (Object) this, amount);
    }
}
