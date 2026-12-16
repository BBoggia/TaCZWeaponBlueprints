package com.gamergaming.taczweaponblueprints.event;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;

import java.util.Set;
import java.util.Map;

import com.gamergaming.taczweaponblueprints.capabilities.PlayerRecipeData;
import com.gamergaming.taczweaponblueprints.capabilities.ResearchPointAwardLedger.ClaimKey;
import com.gamergaming.taczweaponblueprints.capabilities.ResearchPointAwardLedger.Mutation;
import com.gamergaming.taczweaponblueprints.capabilities.PlayerProgressValueMutation;
import com.gamergaming.taczweaponblueprints.capabilities.PlayerRecipeDataProvider;
import com.gamergaming.taczweaponblueprints.capabilities.IPlayerRecipeData;
import net.minecraftforge.common.util.LazyOptional;
import org.junit.jupiter.api.Test;

class CapabilityEventHandlerTest {
    // Plain JUnit lacks Forge's CapabilityToken transformer. Inspect the handle
    // returned by this provider without initializing ModCapabilities.
    private static LazyOptional<?> handleOf(PlayerRecipeDataProvider provider) throws ReflectiveOperationException {
        var field = PlayerRecipeDataProvider.class.getDeclaredField("optionalData");
        field.setAccessible(true);
        return (LazyOptional<?>) field.get(provider);
    }

    @Test
    void repeatedDimensionTransfersRetireHandlesButKeepLiveProgress() throws Exception {
        var provider = new PlayerRecipeDataProvider();
        var data = (IPlayerRecipeData) handleOf(provider).resolve().orElseThrow();
        data.addBlueprint("test:learned");
        data.addRecipe("test:recipe");
        data.applyArchivedFragmentMutation(PlayerProgressValueMutation.Request.commit("test:target", 0, 4));
        for (int hop = 1; hop <= 6; hop++) {
            data.setResearchPoints(hop);
            var saved = provider.serializeNBT();
            var old = handleOf(provider);
            provider.invalidate();
            var current = handleOf(provider);
            assertSame(data, current.resolve().orElseThrow());
            assertFalse(old.isPresent());
            assertEquals(saved, provider.serializeNBT());
        }
    }

    @Test
    void cloneCanReadSerializedProgressAfterProviderHandleWasInvalidated() throws Exception {
        var provider = new PlayerRecipeDataProvider();
        var handle = handleOf(provider);
        var original = (IPlayerRecipeData) handle.resolve().orElseThrow();
        original.setResearchPoints(137); original.addBlueprint("tacz:ak47");
        original.applyArchivedFragmentMutation(PlayerProgressValueMutation.Request.commit("tacz:m4a1", 0, 4));
        provider.invalidate();
        assertFalse(handle.isPresent(), "invalidated references must stay invalid");
        var caps = new net.minecraft.nbt.CompoundTag();
        caps.put("taczweaponblueprints:player_recipe_data", provider.serializeNBT());
        var player = new net.minecraft.nbt.CompoundTag(); player.put("ForgeCaps", caps);
        var clone = new PlayerRecipeData();
        CapabilityEventHandler.copySerializedRecipeData(player, clone);
        assertEquals(original.serializeNBT(), clone.serializeNBT());
        assertFalse(handle.isPresent(), "copying must not revive removed-player handles");
        original.setResearchPoints(0);
        assertEquals(137, clone.getResearchPoints());
    }

    @Test
    void missingSerializedCapabilityDoesNotClearDestination() {
        var clone = new PlayerRecipeData(); clone.setResearchPoints(137);
        CapabilityEventHandler.copySerializedRecipeData(new net.minecraft.nbt.CompoundTag(), clone);
        assertEquals(137, clone.getResearchPoints());
    }

    @Test
    void cloneCopiesAnIndependentLearnedRecipeSnapshot() {
        PlayerRecipeData original = new PlayerRecipeData();
        original.addRecipe("tacz:gun/ak47");
        original.addBlueprint("tacz:ak47");
        original.discoverBlueprint("tacz:m4a1");
        original.setResearchPoints(75);
        ClaimKey copiedClaim = ClaimKey.once(
                new net.minecraft.resources.ResourceLocation("test:copied_claim"));
        original.applyResearchPointTransaction(0, 100, Mutation.claim(copiedClaim));
        original.applyArchivedFragmentMutation(
                PlayerProgressValueMutation.Request.commit("test:fragment", 0, 6));
        original.applyProgressionCriterionMutation(
                PlayerProgressValueMutation.Request.commit("test:criterion", 0, 2));
        var analysis = new com.gamergaming.taczweaponblueprints.progression.analyzer.AnalysisFragmentCounts(1,2,3,4);
        original.applyAnalysisFragmentMutation(new com.gamergaming.taczweaponblueprints.capabilities.AnalysisFragmentMutation(
                PlayerProgressValueMutation.Operation.COMMIT, "removed:analysis", com.gamergaming.taczweaponblueprints.progression.analyzer.AnalysisFragmentCounts.EMPTY, analysis));
        PlayerRecipeData clone = new PlayerRecipeData();

        var caps = new net.minecraft.nbt.CompoundTag();
        caps.put("taczweaponblueprints:player_recipe_data", original.serializeNBT());
        var saved = new net.minecraft.nbt.CompoundTag(); saved.put("ForgeCaps", caps);
        CapabilityEventHandler.copySerializedRecipeData(saved, clone);
        original.addRecipe("tacz:gun/m4a1");
        original.clearResearchPointAwardLedger();
        original.clearArchivedBlueprintFragments();
        original.clearProgressionCriteria(); original.clearArchivedAnalysisFragments();

        assertEquals(Set.of("tacz:gun/ak47"), clone.getLearnedRecipes());
        assertEquals(Set.of("tacz:ak47"), clone.getLearnedBlueprints());
        assertEquals(Set.of("tacz:ak47", "tacz:m4a1"), clone.getDiscoveredBlueprints());
        assertEquals(75, clone.getResearchPoints());
        assertEquals(Set.of(copiedClaim), clone.getResearchPointAwardLedger().claims());
        assertEquals(Map.of("test:fragment", 6), clone.getArchivedBlueprintFragments());
        assertEquals(Map.of("test:criterion", 2), clone.getProgressionCriteria());
        assertEquals(Map.of("removed:analysis", analysis), clone.getArchivedAnalysisFragments());
        assertFalse(clone.hasRecipe("tacz:gun/m4a1"));
    }
}
