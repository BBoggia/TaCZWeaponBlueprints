package com.gamergaming.taczweaponblueprints.settings;

import java.util.*;
import com.gamergaming.taczweaponblueprints.compat.fzzy_config.BlueprintConfig;
import com.gamergaming.taczweaponblueprints.resource.research.BlueprintResearchSnapshot;
import com.gamergaming.taczweaponblueprints.resource.research.ResearchProfileStatus;
import com.gamergaming.taczweaponblueprints.resource.research.ResearchTechTreeDefinition;
import com.gamergaming.taczweaponblueprints.villager.stock.StockReloadBarrier.Outcome;

/** Bounded operator-only projection. No projects, file paths, rules or entries are sent. */
public record SettingsProfiles(List<Choice> choices, boolean truncated, boolean loaded, String previous,
                               String linkedTree, ResearchProfileStatus.State state, Outcome reload) {
    public static final int MAX_CHOICES = 256;
    public static final String FIELD = "activeResearchProfile";

    public record Choice(String id, String title) {
        public Choice {
            if (!BlueprintConfig.validProfileId(id) || title.length() > ResearchTechTreeDefinition.MAX_TITLE_LENGTH)
                throw new IllegalArgumentException("Invalid profile choice");
        }
    }

    public SettingsProfiles {
        choices = List.copyOf(choices);
        if (choices.size() > MAX_CHOICES || choices.stream().map(Choice::id).distinct().count() != choices.size()
                || !previous.isEmpty() && !BlueprintConfig.validProfileId(previous)
                || !linkedTree.isEmpty() && !BlueprintConfig.validProfileId(linkedTree))
            throw new IllegalArgumentException("Invalid profile list");
        Objects.requireNonNull(state);
        Objects.requireNonNull(reload);
    }

    public static SettingsProfiles capture(ResearchProfileStatus status, BlueprintResearchSnapshot snapshot) {
        List<Choice> choices = snapshot.profiles().entrySet().stream().sorted(Map.Entry.comparingByKey())
                .limit(MAX_CHOICES).map(entry -> new Choice(entry.getKey().toString(),
                        entry.getKey().equals(com.gamergaming.taczweaponblueprints.research.catalog.GroupedProfile.ID)
                                ? "Grouped" : entry.getKey().equals(BlueprintConfig.DEFAULT_RESEARCH_PROFILE)
                                ? "Classic" : entry.getValue().techTree().map(snapshot.techTrees()::get)
                                .map(ResearchTechTreeDefinition::title).orElse(""))).toList();
        return new SettingsProfiles(choices, snapshot.profiles().size() > choices.size(), status.loaded(),
                status.previous().orElse(""), status.tree().map(Object::toString).orElse(""), status.state(), status.reload());
    }

    /** Include the leading IDs that fit without displacing any settings values. */
    public SettingsProfiles fit(int bytes) {
        int count = 0;
        for (var choice : choices) {
            bytes -= 6 + choice.id().length() + 3 * choice.title().length();
            if (bytes < 0) break;
            count++;
        }
        return count == choices.size() ? this
                : new SettingsProfiles(choices.subList(0, count), true, loaded, previous, linkedTree, state, reload);
    }

    public boolean listed(String id) {
        return choices.stream().anyMatch(c -> c.id().equals(id));
    }
}
