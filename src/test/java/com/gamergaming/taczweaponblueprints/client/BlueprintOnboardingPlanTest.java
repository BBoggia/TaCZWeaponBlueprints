package com.gamergaming.taczweaponblueprints.client;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;

import com.gamergaming.taczweaponblueprints.journal.BlueprintJournalSnapshot;
import com.gamergaming.taczweaponblueprints.journal.BlueprintJournalEntry;
import com.gamergaming.taczweaponblueprints.progression.ResearchPointPresentationService.HelpEntry;
import com.gamergaming.taczweaponblueprints.progression.ResearchPointPresentationService.HelpSnapshot;
import com.gamergaming.taczweaponblueprints.resource.award.ResearchPointAwardTrigger;
import com.gamergaming.taczweaponblueprints.resource.research.JournalVisibility;
import com.gamergaming.taczweaponblueprints.resource.research.ResearchDataPolicy.Behavior;

import net.minecraft.resources.ResourceLocation;

class BlueprintOnboardingPlanTest {
    @Test
    void disabledResearchDoesNotSuggestPlacingABenchOrBuyingResearch() {
        var plan = BlueprintOnboardingPlan.researchDisabled();
        assertEquals(List.of("research_off"),
                plan.steps().stream().map(BlueprintOnboardingPlan.Step::key).toList());
        assertEquals(List.of(), plan.earningHelp());
    }

    @Test
    void freshProgressionPointsToDisclosureSafeEarningHelp() {
        HelpEntry first = help("first");
        BlueprintOnboardingPlan plan = BlueprintOnboardingPlan.from(
                BlueprintJournalSnapshot.EMPTY,
                new HelpSnapshot(1L, List.of(first, help("second"), help("third"), help("fourth"))));

        assertEquals("points", plan.steps().get(0).key());
        assertEquals(BlueprintOnboardingPlan.State.CURRENT, plan.steps().get(0).state());
        assertEquals(BlueprintOnboardingPlan.State.LATER, plan.steps().get(1).state());
        assertEquals(3, plan.earningHelp().size());
        assertEquals(first, plan.earningHelp().get(0));
    }

    @Test
    void learningFromAnotherSourceDoesNotProveFundingOrBenchUse() {
        BlueprintJournalEntry learned = new BlueprintJournalEntry(
                0,
                JournalVisibility.FULL,
                Optional.of(ResourceLocation.parse("test:learned")),
                Optional.of("item.test.learned"),
                Optional.of("rifle"),
                Optional.of(ResourceLocation.parse("test:display")),
                true, true, false, false, false,
                0, 0, 0, 0);
        BlueprintJournalSnapshot journal = new BlueprintJournalSnapshot(
                List.of(learned), List.of(), 0, 100, 1, 1, 0);
        BlueprintOnboardingPlan plan = BlueprintOnboardingPlan.from(journal, HelpSnapshot.EMPTY);

        assertEquals(BlueprintOnboardingPlan.from(BlueprintJournalSnapshot.EMPTY, HelpSnapshot.EMPTY), plan);
    }

    @Test
    void currencyMakesBenchResearchTheSingleCurrentAction() {
        var journal = new BlueprintJournalSnapshot(List.of(), List.of(), 5, 100, 0, 0, 0);
        var plan = BlueprintOnboardingPlan.from(journal, HelpSnapshot.EMPTY);
        assertEquals(BlueprintOnboardingPlan.State.COMPLETE, plan.steps().get(0).state());
        assertEquals(List.of("bench"), plan.steps().stream()
                .filter(step -> step.state() == BlueprintOnboardingPlan.State.CURRENT)
                .map(BlueprintOnboardingPlan.Step::key).toList());
    }

    @Test
    void portableItemsOnlyGuideOmitsCurrencyBenchAndDisabledActivities() {
        var plan = BlueprintOnboardingPlan.build(BlueprintJournalSnapshot.EMPTY,
                new HelpSnapshot(1L, List.of(help("first"))),
                new BlueprintOnboardingPlan.Options(false, true, Behavior.DISABLED, false, false));
        assertEquals(List.of("portable", "weapons", "explore"),
                plan.steps().stream().map(BlueprintOnboardingPlan.Step::key).toList());
        assertEquals(BlueprintOnboardingPlan.State.CURRENT, plan.steps().get(0).state());
        assertEquals(List.of(), plan.earningHelp());
    }

    @Test
    void optionalActivitiesRespectTradesAndAllowDatapackLoot() {
        var plan = BlueprintOnboardingPlan.build(BlueprintJournalSnapshot.EMPTY, HelpSnapshot.EMPTY,
                new BlueprintOnboardingPlan.Options(true, false, Behavior.ANALYSIS, true, false));
        assertEquals(List.of("analyzer_analysis", "gunsmith", "explore"),
                plan.steps().stream().filter(s -> s.state() == BlueprintOnboardingPlan.State.OPTIONAL)
                        .map(BlueprintOnboardingPlan.Step::key).toList());
    }

    private static HelpEntry help(String name) {
        return new HelpEntry(
                "guide." + name,
                ResearchPointAwardTrigger.Type.ADVANCEMENT_COMPLETED,
                1);
    }
}
