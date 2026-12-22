package com.gamergaming.taczweaponblueprints.event;

import net.neoforged.fml.common.EventBusSubscriber;

import com.gamergaming.taczweaponblueprints.TaCZWeaponBlueprints;
import com.gamergaming.taczweaponblueprints.network.NetworkHandler;
import com.gamergaming.taczweaponblueprints.resource.BlueprintDataManager;
import com.gamergaming.taczweaponblueprints.resource.research.BlueprintProgressionPolicyManager;
import com.gamergaming.taczweaponblueprints.villager.stock.StockPublicationCoordinator;
import com.gamergaming.taczweaponblueprints.resource.loot.BlueprintLootDataManager;
import com.gamergaming.taczweaponblueprints.resource.award.ResearchPointAwardDataManager;
import com.gamergaming.taczweaponblueprints.resource.research.BlueprintResearchDataManager;
import com.gamergaming.taczweaponblueprints.progression.ResearchPointAwardReconciliationScheduler;
import com.gamergaming.taczweaponblueprints.progression.ResearchPointPresentationService;
import com.gamergaming.taczweaponblueprints.progression.StartingBlueprintGrantService;

import net.neoforged.neoforge.event.AddReloadListenerEvent;
import net.neoforged.neoforge.event.OnDatapackSyncEvent;
import net.neoforged.bus.api.SubscribeEvent;

@EventBusSubscriber(modid = TaCZWeaponBlueprints.MODID, bus = EventBusSubscriber.Bus.GAME)
public final class BlueprintResourceEvents {
    private BlueprintResourceEvents() {
    }

    @SubscribeEvent
    public static void onAddReloadListeners(AddReloadListenerEvent event) {
        event.addListener(com.gamergaming.taczweaponblueprints.villager.trade.TradeDataManager.INSTANCE);
        event.addListener(BlueprintLootDataManager.INSTANCE);
        event.addListener(BlueprintResearchDataManager.INSTANCE);
        event.addListener(ResearchPointAwardDataManager.INSTANCE);
    }

    @SubscribeEvent
    public static void onDatapackSync(OnDatapackSyncEvent event) {
        // A null player indicates a server-wide datapack reload. TaCZ has finished
        // applying its resources by this point, so rebuild and publish one complete
        // catalog snapshot before synchronizing clients.
        if (event.getPlayer() != null) {
            return;
        }

        boolean catalogUpdated = BlueprintDataManager.SERVER.initialize(event.getPlayerList().getServer());
        if (!catalogUpdated && (!BlueprintResearchDataManager.INSTANCE.snapshot().definitions().isEmpty()
                || StockPublicationCoordinator.hasCommittedResearchDefinitions())) {
            // Abort before grants or player sync. The reload future restores the last committed inputs.
            throw new IllegalStateException("Could not publish research projects. "
                    + BlueprintProgressionPolicyManager.INSTANCE.lastFailure().orElse("Blueprint catalog unavailable"));
        }
        BlueprintResearchDataManager.INSTANCE.logActiveProfileAudit();
        if (catalogUpdated) {
            event.getRelevantPlayers().forEach(player -> {
                StartingBlueprintGrantService.applyConfiguredGrants(player);
                NetworkHandler.syncAllPlayerData(player);
                ResearchPointPresentationService.syncHelp(player);
                ResearchPointAwardReconciliationScheduler.schedule(player);
            });
        } else {
            // Catalog initialization publishes only a complete catalog map, but a
            // later evidence, automatic-placement, or policy stage may fail. Rebuild
            // every revision-coupled publication against the current complete map
            // before synchronizing players.
            boolean recovered = BlueprintDataManager.SERVER
                    .rebuildDerivedPublicationsFromRetainedCatalog();
            if (!recovered) {
                TaCZWeaponBlueprints.LOGGER.error(
                        "Unable to reconcile progression policy with the retained blueprint "
                                + "catalog; research remains fail-closed until a successful reload");
            }
            event.getRelevantPlayers().forEach(player -> {
                var grants = StartingBlueprintGrantService.applyConfiguredGrants(player);
                if (grants.changed()) {
                    NetworkHandler.syncPlayerRecipeData(player);
                } else {
                    NetworkHandler.syncJournalData(player);
                }
                ResearchPointPresentationService.syncHelp(player);
                ResearchPointAwardReconciliationScheduler.schedule(player);
            });
        }
    }
}
