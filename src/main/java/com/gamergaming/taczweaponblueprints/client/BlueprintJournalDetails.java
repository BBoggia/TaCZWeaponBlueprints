package com.gamergaming.taczweaponblueprints.client;

import java.util.ArrayList;
import java.util.List;

import com.gamergaming.taczweaponblueprints.client.ui.UiTheme;
import com.gamergaming.taczweaponblueprints.journal.BlueprintJournalEntry;

import net.minecraft.network.chat.Component;

/** Shared, disclosure-filtered research facts for both the visible details and the narrator. */
final class BlueprintJournalDetails {
    private BlueprintJournalDetails() { }

    static Component currencyAmount(int amount) {
        return ClientResearchCurrency.text("gui.taczweaponblueprints.journal.detail.amount", amount);
    }

    // Previews disclose counts and prices, but no balance check or ingredient names.
    static List<Component> research(BlueprintJournalEntry entry, boolean earlierResearchRequired) {
        List<Component> facts = new ArrayList<>(3);
        if (entry.researchPointCost() > 0) {
            Component price = currencyAmount(entry.researchPointCost());
            if (entry.visibility().revealsExactPolicy()) {
                price = entry.canAffordPoints()
                        ? price.copy().withStyle(style -> style.withColor(UiTheme.GREEN & 0xFFFFFF))
                        : Component.translatable("gui.taczweaponblueprints.journal.detail.short", price)
                                .withStyle(style -> style.withColor(UiTheme.RED & 0xFFFFFF));
            }
            facts.add(price);
        } else if (entry.researchable() && entry.ingredientTypeCount() == 0) {
            facts.add(Component.translatable("gui.taczweaponblueprints.journal.detail.free"));
        }
        int materials = entry.ingredientTypeCount();
        if (materials > 0) {
            facts.add(Component.translatable(materials == 1
                    ? "gui.taczweaponblueprints.journal.detail.material"
                    : "gui.taczweaponblueprints.journal.detail.materials", materials));
        }
        int requirements = entry.prerequisiteCount();
        if (requirements > 0) {
            facts.add(!earlierResearchRequired
                    ? Component.translatable("gui.taczweaponblueprints.journal.detail.optional")
                    : Component.translatable(requirements == 1
                            ? "gui.taczweaponblueprints.journal.detail.requirement"
                            : "gui.taczweaponblueprints.journal.detail.requirements", requirements));
        }
        return facts;
    }
}
