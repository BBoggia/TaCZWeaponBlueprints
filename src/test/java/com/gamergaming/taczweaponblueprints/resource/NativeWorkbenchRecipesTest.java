package com.gamergaming.taczweaponblueprints.resource;

import static org.junit.jupiter.api.Assertions.*;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;

import com.gamergaming.taczweaponblueprints.capabilities.PlayerProgressionLimits;
import com.gamergaming.taczweaponblueprints.compat.magazines.TaCZMagazinesAdapter;
import com.tacz.guns.crafting.GunSmithTableIngredient;
import com.tacz.guns.crafting.GunSmithTableRecipe;
import com.tacz.guns.crafting.result.GunSmithTableResult;
import net.minecraft.SharedConstants;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.Ingredient;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

class NativeWorkbenchRecipesTest {
    private static final ResourceLocation HELMET = id("fixture:helmet");
    private static final ResourceLocation OTHER = id("fixture:other");
    private static final ResourceLocation TAB = id("tacz:pistol");

    @BeforeAll
    static void bootstrap() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    @Test
    void onlyCapturedRecipesPassingTheNativeCheckAreAllowed() {
        var recipe = helmet(HELMET);
        var index = capture(recipe);
        assertTrue(index.allows(HELMET, 0, key -> recipe, key -> true));
        assertEquals(Set.of(HELMET), index.allowedIds(0, key -> recipe, key -> true));
        assertFalse(index.allows(OTHER, 0, key -> recipe, key -> true));
        assertFalse(index.allows(HELMET, 0, key -> recipe, key -> false));
        assertTrue(index.allowedIds(0, key -> recipe, key -> false).isEmpty());
        assertTrue(NativeWorkbenchRecipes.EMPTY.allowedIds(0, key -> recipe, key -> true).isEmpty());
    }

    @Test
    void replacingOrRemovingTheRecipeRequiresFreshEvidenceEvenIfTheIdIsReused() {
        var original = helmet(HELMET);
        var index = capture(original);
        var changed = recipe(HELMET, new ItemStack(Items.COMPASS), TAB);
        assertFalse(index.allows(HELMET, 0, key -> null, key -> true));
        assertFalse(index.allows(HELMET, 0, key -> helmet(HELMET), key -> true));
        assertFalse(index.allows(HELMET, 0, key -> changed, key -> true));
        assertTrue(capture(changed).allows(HELMET, 0, key -> changed, key -> true));
    }

    @Test
    void inPlaceOutputAndCostChangesInvalidateBothDecisions() {
        for (String change : List.of("output", "ingredient", "count", "removed")) {
            var recipe = helmet(HELMET);
            var index = capture(recipe);
            switch (change) {
                case "output" -> recipe.getOutput().setCount(2);
                case "ingredient" -> recipe.getInputs().set(0, new GunSmithTableIngredient(Ingredient.of(Items.DIAMOND), 2));
                case "count" -> recipe.getInputs().set(0, new GunSmithTableIngredient(recipe.getInputs().get(0).getIngredient(), 1));
                case "removed" -> recipe.getInputs().clear();
            }
            assertFalse(index.allows(HELMET, 0, key -> recipe, key -> true), change);
            assertTrue(index.allowedIds(0, key -> recipe, key -> true).isEmpty(), change);
        }
    }

    @Test
    void dedicatedNamespacesMagazineTabAndUnresolvedRecipesStayOutOfTheIndex() {
        var builder = new NativeWorkbenchRecipes.Builder();
        for (String namespace : List.of("tacz", "taczweaponblueprints", "taczmagazines")) {
            var reserved = id(namespace + ":helmet");
            assertFalse(builder.stage(reserved, helmet(reserved)));
        }
        var longId = id("fixture:" + "x".repeat(PlayerProgressionLimits.MAX_RESOURCE_ID_LENGTH));
        assertFalse(builder.stage(longId, helmet(longId)));
        assertFalse(builder.stage(HELMET, null));
        assertFalse(builder.stage(HELMET, recipe(HELMET, ItemStack.EMPTY, TAB)));
        assertFalse(builder.stage(HELMET, recipe(HELMET, new ItemStack(Items.PAPER), TaCZMagazinesAdapter.MAGAZINE_TAB)));
        var invalid = helmet(HELMET);
        invalid.getInputs().clear();
        assertFalse(builder.stage(HELMET, invalid));
        invalid.getInputs().add(new GunSmithTableIngredient(Ingredient.EMPTY, 2));
        assertFalse(builder.stage(HELMET, invalid));
        invalid.getInputs().set(0, new GunSmithTableIngredient(Ingredient.of(Items.DIAMOND), 0));
        assertFalse(builder.stage(HELMET, invalid));
        assertSame(NativeWorkbenchRecipes.EMPTY, builder.build());
    }

