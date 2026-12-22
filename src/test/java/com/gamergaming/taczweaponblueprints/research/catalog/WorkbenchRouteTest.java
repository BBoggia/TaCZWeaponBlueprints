package com.gamergaming.taczweaponblueprints.research.catalog;

import static org.junit.jupiter.api.Assertions.*;
import java.util.*;
import com.gamergaming.taczweaponblueprints.resource.research.ResearchCatalogTest;
import com.gamergaming.taczweaponblueprints.resource.research.ResearchDefinitionCodecs;
import com.gamergaming.taczweaponblueprints.research.designer.DesignerWorkbenchRoutes;
import com.mojang.serialization.JsonOps;
import com.google.gson.JsonParser;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;

class WorkbenchRouteTest {
    private static ResourceLocation id(String path) { return ResourceLocation.tryParse("fixture:" + path); }
    private static final ResourceLocation A = id("one"), B = id("two"), C = id("other"), KEY = id("access");
    private static final RecipeBinding.Output ITEM = new RecipeBinding.Output(ResearchUnlockDefinition.CUSTOM, id("tool"));
    private static final RecipeBinding.Output TAG = new RecipeBinding.Output(ResearchUnlockDefinition.TAG, id("tools"));
    private static final RecipeBinding.Output VARIANT = new RecipeBinding.Output(ResearchUnlockDefinition.VARIANT, id("tool/red"));
    private static final WorkbenchRoute PLAIN = new WorkbenchRoute(ITEM.id(), Optional.of(ITEM), Set.of(TAG.id()), Set.of(id("table")));
    private static final WorkbenchRoute RED = new WorkbenchRoute(ITEM.id(), Optional.of(VARIANT), Set.of(), Set.of());

    private static ResearchRecipeIndex index(ResearchUnlockDefinition rule, Map<ResourceLocation, WorkbenchRoute> routes) {
        return resolve(Map.of(KEY, rule), routes, Optional.empty(), false);
    }

    private static ResearchRecipeIndex resolve(Map<ResourceLocation, ResearchUnlockDefinition> rules,
            Map<ResourceLocation, WorkbenchRoute> routes, Optional<ResearchCatalogPublication> previous, boolean restoring) {
        var inputs = new ResearchCatalogInputs(ResearchCatalogTest.fixtureConfig(), Map.of(), Map.of(),
                s -> false, id -> false, restoring, routes);
        return ResearchRecipeIndex.resolve(Map.of(), new ResearchDefinitions(Map.of(), rules), inputs, previous);
    }

    private static ResearchCatalogPublication publish(ResearchRecipeIndex index) {
        return new ResearchCatalogPublication(1, id("profile"), Map.of(), index.bindings(),
                index.meanings(), index.unavailable(), index.managed());
    }

    @Test void meleeUsesIndexedIdentityAndSurvivesProviderRemoval() {
        var shared = ResearchUnlockDefinition.MELEE;
        var dagger = new RecipeBinding.Output(shared, id("dagger"));
        var bat = new RecipeBinding.Output(shared, id("bat"));
        var first = new WorkbenchRoute(shared, Optional.of(dagger), Set.of(TAG.id()), Set.of(id("external")));
        var second = new WorkbenchRoute(shared, Optional.of(bat), Set.of(TAG.id()), Set.of(id("external")));
        assertFalse(first.accepts(TAG));
        assertFalse(first.accepts(bat));
        assertThrows(IllegalArgumentException.class, () -> new ResearchUnlockDefinition(dagger,List.of(A),false));
        assertThrows(IllegalArgumentException.class, () -> new ResearchUnlockDefinition(dagger,List.of(),true));
        var rule = new ResearchUnlockDefinition(dagger,List.of(A),true,false,false,3);
        var live = index(rule,Map.of(A,first,B,second));
        assertEquals(Set.of(A),live.bindings().keySet());
        var missing = resolve(Map.of(KEY,rule),Map.of(),Optional.of(publish(live)),false);
        assertTrue(missing.bindings().isEmpty());
        assertTrue(missing.unavailable().containsKey(UnlockKey.permission(KEY)));
        var restored = resolve(Map.of(KEY,rule),Map.of(A,first),Optional.of(publish(missing)),false);
        assertEquals(live.bindings(),restored.bindings());
    }

