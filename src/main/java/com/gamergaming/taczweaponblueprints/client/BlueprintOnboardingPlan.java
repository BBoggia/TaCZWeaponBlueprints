package com.gamergaming.taczweaponblueprints.client;

import java.util.ArrayList;
import java.util.List;

import com.gamergaming.taczweaponblueprints.resource.research.ResearchDataPolicy.Behavior;
import com.gamergaming.taczweaponblueprints.journal.BlueprintJournalSnapshot;
import com.gamergaming.taczweaponblueprints.progression.ResearchPointPresentationService.HelpEntry;
import com.gamergaming.taczweaponblueprints.progression.ResearchPointPresentationService.HelpSnapshot;

/** Pure disclosure-safe first-hour guidance derived only from synchronized state. */
public record BlueprintOnboardingPlan(List<Step> steps, List<HelpEntry> earningHelp) {
    public static final int MAX_EARNING_HINTS = 3;

    public BlueprintOnboardingPlan {
        steps = steps == null ? List.of() : List.copyOf(steps);
        earningHelp = earningHelp == null
                ? List.of()
                : List.copyOf(earningHelp.stream().limit(MAX_EARNING_HINTS).toList());
    }

    public static BlueprintOnboardingPlan from(BlueprintJournalSnapshot journal, HelpSnapshot help) {
        return from(journal, help, Behavior.LEGACY_CURRENCY);
    }

    public static BlueprintOnboardingPlan from(BlueprintJournalSnapshot journal, HelpSnapshot help, Behavior mode) {
        return build(journal, help, new Options(true, false, mode, true, true));
    }

    record Options(boolean currency, boolean portable, Behavior data, boolean gunsmith,
            boolean researcher) {}

    static BlueprintOnboardingPlan build(BlueprintJournalSnapshot journal, HelpSnapshot help, Options options) {
        var snapshot = journal == null ? BlueprintJournalSnapshot.EMPTY : journal;
        // A learned blueprint can come from loot or a grant. Only mark the visible balance as verified.
        boolean funded = !options.currency() || snapshot.researchPoints() > 0;
        var steps = new ArrayList<Step>();
        if (options.currency()) {
            steps.add(new Step("points", funded ? State.COMPLETE : State.CURRENT));
        }
        steps.add(new Step(options.portable() ? "portable" : "bench",
                funded ? State.CURRENT : State.LATER));
        steps.add(new Step(switch (options.data()) {
            case ANALYSIS -> "analyzer_analysis";
            case LEGACY_CURRENCY -> "analyzer";
            case DISABLED -> "weapons";
        }, State.OPTIONAL));
        if (options.gunsmith() || options.researcher()) {
            steps.add(new Step(options.gunsmith() && options.researcher() ? "villagers"
                    : options.gunsmith() ? "gunsmith" : "researcher", State.OPTIONAL));
        }
        // Datapacks can override the default loot chance and roll count per table.
        steps.add(new Step("explore", State.OPTIONAL));
        return new BlueprintOnboardingPlan(steps,
                options.currency() && help != null ? help.entries() : List.of());
    }

    public static BlueprintOnboardingPlan researchDisabled() {
        return new BlueprintOnboardingPlan(List.of(new Step("research_off", State.INFO)), List.of());
    }

    public record Step(String key, State state) {
        public Step {
            if (key == null || key.isBlank() || state == null) {
                throw new IllegalArgumentException("invalid onboarding step");
            }
        }
    }

    public enum State {
        COMPLETE,
        CURRENT,
        LATER,
        OPTIONAL,
        INFO
    }
}
