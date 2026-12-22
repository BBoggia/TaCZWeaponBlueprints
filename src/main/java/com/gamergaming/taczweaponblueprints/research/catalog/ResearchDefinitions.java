package com.gamergaming.taczweaponblueprints.research.catalog;

import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.Map;
import java.util.TreeMap;
import net.minecraft.resources.ResourceLocation;

/** Winning datapack resources. File IDs and profile-scoped node IDs have separate uniqueness rules. */
public record ResearchDefinitions(Map<ResourceLocation, ResearchNodeDefinition> projects,
        Map<ResourceLocation, ResearchUnlockDefinition> unlocks) {
    public static final ResearchDefinitions EMPTY = new ResearchDefinitions(Map.of(), Map.of());

    public ResearchDefinitions {
        projects = sorted(projects);
        unlocks = sorted(unlocks);
        var names = new HashSet<ResearchNodeId>();
        long terms = 0;
        for (var entry : projects.entrySet()) {
            var node = entry.getValue();
            if (!names.add(node.identity())) {
                throw new IllegalArgumentException("Duplicate research node " + node.identity() + " in " + entry.getKey());
            }
            terms += node.grants().size() + node.requirements().stream().mapToInt(java.util.List::size).sum();
        }
        for (var unlock : unlocks.values()) terms += unlock.recipes().size();
        if (terms > 65_536) throw new IllegalArgumentException("Research definitions exceed 65536 references");
    }

    public boolean isEmpty() {
        return projects.isEmpty() && unlocks.isEmpty();
    }

    private static <V> Map<ResourceLocation, V> sorted(Map<ResourceLocation, V> entries) {
        if (entries.size() > 4096) throw new IllegalArgumentException("Too many research definitions");
        var sorted = new TreeMap<ResourceLocation, V>(Comparator.comparing(ResourceLocation::toString));
        entries.forEach((id, value) -> {
            ResearchNodeId.checkId(id);
            sorted.put(id, java.util.Objects.requireNonNull(value));
        });
        return Collections.unmodifiableMap(sorted);
    }
}
