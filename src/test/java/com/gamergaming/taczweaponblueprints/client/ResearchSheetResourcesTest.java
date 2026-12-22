package com.gamergaming.taczweaponblueprints.client;

import java.util.List;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class ResearchSheetResourcesTest {
    @Test void stackOrderDoesNotChangeDisplayButQuantityCapacityAndItemDataDo() {
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
        var sword = new ItemStack(Items.IRON_SWORD);
        var paper = new ItemStack(Items.PAPER, 2);
        var old = List.of(sword.copy(), paper.copy(), paper.copy(), ItemStack.EMPTY);
        assertTrue(ResearchSheetResources.same(old,List.of(paper,ItemStack.EMPTY,sword,paper)));
        assertFalse(ResearchSheetResources.same(old,List.of(paper,sword,sword,ItemStack.EMPTY)));
        assertFalse(ResearchSheetResources.same(old,List.of(paper,sword,paper,paper)));
        sword.setDamageValue(3);
        assertFalse(ResearchSheetResources.same(old,List.of(sword,paper,paper,ItemStack.EMPTY)));
    }
}