    @Test
    void reserveAllManagedRecipesBeforeAssigningStableSlots() {
        int limit = PlayerProgressionLimits.MAX_IDS_PER_COLLECTION;
        var recipes = Map.of(HELMET, helmet(HELMET), OTHER, helmet(OTHER));
        var builder = new NativeWorkbenchRecipes.Builder();
        assertTrue(builder.stage(HELMET, recipes.get(HELMET)));
        assertFalse(builder.stage(HELMET, helmet(HELMET)));
        assertTrue(builder.stage(OTHER, recipes.get(OTHER)));
        var index = builder.build();
        assertEquals(recipes.keySet(), index.allowedIds(limit - 2, recipes::get, key -> true));
        assertEquals(Set.of(HELMET), index.allowedIds(limit - 1, recipes::get, key -> true));
        assertFalse(index.allows(OTHER, limit - 1, recipes::get, key -> true));
        assertTrue(index.allowedIds(limit - 1, recipes::get, OTHER::equals).isEmpty());
        assertTrue(index.allowedIds(limit, recipes::get, key -> true).isEmpty());
        assertFalse(index.allows(HELMET, -1, recipes::get, key -> true));
    }

    @Test
    void failingFilterCannotGrantAccessOrHideUnrelatedRecipes() {
        var recipes = Map.of(HELMET, helmet(HELMET), OTHER, helmet(OTHER));
        var builder = new NativeWorkbenchRecipes.Builder();
        recipes.forEach(builder::stage);
        var index = builder.build();
        assertEquals(Set.of(HELMET), index.allowedIds(0, recipes::get, key -> {
            if (key.equals(OTHER)) throw new IllegalArgumentException("bad filter");
            return true;
        }));
    }

    private static NativeWorkbenchRecipes capture(GunSmithTableRecipe recipe) {
        var builder = new NativeWorkbenchRecipes.Builder();
        assertTrue(builder.stage(HELMET, recipe));
        return builder.build();
    }

    @Test
    void explicitVariantsNeverUseNamesOrTheSharedItemAsKnowledge() {
        var first = variant("first");
        var second = variant("second");
        var plain = NativeWorkbenchRecipes.identify(new ItemStack(Items.COMPASS)).orElseThrow();
        var left = NativeWorkbenchRecipes.identify(first).orElseThrow();
        var right = NativeWorkbenchRecipes.identify(second).orElseThrow();
        assertEquals(id("minecraft:compass/first"), left.id());
        assertNotEquals(left, right);
        assertNotEquals(left, plain);
        assertTrue(NativeWorkbenchRecipes.identify(variant("Not a valid ID")).isEmpty());
        var live = recipe(HELMET, first, TAB);
        var evidence = capture(live);
        assertTrue(evidence.allows(HELMET, 0, key -> live, key -> true));
        assertFalse(evidence.allows(HELMET, 0, key -> recipe(HELMET, second, TAB), key -> true));
    }

    private static ItemStack variant(String value) {
        var stack = new ItemStack(Items.COMPASS);
        net.minecraft.world.item.component.CustomData.update(net.minecraft.core.component.DataComponents.CUSTOM_DATA,
                stack, tag -> tag.putString("ResearchVariant", value));
        return stack;
    }

    private static GunSmithTableRecipe helmet(ResourceLocation id) {
        return recipe(id, new ItemStack(Items.LEATHER_HELMET), TAB);
    }

    private static GunSmithTableRecipe recipe(ResourceLocation id, ItemStack output, ResourceLocation tab) {
        return new GunSmithTableRecipe(new GunSmithTableResult(output, tab),
                new ArrayList<>(List.of(new GunSmithTableIngredient(Ingredient.of(Items.COBBLESTONE), 2))));
    }

    private static ResourceLocation id(String text) {
        return ResourceLocation.parse(text);
    }
}
