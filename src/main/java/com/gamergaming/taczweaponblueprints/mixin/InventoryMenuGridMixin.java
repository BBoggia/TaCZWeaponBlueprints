package com.gamergaming.taczweaponblueprints.mixin;

import com.gamergaming.taczweaponblueprints.progression.PlayerGridAccess;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.*;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.*;

@Mixin(InventoryMenu.class)
public abstract class InventoryMenuGridMixin {
    @Inject(method = "quickMoveStack", at = @At("HEAD"), cancellable = true)
    private void wrb$quickMove(Player player, int slot, CallbackInfoReturnable<ItemStack> cir) {
        if (slot == 0 && !PlayerGridAccess.transfer((AbstractContainerMenu)(Object)this, player))
            cir.setReturnValue(ItemStack.EMPTY);
    }
}
