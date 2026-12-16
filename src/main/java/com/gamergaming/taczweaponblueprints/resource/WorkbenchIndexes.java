package com.gamergaming.taczweaponblueprints.resource;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

import com.tacz.guns.api.TimelessAPI;
import com.tacz.guns.resource.CommonAssetsManager;
import com.tacz.guns.resource.index.CommonBlockIndex;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.crafting.RecipeManager;

/**
 * TaCZ installs a new assets manager before a reload completes. If Minecraft
 * rejects the reload, keep the last station rules paired with the still-active
 * recipe manager. Never substitute a missing station on a successful reload.
 */
public final class WorkbenchIndexes {
    private record Recovery(CommonAssetsManager rejected, Map<ResourceLocation, CommonBlockIndex> blocks) { }
    private static volatile Recovery recovery;
    private static RecipeManager committedRecipes;
    private static Map<ResourceLocation, CommonBlockIndex> committedBlocks = Map.of();

    private WorkbenchIndexes() { }

    public static void clear() {
        recovery = null;
        committedRecipes = null;
        committedBlocks = Map.of();
    }

    public static void commit(RecipeManager recipes) {
        clear();
        var assets = CommonAssetsManager.getInstance();
        if (assets == null) return;
        var blocks = new HashMap<ResourceLocation, CommonBlockIndex>();
        for (var entry : assets.getAllBlocks()) blocks.put(entry.getKey(), entry.getValue());
        committedBlocks = Map.copyOf(blocks);
        committedRecipes = recipes;
    }

    public static void recover(RecipeManager active) {
        var rejected = CommonAssetsManager.getInstance();
        recovery = rejected != null && active == committedRecipes && rejected.getAllBlocks().isEmpty()
                ? new Recovery(rejected, committedBlocks) : null;
    }

    public static Optional<CommonBlockIndex> lookup(ResourceLocation id) {
        var previous = recovery;
        if (previous != null && previous.rejected() == CommonAssetsManager.getInstance()) {
            return Optional.ofNullable(previous.blocks().get(id));
        }
        return TimelessAPI.getCommonBlockIndex(id);
    }
}
