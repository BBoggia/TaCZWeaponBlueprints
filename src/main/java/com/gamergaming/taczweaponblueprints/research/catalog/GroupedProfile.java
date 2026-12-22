package com.gamergaming.taczweaponblueprints.research.catalog;

import java.util.*;
import com.gamergaming.taczweaponblueprints.item.BlueprintData;
import com.gamergaming.taczweaponblueprints.item.BlueprintKind;
import net.minecraft.resources.ResourceLocation;

/** The stock projects are optional. Never guess a replacement weapon from its name or type. */
public final class GroupedProfile {
    public static final ResourceLocation ID = ResourceLocation.tryParse("taczweaponblueprints:grouped");
    private GroupedProfile() {}

    public static Map<ResourceLocation, ResearchNodeDefinition> supported(ResearchDefinitions definitions,
            Map<ResourceLocation, BlueprintData> catalog, java.util.function.Predicate<String> blocked,
            java.util.function.Predicate<ResourceLocation> exempt, boolean report) {
        var projects = definitions.projects();
        if (projects.isEmpty()) return projects;
        var omitted = new HashSet<ResourceLocation>();
        for (var entry : projects.entrySet()) {
            var node = entry.getValue();
            if (!stock(entry.getKey(), node)) continue;
            for (var grant : node.grants()) {
                var member = grant.key();
                if (member.type() != UnlockKey.Type.BLUEPRINT) continue;
                var data = catalog.get(member.id());
                if (data != null && data.getKind() == BlueprintKind.GUN
                        && !blocked.test(member.id().toString()) && !exempt.test(member.id())) continue;
                omitted.add(entry.getKey());
                if (report) com.gamergaming.taczweaponblueprints.TaCZWeaponBlueprints.LOGGER.warn(
                        "Grouped research omitted {} and its dependent projects. Check that {} is installed as a gun, allowed and subject to progression, or edit the project. Remaining weapons use individual placement.",
                        entry.getKey(), member.id());
                break;
            }
        }
        if (omitted.isEmpty()) return projects;
        var result = new TreeMap<>(projects);
        omitted.forEach(result::remove);
        boolean changed;
        do {
            changed = result.entrySet().removeIf(entry -> {
                var node = entry.getValue();
                if (!stock(entry.getKey(), node)) return false;
                if (node.requirements().stream().flatMap(Collection::stream)
                        .noneMatch(r -> r.type() == NodeRequirement.Type.NODE && omitted.contains(r.id()))) return false;
                omitted.add(entry.getKey());
                return true;
            });
        } while (changed);
        return Collections.unmodifiableMap(result);
    }

    private static boolean stock(ResourceLocation file, ResearchNodeDefinition node) {
        return node.identity().profile().equals(ID) && file.equals(node.identity().id())
                && file.getNamespace().equals(ID.getNamespace()) && file.getPath().startsWith("grouped/");
    }
}
