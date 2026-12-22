package com.gamergaming.taczweaponblueprints.research.designer;

import com.gamergaming.taczweaponblueprints.research.catalog.*;
import com.google.gson.*;
import java.util.*;
import net.minecraft.resources.ResourceLocation;

/** Detached server facts for author review. Never read these from a player to authorize a craft. */
public final class DesignerWorkbenchRoutes {
    private DesignerWorkbenchRoutes() {}

    public static JsonObject encode(Map<ResourceLocation, WorkbenchRoute> routes) {
        var result = new JsonObject();
        new TreeMap<>(routes).forEach((id, route) -> {
            var entry = new JsonObject();
            entry.addProperty("item", route.presentation().toString());
            route.identity().ifPresent(identity -> {
                entry.addProperty("provider", identity.provider().toString());
                entry.addProperty("output", identity.id().toString());
            });
            entry.add("tags", ids(route.tags()));
            entry.add("stations", ids(route.stations()));
            result.add(id.toString(), entry);
        });
        return result;
    }

    private static JsonArray ids(Set<ResourceLocation> values) {
        var array = new JsonArray();
        values.stream().sorted().forEach(id -> array.add(id.toString()));
        return array;
    }

    private static Set<ResourceLocation> read(JsonArray values) {
        var result = new HashSet<ResourceLocation>();
        for (var value : values) result.add(ResourceLocation.tryParse(value.getAsString()));
        return Set.copyOf(result);
    }

    public static Map<ResourceLocation, WorkbenchRoute> decode(ResearchDesignerCapture capture) {
        var facts = capture.json().getAsJsonObject("registry_facts");
        if (!facts.has("workbench_routes")) return Map.of();
        var routes = new TreeMap<ResourceLocation, WorkbenchRoute>();
        for (var entry : facts.getAsJsonObject("workbench_routes").entrySet()) {
            var fact = entry.getValue().getAsJsonObject();
            var identity = fact.has("provider") ? Optional.of(new RecipeBinding.Output(
                    ResourceLocation.tryParse(fact.get("provider").getAsString()),
                    ResourceLocation.tryParse(fact.get("output").getAsString()))) : Optional.<RecipeBinding.Output>empty();
            routes.put(ResourceLocation.tryParse(entry.getKey()), new WorkbenchRoute(
                    ResourceLocation.tryParse(fact.get("item").getAsString()), identity,
                    read(fact.getAsJsonArray("tags")), read(fact.getAsJsonArray("stations"))));
        }
        return Collections.unmodifiableMap(routes);
    }
}
