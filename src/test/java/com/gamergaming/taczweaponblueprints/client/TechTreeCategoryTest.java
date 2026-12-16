package com.gamergaming.taczweaponblueprints.client;

import static com.gamergaming.taczweaponblueprints.client.TechTreeCategory.State.*;
import static com.gamergaming.taczweaponblueprints.research.tree.ResearchTechTreeContract.Domain.*;
import static org.junit.jupiter.api.Assertions.*;

import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;
import com.gamergaming.taczweaponblueprints.research.tree.ResearchDomainAvailability;

class TechTreeCategoryTest {
    @Test void gateReservesProgressAndLockBeforeFittingText() {
        assertEquals(154, com.gamergaming.taczweaponblueprints.client.ui.UiSheet.gateTextWidth(200, 24, false));
        assertEquals(144, com.gamergaming.taczweaponblueprints.client.ui.UiSheet.gateTextWidth(200, 24, true));
        assertEquals(0, com.gamergaming.taczweaponblueprints.client.ui.UiSheet.gateTextWidth(40, 31, true));
    }

    @Test void stockTabsStayInOrderWithoutPublishingAnyAdditionalItems() {
        var tabs = TechTreeCategory.tabs(9, Set.of(WEAPONS), Map.of(
                ATTACHMENTS, ResearchDomainAvailability.PROFILE_DISABLED, AMMO, ResearchDomainAvailability.SERVER_DISABLED));
        assertEquals(List.of(new TechTreeCategory(WEAPONS, true, VISIBLE),
                new TechTreeCategory(ATTACHMENTS, false, PROFILE_DISABLED),
                new TechTreeCategory(AMMO, false, SERVER_DISABLED)), tabs);
        assertFalse(TechTreeToolbar.fit(244, 95, 199, 3).compactDomains());
    }

    @Test void missingStatusDoesNotImplyAccessOrRevealUndiscoveredEntries() {
        assertTrue(TechTreeCategory.tabs(Long.MIN_VALUE, Set.of(), Map.of()).stream()
                .allMatch(tab -> !tab.browsable() && tab.state() == LOADING));
        var tabs = TechTreeCategory.tabs(1, Set.of(), Map.of(WEAPONS, ResearchDomainAvailability.PROFILE_UNAVAILABLE));
        assertEquals(PROFILE_UNAVAILABLE, tabs.get(0).state());
        assertEquals(EMPTY, tabs.get(2).state());
        assertTrue(tabs.stream().noneMatch(TechTreeCategory::browsable));
    }

    @Test void globalRestrictionStillAllowsBrowsingExistingReadOnlyViews() {
        var off = ResearchDomainAvailability.SERVER_DISABLED;
        var tabs = TechTreeCategory.tabs(3, Set.of(AMMO), Map.of(WEAPONS, off, ATTACHMENTS, off, AMMO, off));
        assertTrue(tabs.stream().allMatch(tab -> tab.state() == ALL_DISABLED));
        assertEquals(List.of(AMMO), tabs.stream().filter(TechTreeCategory::browsable).map(TechTreeCategory::domain).toList());
    }
}
