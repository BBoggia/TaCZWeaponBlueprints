package com.gamergaming.taczweaponblueprints.mixin;

import com.gamergaming.taczweaponblueprints.progression.PlayerGridAccess;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.*;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.RecipeHolder;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.*;

@Mixin(CraftingMenu.class)
public abstract class CraftingMenuGridMixin {
    @Inject(method = "quickMoveStack", at = @At("HEAD"), cancellable = true)
    private void wrb$quickMove(Player player, int slot, CallbackInfoReturnable<ItemStack> cir) {
        if (slot == 0 && !PlayerGridAccess.transfer((AbstractContainerMenu)(Object)this, player))
            cir.setReturnValue(ItemStack.EMPTY);
    }

    @Inject(method = "slotChangedCraftingGrid", at = @At("HEAD"))
    private static void wrb$begin(AbstractContainerMenu menu, net.minecraft.world.level.Level level, Player player,
            CraftingContainer grid, ResultContainer result, RecipeHolder<CraftingRecipe> hint,
            CallbackInfo ci) {
        PlayerGridAccess.begin(menu, player, result);
    }

    @Inject(method = "slotChangedCraftingGrid", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/inventory/ResultContainer;setItem(ILnet/minecraft/world/item/ItemStack;)V"),
            cancellable = true)
    private static void wrb$publish(AbstractContainerMenu menu, net.minecraft.world.level.Level level, Player player,
            CraftingContainer grid, ResultContainer result, RecipeHolder<CraftingRecipe> hint,
            CallbackInfo ci) {
        if (!PlayerGridAccess.publish(menu, player, grid, result, hint)) ci.cancel();
    }
}
