package com.gamergaming.taczweaponblueprints.client;

import java.util.List;
import net.minecraft.world.item.ItemStack;

/** Display evidence depends on the multiset of stacks. Purchase consent still checks every slot. */
final class ResearchSheetResources {
    static boolean same(List<ItemStack> before, List<ItemStack> now) {
        if (before.size() != now.size()) return false;
        for (int i = 0; i < before.size(); i++) {
            if (ItemStack.matches(before.get(i), now.get(i))) continue;
            boolean[] used = new boolean[now.size()];
            for (int j = i; j < before.size(); j++) {
                int k = i;
                while (k < now.size() && (used[k] || !ItemStack.matches(before.get(j), now.get(k)))) k++;
                if (k == now.size()) return false;
                used[k] = true;
            }
            return true;
        }
        return true;
    }

    private ResearchSheetResources() {}
}
