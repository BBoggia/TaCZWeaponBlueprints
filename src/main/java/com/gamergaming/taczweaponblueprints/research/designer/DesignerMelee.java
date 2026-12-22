package com.gamergaming.taczweaponblueprints.research.designer;

import com.gamergaming.taczweaponblueprints.research.catalog.ResearchUnlockDefinition;
import com.google.gson.*;
import java.util.*;

/** Only captured, indexed results may generate new Workbench permissions. */
public final class DesignerMelee {
    private DesignerMelee() {}

    public record Choice(String permission, String weapon, List<String> recipes) {}

    public static List<Choice> choices(ResearchDesignerProject project, ResearchDesignerCapture capture) {
        var weapons = new TreeMap<String, List<String>>();
        DesignerWorkbenchRoutes.decode(capture).forEach((recipe, route) -> route.identity()
                .filter(out -> ResearchUnlockDefinition.MELEE.equals(out.provider()))
                .ifPresent(out -> weapons.computeIfAbsent(out.id().toString(), k -> new ArrayList<>()).add(recipe.toString())));
        var external = new HashMap<String, String>();
        var family = capture.json().getAsJsonObject("definitions").getAsJsonObject("research_unlocks");
        if (family != null) family.entrySet().forEach(entry -> {
            var rule = entry.getValue().getAsJsonObject().getAsJsonObject("definition");
            if ("lrtactical:melee".equals(rule.get("provider").getAsString()))
                external.put(rule.get("output").getAsString(), entry.getKey());
        });
        var result = new ArrayList<Choice>();
        weapons.forEach((weapon, recipes) -> {
            String id = external.getOrDefault(weapon, project.namespace() + ":designer/melee/" + weapon.replace(':','/'));
            if (id.length() <= 256 && recipes.size() <= 64) result.add(new Choice(id, weapon, List.copyOf(recipes)));
        });
        return List.copyOf(result);
    }

    static boolean generated(JsonObject resource, String namespace) {
        if (!"research_unlocks".equals(resource.get("kind").getAsString())) return false;
        var rule = resource.getAsJsonObject("definition");
        return rule != null && rule.has("provider") && "lrtactical:melee".equals(rule.get("provider").getAsString())
                && rule.has("output") && resource.get("id").getAsString().equals(namespace + ":designer/melee/"
                        + rule.get("output").getAsString().replace(':', '/'));
    }

    static void reconcile(JsonObject root, ResearchDesignerProject before, ResearchDesignerCapture capture, List<String> notes) {
        String prefix = before.namespace() + ":designer/melee/";
        var required = new TreeSet<String>();
        for (var project : root.getAsJsonObject("draft").getAsJsonArray("projects")) {
            for (var entry : project.getAsJsonObject().getAsJsonArray("grants")) {
                var grant = entry.getAsJsonObject();
                String id = grant.get("id").getAsString();
                if ("permission".equals(grant.get("type").getAsString()) && id.startsWith(prefix)) required.add(id);
            }
        }
        var resources = root.getAsJsonArray("supporting_resources");
        var iterator = resources.iterator();
        while (iterator.hasNext()) {
            var resource = iterator.next().getAsJsonObject();
            String id = resource.get("id").getAsString();
            if (!generated(resource, before.namespace())) continue;
            if (!required.remove(id)) {
                notes.add("Remove the Workbench restriction " + id);
                iterator.remove();
            }
        }
        if (required.isEmpty()) return;
        for (var choice : choices(before, capture)) {
            if (!required.contains(choice.permission())) continue;
            var rule = new JsonObject();
            rule.addProperty("format", 1);
            rule.addProperty("provider", "lrtactical:melee");
            rule.addProperty("output", choice.weapon());
            rule.addProperty("optional", true);
            var routes = new JsonArray();
            choice.recipes().forEach(routes::add);
            rule.add("recipes", routes);
            var resource = new JsonObject();
            resource.addProperty("kind", "research_unlocks");
            resource.addProperty("id", choice.permission());
            resource.add("definition", rule);
            resources.add(resource);
            notes.add("Require research at the LesRaisins table for " + choice.weapon() + " via " + choice.recipes());
        }
    }
}
