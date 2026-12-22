package com.gamergaming.taczweaponblueprints.client;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;

import com.gamergaming.taczweaponblueprints.journal.BlueprintJournalEntry;
import com.gamergaming.taczweaponblueprints.resource.research.JournalVisibility;

import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.resources.ResourceLocation;

class BlueprintJournalDetailsTest {
    @Test void aPreviewNeverTurnsUndisclosedAffordabilityIntoAShortage() {
        var preview = entry(JournalVisibility.PREVIEW, 5, 1, 0);
        assertEquals(List.of("amount", "material"), keys(preview, true));
        assertEquals(List.of("short", "material"), keys(entry(JournalVisibility.FULL, 5, 1, 0), true));
    }

    @Test void materialsOnlyAndOptionalPrerequisitesDoNotSuggestFreeResearch() {
        var materials = entry(JournalVisibility.FULL, 0, 2, 1);
        assertEquals(List.of("materials", "requirement"), keys(materials, true));
        assertEquals(List.of("materials", "optional"), keys(materials, false));
        assertEquals(List.of("free"), keys(entry(JournalVisibility.FULL, 0, 0, 0), true));
        assertEquals(List.of(), keys(entry(JournalVisibility.PREVIEW, 0, 0, 0), true));
    }

    private static List<String> keys(BlueprintJournalEntry entry, boolean required) {
        return BlueprintJournalDetails.research(entry, required).stream()
                .map(fact -> ((TranslatableContents) fact.getContents()).getKey())
                .map(key -> key.replace("gui.taczweaponblueprints.journal.detail.", "")).toList();
    }

    private static BlueprintJournalEntry entry(JournalVisibility visibility, int amount, int materials, int groups) {
        var id = Optional.of(new ResourceLocation("pack", "example"));
        return new BlueprintJournalEntry(0, visibility, id, Optional.of("example"), Optional.of("rifle"), id,
                false, false, visibility == JournalVisibility.FULL, false, false, amount, materials, groups, 0);
    }
}