    @Test void exactBindsOnlyDeclaredRecipesAndDoesNotClaimAnotherVariant() {
        var rule = new ResearchUnlockDefinition(VARIANT, List.of(A,B), false, false, true, 2);
        var routes = Map.of(A,RED,B,RED,C,PLAIN);
        var result = index(rule, routes);
        assertEquals(Set.of(A,B), result.managed().keySet());
        assertEquals(UnlockKey.permission(KEY), result.bindings().get(A).unlock());
        assertEquals(result.bindings().get(A).unlock(), result.bindings().get(B).unlock());
        assertThrows(IllegalArgumentException.class, () -> resolve(Map.of(KEY,rule,C,rule), routes, Optional.empty(),false));
        assertTrue(DesignerWorkbenchRoutes.encode(routes).getAsJsonObject(A.toString()).getAsJsonArray("stations").isEmpty());
    }

    @Test void itemSelectorIsExhaustiveAndRejectsAmbiguousResults() {
        var rule = new ResearchUnlockDefinition(ITEM, List.of(), false);
        assertEquals(Set.of(A,B), index(rule,Map.of(A,PLAIN,B,PLAIN)).bindings().keySet());
        assertThrows(IllegalArgumentException.class, () -> index(rule, Map.of(A,PLAIN,B,RED)));
        assertThrows(IllegalArgumentException.class, () -> index(rule, Map.of()));
    }

    @Test void dynamicTagsRequireExplicitConsentAndResolveAgainOnReload() {
        assertThrows(IllegalArgumentException.class, () -> new ResearchUnlockDefinition(TAG,List.of(),false));
        var rule = new ResearchUnlockDefinition(TAG,List.of(),false,true,false,1);
        var before = index(rule,Map.of(A,PLAIN,C,RED));
        var after = resolve(Map.of(KEY,rule),Map.of(B,PLAIN,C,RED),Optional.of(publish(before)),false);
        assertEquals(Set.of(A),before.bindings().keySet());
        assertEquals(Set.of(B),after.bindings().keySet());
        assertEquals(TAG,after.bindings().get(B).output());
    }

    @Test void missingRouteReservesAllNamesAndRestorationDoesNotMigrateOutput() {
        var rule = new ResearchUnlockDefinition(ITEM,List.of(A,B),true);
        var partial = index(rule,Map.of(A,PLAIN));
        assertTrue(partial.bindings().isEmpty());
        assertEquals(Set.of(A,B),partial.managed().keySet());
        var previous = Optional.of(publish(partial));
        var changed = Map.of(A,PLAIN,B,RED);
        assertThrows(IllegalArgumentException.class, () -> resolve(Map.of(KEY,rule),changed,previous,false));
        var recovered = resolve(Map.of(KEY,rule),changed,previous,true);
        assertTrue(recovered.bindings().isEmpty());
        assertEquals(Set.of(A,B),recovered.managed().keySet());
        var restored = resolve(Map.of(KEY,rule),Map.of(A,PLAIN,B,PLAIN),previous,false);
        assertEquals(2,restored.bindings().size());
        var removed = resolve(Map.of(),Map.of(),Optional.of(publish(restored)),false);
        assertTrue(publish(removed).permissionOutput(UnlockKey.permission(KEY)).isEmpty());
        assertThrows(IllegalArgumentException.class, () -> resolve(Map.of(KEY,new ResearchUnlockDefinition(VARIANT,List.of(B),false)),
                changed,Optional.of(publish(removed)),false));
    }

    @Test void codecPreservesOptInsAndRejectsAccidentalBroadening() {
        var codec = ResearchDefinitionCodecs.UNLOCK;
        for (var rule : List.of(new ResearchUnlockDefinition(ITEM,List.of(),false),
                new ResearchUnlockDefinition(TAG,List.of(),true,true,true,3),
                new ResearchUnlockDefinition(VARIANT,List.of(A),false,false,true,2))) {
            var json = codec.encodeStart(JsonOps.INSTANCE,rule).result().orElseThrow();
            assertEquals(rule,codec.parse(JsonOps.INSTANCE,json).result().orElseThrow());
        }
        var json = JsonParser.parseString("""
                {"format":1,"provider":"tacz:custom","output":"fixture:tool","recipes":[]}
                """);
        assertTrue(codec.parse(JsonOps.INSTANCE,json).error().isPresent());
    }
}
