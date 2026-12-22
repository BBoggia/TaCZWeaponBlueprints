package com.gamergaming.taczweaponblueprints.mixin;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Dynamic;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.gamergaming.taczweaponblueprints.TaCZWeaponBlueprints;
import com.gamergaming.taczweaponblueprints.client.BlueprintRecipeFilter;
import com.gamergaming.taczweaponblueprints.client.ClientCraftingAccessState;
import com.gamergaming.taczweaponblueprints.client.CraftingFeedback;
import com.gamergaming.taczweaponblueprints.client.IBlueprintRecipeScreen;
import com.gamergaming.taczweaponblueprints.client.MagazineWorkbenchTabs;
import com.gamergaming.taczweaponblueprints.init.ModAttachments;
import com.gamergaming.taczweaponblueprints.init.ModConfigs;
import com.gamergaming.taczweaponblueprints.network.CraftingAccessRequestPacket;
import com.tacz.guns.client.gui.GunSmithTableScreen;
import com.tacz.guns.crafting.GunSmithTableRecipe;
import com.tacz.guns.resource.pojo.data.block.TabConfig;
import com.tacz.guns.resource.pojo.data.block.BlockData;
import com.tacz.guns.resource.index.CommonBlockIndex;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Inventory;

@Mixin(GunSmithTableScreen.class)
public abstract class GunSmithTableScreenMixin
        extends AbstractContainerScreen<com.tacz.guns.inventory.GunSmithTableMenu>
        implements IBlueprintRecipeScreen {
    @Unique
    private static final int taczweaponblueprints$DIAGNOSTIC_SAMPLE_LIMIT = 8;

    protected GunSmithTableScreenMixin(
            com.tacz.guns.inventory.GunSmithTableMenu menu,
            Inventory inventory,
            Component title) {
        super(menu, inventory, title);
    }

    @Unique
    private boolean taczweaponblueprints$lastEnabled;

    @Unique
    private Set<String> taczweaponblueprints$lastLearnedRecipes = Set.of();

    @Unique
    private long taczweaponblueprints$lastCraftingAccessRevision = Long.MIN_VALUE;

    @Unique
    private long taczweaponblueprints$lastDiagnosticAccessRevision = Long.MIN_VALUE;

    /**
     * Network snapshots can arrive back-to-back on the client thread. Defer
     * their shared UI rebuild to the next render pass so one packet burst
     * produces one widget rebuild rather than repeatedly rebuilding the same
     * screen.
     */
    @Unique
    private boolean taczweaponblueprints$recipeRefreshQueued;

    @Unique
    private boolean taczweaponblueprints$rebuildingRecipes;

    @Shadow(remap = false)
    @Final
    private Map<ResourceLocation, List<ResourceLocation>> recipes;

    @Shadow(remap = false)
    @Final
    private LinkedHashMap<ResourceLocation, TabConfig> recipeKeys;

    @Shadow(remap = false)
    private List<ResourceLocation> selectedRecipeList;

    @Shadow(remap = false)
    private com.tacz.guns.client.gui.components.GunPackList filterList;

    @Shadow(remap = false)
    private List<net.minecraft.util.FormattedCharSequence> emptyByHandFilterMessage;

    @Unique
    private boolean taczweaponblueprints$filtersActive;

    @Unique
    private final CraftingFeedback.Wait taczweaponblueprints$accessWait = new CraftingFeedback.Wait();

    @Unique
    private boolean taczweaponblueprints$accessTimedOut;

    @Shadow(remap = false)
    private net.minecraft.world.item.crafting.RecipeHolder<GunSmithTableRecipe> selectedRecipe;

    @Shadow(remap = false)
    private ResourceLocation selectedType;

    @ModifyArg(method = "init", at = @At(value = "INVOKE",
            target = "Lcom/tacz/guns/client/gui/components/GunPackList;<init>(Lnet/minecraft/client/Minecraft;IIIIILjava/util/Map;Lcom/tacz/guns/client/gui/GunSmithTableScreen;)V", remap = false),
            index = 6, require = 1, allow = 1)
    private Map<ResourceLocation, List<ResourceLocation>> taczweaponblueprints$magazineNamespace(
            Map<ResourceLocation, List<ResourceLocation>> recipes) {
        var sources = MagazineWorkbenchTabs.namespaceScaffold(this.menu.getBlockId(), recipes);
        this.taczweaponblueprints$packNamespaces = taczweaponblueprints$namespaces(sources);
        return sources;
    }

    @Unique
    private static Set<String> taczweaponblueprints$namespaces(Map<ResourceLocation, List<ResourceLocation>> sources) {
        return sources.values().stream().flatMap(List::stream)
                .map(ResourceLocation::getNamespace).collect(java.util.stream.Collectors.toUnmodifiableSet());
    }

    @Unique
    private Set<String> taczweaponblueprints$packNamespaces = Set.of();

    @Unique
    private boolean taczweaponblueprints$packRefreshQueued;

    @Shadow(remap = false)
    private void classifyRecipes() {
        throw new AssertionError();
    }

    @Override
    public void taczweaponblueprints$recipesReloaded() {
        this.taczweaponblueprints$packRefreshQueued = true;
        taczweaponblueprints$refreshRecipes();
    }

    @Unique
    private void taczweaponblueprints$refreshPackChoices() {
        // TaCZ populates its pack checkboxes only on first init. Classify as on
        // first open, before a stale namespace selection can hide a new pack.
        var previous = this.filterList;
        this.filterList = null;
        classifyRecipes();
        var sources = MagazineWorkbenchTabs.namespaceScaffold(this.menu.getBlockId(), this.recipes);
        if (this.taczweaponblueprints$packNamespaces.equals(taczweaponblueprints$namespaces(sources))) {
            this.filterList = previous;
        }
        // Otherwise init builds a fresh filter from the current native recipes.
    }

    @Dynamic("TaCZ 1.2.0 classifyRecipes block-index callback")
    @SuppressWarnings("target")
    @Redirect(method = "lambda$classifyRecipes$0(Lnet/minecraft/resources/ResourceLocation;Ljava/util/Map;Ljava/util/Map;Lcom/tacz/guns/resource/index/CommonBlockIndex;)V",
            at = @At(value = "INVOKE", target = "Lcom/tacz/guns/resource/pojo/data/block/BlockData;getTabs()Ljava/util/List;", remap = false),
            require = 1, allow = 1, remap = false)
    private static List<TabConfig> taczweaponblueprints$magazineTabs(BlockData data,
            ResourceLocation blockId, Map<ResourceLocation, List<ResourceLocation>> recipes,
            Map<ResourceLocation, TabConfig> recipeKeys, CommonBlockIndex index) {
        return MagazineWorkbenchTabs.forWorkbench(blockId, data.getTabs());
    }

    @Override
    public void taczweaponblueprints$refreshRecipes() {
        // Drop the selected output immediately. The widget rebuild is deferred
        // to the next render pass, but stale access must not remain actionable
        // during that short interval.
        this.selectedRecipe = null;
        this.selectedRecipeList = new java.util.ArrayList<>();
        this.taczweaponblueprints$recipeRefreshQueued = true;
    }

    // This native call follows classifyRecipes, including every add-on callback.
    // Filtering here does not depend on ordering between injections at its RETURN.
    @Inject(method = "updateSelectedRecipeAfterFiltering", at = @At("HEAD"), remap = false)
    private void filterRecipesByLearnedBlueprints(CallbackInfo ci) {
        boolean enabled = ModConfigs.BLUEPRINT.enableBlueprints.get();
        Set<String> learnedRecipes = taczweaponblueprints$getLearnedRecipes();
        this.taczweaponblueprints$lastEnabled = enabled;
        this.taczweaponblueprints$lastLearnedRecipes = learnedRecipes;
        ClientCraftingAccessState.Snapshot access = ClientCraftingAccessState.snapshot(
                this.menu.containerId, this.menu);
        this.taczweaponblueprints$lastCraftingAccessRevision = access.revision();
        taczweaponblueprints$logRecipeDiagnostics(access, enabled, learnedRecipes);
        this.taczweaponblueprints$filtersActive = filterList != null && CraftingFeedback.filtersActive(
                filterList.getSearchText(), filterList.namespaceList(), this.taczweaponblueprints$packNamespaces);
        BlueprintRecipeFilter.Result filtered = BlueprintRecipeFilter.filterForCraftingAccessState(
                this.recipes,
                this.recipeKeys,
                learnedRecipes,
                access.receivedForMode(enabled),
                access.allowedRecipeIds(),
                access.unrestrictedCrafting(enabled),
                this.selectedType);
        this.selectedType = filtered.selectedType();
        this.selectedRecipeList = filtered.selectedRecipeList();

        if (this.selectedRecipe != null) {
            String selectedRecipeId = this.selectedRecipe.id().toString();
            if (!BlueprintRecipeFilter.isVisibleForCraftingAccessState(
                    selectedRecipeId,
                    learnedRecipes,
                    access.receivedForMode(enabled),
                    access.allowedRecipeIds(),
                    access.unrestrictedCrafting(enabled))) {
                this.selectedRecipe = null;
            }
        }
    }

    @Unique
    private void taczweaponblueprints$logRecipeDiagnostics(
            ClientCraftingAccessState.Snapshot access,
            boolean blueprintsEnabled,
            Set<String> learnedRecipes) {
        if (access.revision() == this.taczweaponblueprints$lastDiagnosticAccessRevision) {
            return;
        }
        this.taczweaponblueprints$lastDiagnosticAccessRevision = access.revision();

        TreeSet<String> nativeRecipeIds = new TreeSet<>();
        this.recipes.values().forEach(recipeIds -> recipeIds.stream()
                .map(ResourceLocation::toString)
                .forEach(nativeRecipeIds::add));
        TreeSet<String> allowedRecipeIds = new TreeSet<>(access.allowedRecipeIds());
        TreeSet<String> overlap = new TreeSet<>(nativeRecipeIds);
        overlap.retainAll(allowedRecipeIds);
        TreeSet<String> allowedWithoutNative = new TreeSet<>(allowedRecipeIds);
        allowedWithoutNative.removeAll(nativeRecipeIds);
        TreeSet<String> nativeWithoutAllowed = new TreeSet<>(nativeRecipeIds);
        nativeWithoutAllowed.removeAll(allowedRecipeIds);
        TreeSet<String> learnedNative = new TreeSet<>(nativeRecipeIds);
        learnedNative.retainAll(learnedRecipes);

        String workstation = access.accessIdentity()
                .map(identity -> identity.workstationId().toString())
                .orElse("unavailable");
        String workstationTier = access.accessIdentity()
                .map(identity -> identity.workstationTier().name())
                .orElse("unavailable");
        boolean bypassTier = access.accessIdentity()
                .map(identity -> identity.bypassTier())
                .orElse(false);
        TaCZWeaponBlueprints.LOGGER.info(
                "Workbench recipe diagnostics [client]: container={}, workstation={}, tier={}, "
                        + "blueprintsEnabled={}, accessRevision={}, request={}, snapshot={}, "
                        + "received={}, status={}, unrestricted={}, bypassTier={}, groups={}, "
                        + "nativeRecipes={}, learnedRecipes={}, learnedNative={}, serverAllowed={}, "
                        + "overlap={}, allowedWithoutNative={}, nativeWithoutAllowed={}, "
                        + "groupSample={}, nativeSample={}, allowedSample={}, overlapSample={}, "
                        + "allowedWithoutNativeSample={}",
                this.menu.containerId,
                workstation,
                workstationTier,
                blueprintsEnabled,
                access.revision(),
                access.requestId(),
                access.snapshotId(),
                access.receivedForMode(blueprintsEnabled),
                access.status(),
                access.unrestrictedCrafting(blueprintsEnabled),
                bypassTier,
                this.recipes.size(),
                nativeRecipeIds.size(),
                learnedRecipes.size(),
                learnedNative.size(),
                allowedRecipeIds.size(),
                overlap.size(),
                allowedWithoutNative.size(),
                nativeWithoutAllowed.size(),
                taczweaponblueprints$diagnosticSample(this.recipes.keySet()),
                taczweaponblueprints$diagnosticSample(nativeRecipeIds),
                taczweaponblueprints$diagnosticSample(allowedRecipeIds),
                taczweaponblueprints$diagnosticSample(overlap),
                taczweaponblueprints$diagnosticSample(allowedWithoutNative));
    }

    @Unique
    private static List<String> taczweaponblueprints$diagnosticSample(Iterable<?> values) {
        List<String> result = new ArrayList<>();
        for (Object value : values) {
            if (result.size() >= taczweaponblueprints$DIAGNOSTIC_SAMPLE_LIMIT) {
                break;
            }
            result.add(String.valueOf(value));
        }
        return List.copyOf(result);
    }

    @Inject(method = "init", at = @At("RETURN"))
    private void requestCraftingAccess(CallbackInfo ci) {
        long requestId = ClientCraftingAccessState.beginRequest(menu.containerId, menu);
        if (requestId > 0L) {
            net.neoforged.neoforge.network.PacketDistributor.sendToServer(
                    new CraftingAccessRequestPacket(menu.containerId, requestId));
        }
    }

    @Inject(method = "render", at = @At("HEAD"))
    private void refreshRecipesWhenUnlockStateChanges(
            GuiGraphics graphics,
            int mouseX,
            int mouseY,
            float partialTick,
            CallbackInfo ci) {
        boolean enabled = ModConfigs.BLUEPRINT.enableBlueprints.get();
        Set<String> learnedRecipes = taczweaponblueprints$getLearnedRecipes();
        var access = ClientCraftingAccessState.snapshot(menu.containerId, menu);
        long accessRevision = access.revision();
        long now = System.nanoTime();
        taczweaponblueprints$accessTimedOut = taczweaponblueprints$accessWait.timedOut(access, enabled, now);
        long retryRequestId = ClientCraftingAccessState.retryRequestIfTimedOut(
                menu.containerId, menu, now);
        if (retryRequestId > 0L) {
            net.neoforged.neoforge.network.PacketDistributor.sendToServer(
                    new CraftingAccessRequestPacket(menu.containerId, retryRequestId));
        }
        if (enabled != this.taczweaponblueprints$lastEnabled
                || !learnedRecipes.equals(this.taczweaponblueprints$lastLearnedRecipes)
                || accessRevision != taczweaponblueprints$lastCraftingAccessRevision) {
            this.taczweaponblueprints$recipeRefreshQueued = true;
        }
        taczweaponblueprints$rebuildRecipesIfQueued();
    }

    @Unique
    private void taczweaponblueprints$rebuildRecipesIfQueued() {
        if (!this.taczweaponblueprints$recipeRefreshQueued
                || this.taczweaponblueprints$rebuildingRecipes) {
            return;
        }
        this.taczweaponblueprints$recipeRefreshQueued = false;
        this.taczweaponblueprints$rebuildingRecipes = true;
        try {
            if (this.taczweaponblueprints$packRefreshQueued) {
                this.taczweaponblueprints$packRefreshQueued = false;
                taczweaponblueprints$refreshPackChoices();
            }
            this.rebuildWidgets();
        } finally {
            this.taczweaponblueprints$rebuildingRecipes = false;
        }
    }

    @Unique
    private static Set<String> taczweaponblueprints$getLearnedRecipes() {
        LocalPlayer player = Minecraft.getInstance().player;
        return player == null
                ? Set.of()
                : ModAttachments.recipeData(player)
                        .map(recipeData -> Set.copyOf(recipeData.getLearnedRecipes()))
                        .orElse(Set.of());
    }

    @Inject(method = "render", at = @At("TAIL"))
    private void renderEmptyRecipeState(
            GuiGraphics graphics,
            int mouseX,
            int mouseY,
            float partialTick,
            CallbackInfo ci) {
        if (this.selectedRecipeList == null || this.selectedRecipeList.isEmpty()) {
            // TaCZ already shows a message and a working clear button for the held-item filter.
            if (!emptyByHandFilterMessage.isEmpty()) return;
            int xPos = ((IAbstractContainerScreenAccessor) this).getLeftPos() + 191;
            int yPos = ((IAbstractContainerScreenAccessor) this).getTopPos() + 116;
            Font font = Minecraft.getInstance().font;
            ClientCraftingAccessState.Snapshot access = ClientCraftingAccessState.snapshot(
                    menu.containerId, menu);
            boolean enabled = ModConfigs.BLUEPRINT.enableBlueprints.get();
            LocalPlayer player = Minecraft.getInstance().player;
            boolean heldGunMagazines = access.availableForMode(enabled)
                    && com.gamergaming.taczweaponblueprints.compat.magazines
                    .MagazineCraftingAccess.AMMO_WORKBENCH.equals(this.menu.getBlockId())
                    && MagazineWorkbenchTabs.supported(this.menu.getBlockId()) && player != null
                    && player.getMainHandItem().getItem() instanceof com.tacz.guns.api.item.IGun;
            CraftingFeedback feedback = CraftingFeedback.forEmptyList(
                    access, enabled, taczweaponblueprints$filtersActive, heldGunMagazines,
                    taczweaponblueprints$accessTimedOut);
            // The native recipe well is 96 x 103 GUI pixels. Leave a margin around the text.
            var reason = font.split(Component.translatable(feedback.reasonKey()), 88);
            var advice = feedback.showAdvice()
                    ? font.split(Component.translatable(feedback.adviceKey()), 88)
                    : java.util.List.<net.minecraft.util.FormattedCharSequence>of();
            int lineHeight = font.lineHeight + 1;
            int textHeight = (reason.size() + advice.size()) * lineHeight + (advice.isEmpty() ? 0 : 4);
            int y = yPos - Math.min(46, textHeight / 2);
            graphics.fill(xPos - 48, yPos - 51, xPos + 48, yPos + 51, 0xFF20282E);
            for (var line : reason) {
                if (y + font.lineHeight > yPos + 49) return;
                graphics.drawString(font, line, xPos - font.width(line) / 2, y, 0xFFFFDA81, false);
                y += lineHeight;
            }
            y += 4;
            for (var line : advice) {
                if (y + font.lineHeight > yPos + 49) return;
                graphics.drawString(font, line, xPos - font.width(line) / 2, y, 0xFFE4EDF1, false);
                y += lineHeight;
            }
        }
    }

    @Inject(method = "getSelectedRecipe", at = @At("HEAD"), cancellable = true, remap = false)
    private void handleEmptyRecipeSelection(
            ResourceLocation recipeId,
            CallbackInfoReturnable<net.minecraft.world.item.crafting.RecipeHolder<GunSmithTableRecipe>> cir) {
        ClientCraftingAccessState.Snapshot access = ClientCraftingAccessState.snapshot(
                menu.containerId, menu);
        boolean enabled = ModConfigs.BLUEPRINT.enableBlueprints.get();
        if (recipeId == null || !access.allows(recipeId.toString(), enabled)) {
            cir.setReturnValue(null);
        }
    }
}
