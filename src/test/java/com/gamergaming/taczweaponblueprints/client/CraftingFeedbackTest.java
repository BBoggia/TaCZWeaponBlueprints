package com.gamergaming.taczweaponblueprints.client;

import static org.junit.jupiter.api.Assertions.*;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Optional;
import java.util.Set;

import com.gamergaming.taczweaponblueprints.progression.CraftingEligibilityService.Status;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;

class CraftingFeedbackTest {
    private static CraftingFeedback feedback(Status status, boolean filtered, boolean magazine) {
        var snapshot = new ClientCraftingAccessState.Snapshot(1, 1, 1, true, true,
                status == Status.ALLOWED, status, Optional.empty(), Set.of());
        return CraftingFeedback.forEmptyList(snapshot, true, filtered, magazine);
    }

    @Test void pendingAndDenialsTakePriorityOverNativeFilters() {
        var pending = new ClientCraftingAccessState.Snapshot(1, 1, 0, true, false,
                false, Status.POLICY_UNAVAILABLE, Optional.empty(), Set.of());
        assertEquals(CraftingFeedback.CHECKING_ACCESS, CraftingFeedback.forEmptyList(pending, true, true, true));
        var reasons = new java.util.HashSet<CraftingFeedback>();
        for (var status : Status.values()) {
            if (status == Status.ALLOWED) continue;
            var reason = feedback(status, false, false);
            assertEquals(reason, feedback(status, true, true));
            assertTrue(reasons.add(reason), status.toString());
        }
        assertEquals(CraftingFeedback.NOT_LEARNED, feedback(Status.RECIPE_NOT_LEARNED, false, false));
        assertEquals(CraftingFeedback.WORKBENCH_TIER_REQUIRED, feedback(Status.WORKBENCH_TIER_REQUIRED, false, false));
    }

    @Test void emptyAllowListDoesNotProveAnyOneRestriction() {
        assertEquals(CraftingFeedback.NO_ACCESSIBLE_RECIPES, feedback(Status.ALLOWED, false, false));
        assertEquals(CraftingFeedback.FILTERS, feedback(Status.ALLOWED, true, false));
        assertEquals(CraftingFeedback.NO_COMPATIBLE_MAGAZINES, feedback(Status.ALLOWED, false, true));
    }

    @Test void filterAdviceDoesNotDependOnHiddenMatches() {
        var all = Set.of("test", "other");
        assertTrue(CraftingFeedback.filtersActive("query", all, all));
        assertTrue(CraftingFeedback.filtersActive("", Set.of("test"), all));
        assertTrue(CraftingFeedback.filtersActive("", Set.of(), all));
        assertFalse(CraftingFeedback.filtersActive("   ", all, all));
        assertFalse(CraftingFeedback.filtersActive("", Set.of(), Set.of()));
        assertEquals(CraftingFeedback.FILTERS, feedback(Status.ALLOWED, true, true));
    }

    @Test void onlyCommonSelfExplanatoryMessagesOmitAdvice() {
        var brief = Set.of(CraftingFeedback.CHECKING_ACCESS, CraftingFeedback.CHECK_TIMED_OUT,
                CraftingFeedback.NOT_LEARNED, CraftingFeedback.WORKBENCH_TIER_REQUIRED,
                CraftingFeedback.PROGRESSION_GATE_REQUIRED, CraftingFeedback.FILTERS);
        for (var reason : CraftingFeedback.values()) {
            assertEquals(!brief.contains(reason), reason.showAdvice(), reason.name());
        }
    }

    @Test void everyReasonHasSelfContainedAdvice() throws Exception {
        var language = JsonParser.parseString(Files.readString(Path.of(
                "src/main/resources/assets/taczweaponblueprints/lang/en_us.json"))).getAsJsonObject();
        for (var reason : CraftingFeedback.values()) {
            String title = language.get(reason.reasonKey()).getAsString();
            String advice = language.get(reason.adviceKey()).getAsString();
            assertFalse(title.isBlank() || advice.isBlank());
            assertFalse(title.contains("%") || advice.contains("%"));
        }
    }
}
