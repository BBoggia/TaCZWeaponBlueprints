package com.gamergaming.taczweaponblueprints.mixin;

import com.gamergaming.taczweaponblueprints.progression.PlayerGridAccess;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.*;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.*;

@Mixin(AbstractContainerMenu.class)
public abstract class GridClickMixin {
    @Inject(method = "clicked", at = @At("HEAD"), cancellable = true)
    private void wrb$click(int slot, int button, ClickType type, Player player, CallbackInfo ci) {
        if (slot == 0 && !PlayerGridAccess.transfer((AbstractContainerMenu)(Object)this, player)) ci.cancel();
    }
}
