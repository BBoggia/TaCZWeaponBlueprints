package com.gamergaming.taczweaponblueprints.client;

import java.util.List;
import java.util.Optional;
import java.util.function.Function;

import com.gamergaming.taczweaponblueprints.network.ProjectPage;
import com.gamergaming.taczweaponblueprints.research.catalog.NodeRequirement;
import com.gamergaming.taczweaponblueprints.research.tree.ResearchTreeGraph;

import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

/** Short explanations must not imply a particular choice or disclose hidden alternatives. */
final class ResearchSheetHover {
    private static final String KEY = "gui.taczweaponblueprints.tech_tree.hover.";

    private ResearchSheetHover() {}

    static Component tier(int required, int current) {
        return required > current ? Component.translatable(KEY + "tier", required)
                : ResearchMapPresentation.label("tier_needed");
    }

    static Component requires(String first, int count) {
        return count > 1 ? Component.translatable(KEY + "needs_more", first, count - 1)
                : Component.translatable(KEY + "needs", first);
    }

    // Only gates are mandatory singletons. Other links can include undisclosed choices
    // or be purchased together with the target.
    static int missingGates(ProjectPage.Tile tile) {
        int count = 0;
        for (var link : tile.links()) {
            if (link.type() == NodeRequirement.Type.GATE && !link.met()) count++;
        }
        return count;
    }

    static Optional<Component> prerequisites(List<ResearchTreeGraph.RequirementGroup> groups,
            Function<ResourceLocation, Optional<String>> name) {
        String first = null;
        int missing = 0;
        for (var group : groups) {
            if (!group.satisfactionDisclosed()) return Optional.empty();
            if (group.satisfied()) continue;
            if (group.hiddenAlternativeCount() != 0 || group.externalAlternativeCount() != 0
                    || group.visibleAlternativeIds().size() != 1) return Optional.empty();
            var visible = name.apply(group.visibleAlternativeIds().get(0));
            if (visible.isEmpty()) return Optional.empty();
            if (first == null) first = visible.orElseThrow();
            missing++;
        }
        return first == null ? Optional.empty() : Optional.of(requires(first, missing));
    }
}
