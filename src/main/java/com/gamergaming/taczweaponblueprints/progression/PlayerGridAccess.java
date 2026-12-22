package com.gamergaming.taczweaponblueprints.progression;

import java.util.*;
import com.gamergaming.taczweaponblueprints.init.ModConfigs;
import com.gamergaming.taczweaponblueprints.progression.project.*;
import com.gamergaming.taczweaponblueprints.research.catalog.*;
import com.gamergaming.taczweaponblueprints.resource.ResearchRecipeOutputs;
import com.gamergaming.taczweaponblueprints.resource.research.BlueprintProgressionPolicyManager;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.protocol.game.ClientboundContainerSetSlotPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.*;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.*;
import net.minecraft.world.level.GameRules;

/** Server-thread only. Vanilla selects and assembles the recipe and owns all item movement. */
public final class PlayerGridAccess {
    private PlayerGridAccess() {}

    private record Preview(ResearchCatalogPublication catalog, RecipeHolder<?> recipe, ProjectKnowledge knowledge,
            boolean enabled, boolean ready, BookWatch<RecipeHolder<?>> book, List<ItemStack> inputs) {}

    // When limited crafting refuses an otherwise matching recipe, vanilla leaves getRecipeUsed() null.
    // Resolve that candidate once on a grid change. Never treat it as authority for taking the result.
    record BookWatch<R>(boolean limited, R recipe, boolean unlocked) {
        static <R> BookWatch<R> capture(boolean limited, R used, java.util.function.Supplier<R> match,
                java.util.function.Predicate<R> known) {
            if (!limited) return new BookWatch<>(false, null, false);
            R candidate = used != null ? used : match.get();
            return new BookWatch<>(true, candidate, candidate != null && known.test(candidate));
        }

        boolean unchanged(boolean nowLimited, java.util.function.Predicate<R> known) {
            return limited == nowLimited && (recipe == null || unlocked == known.test(recipe));
        }
    }

    // Values must never hold players, menus or containers.
    private static final Map<AbstractContainerMenu, Preview> previews = new WeakHashMap<>();

    private static boolean supported(AbstractContainerMenu menu) {
        return menu.getClass() == InventoryMenu.class || menu.getClass() == CraftingMenu.class;
    }

    private static ResearchCatalogPublication restrictions() {
        return BlueprintProgressionPolicyManager.INSTANCE.gridRestrictions().orElse(null);
    }

    private static boolean ready(ResearchCatalogPublication catalog) {
        var manager = BlueprintProgressionPolicyManager.INSTANCE;
        var policy = manager.publication();
        return manager.catalogFor(policy).orElse(null) == catalog
                && policy.snapshot().matches(
                        com.gamergaming.taczweaponblueprints.resource.BlueprintDataManager.SERVER.catalogPublication().revision(),
                        com.gamergaming.taczweaponblueprints.resource.research.BlueprintResearchDataManager.INSTANCE.publication().revision())
                && !com.gamergaming.taczweaponblueprints.villager.stock.StockPublicationCoordinator.pending();
    }

    private static ProjectKnowledge knowledge(ServerPlayer player) {
        return ProjectService.data(player).map(data -> data.projects()).orElse(ProjectKnowledge.EMPTY);
    }

    private static boolean limited(ServerPlayer player) {
        return player.level().getGameRules().getBoolean(GameRules.RULE_LIMITED_CRAFTING);
    }

    public static void begin(AbstractContainerMenu menu, Player player, ResultContainer result) {
        if (player instanceof ServerPlayer && supported(menu) && (restrictions() != null || previews.containsKey(menu))) {
            // Vanilla clearing the result stack alone leaves the previous recipe in this container.
            result.setRecipeUsed(null);
            previews.remove(menu);
        }
    }

    /** Called after vanilla's recipe book and feature checks, before setItem and the slot packet. */
    public static boolean publish(AbstractContainerMenu menu, Player player, CraftingContainer grid,
            ResultContainer result, RecipeHolder<CraftingRecipe> hint) {
        if (!(player instanceof ServerPlayer server) || !supported(menu)) return true;
        var catalog = restrictions();
        if (catalog == null || grid.isEmpty()) return true;
        var used = result.getRecipeUsed();
        var rule = used == null ? null : catalog.grid().get(used.id());
        List<ItemStack> inputs = rule == null ? List.of() : new ArrayList<>(grid.getContainerSize());
        if (rule != null) for (int i = 0; i < grid.getContainerSize(); i++) inputs.add(grid.getItem(i).copy());
        var book = BookWatch.<RecipeHolder<?>>capture(limited(server), used,
                () -> server.level().getRecipeManager().getRecipeFor(
                        RecipeType.CRAFTING, grid.asCraftInput(), server.level(), hint).orElse(null),
                server.getRecipeBook()::contains);
        var preview = new Preview(catalog, used, rule == null ? null : knowledge(server),
                ModConfigs.BLUEPRINT.enableBlueprints.get(), ready(catalog), book, inputs);
        previews.put(menu, preview);
        if (used == null || allowed(server, grid, result, preview, false)) return true;
        result.setRecipeUsed(null);
        result.setItem(0, ItemStack.EMPTY);
        menu.setRemoteSlot(0, ItemStack.EMPTY);
        server.connection.send(new ClientboundContainerSetSlotPacket(menu.containerId, menu.incrementStateId(), 0, ItemStack.EMPTY));
        return false;
    }

    private static boolean allowed(ServerPlayer player, CraftingContainer grid, ResultContainer result,
            Preview preview, boolean taking) {
        var used = result.getRecipeUsed();
        if (used == null || used != preview.recipe() || !(used.value() instanceof CraftingRecipe recipe)) return false;
        var id = used.id();
        var catalog = preview.catalog();
        var rule = catalog.grid().get(id);
        if ((taking || rule != null) && player.level().getRecipeManager().byKey(id).orElse(null) != used) return false;
        if (rule == null && catalog.gridItems().isEmpty()) return true;
        if (!ResearchRecipeOutputs.supported(recipe)) return rule == null;
        var stack = recipe.getResultItem(player.level().registryAccess());
        var item = BuiltInRegistries.ITEM.getKey(stack.getItem());
        if (rule == null) return !ResearchRecipeOutputs.plain(stack) || !catalog.gridItems().contains(item);
        if (!ModConfigs.BLUEPRINT.enableBlueprints.get() && !rule.enforceWhenDisabled()) return true;
        var binding = catalog.bindings().get(id);
        if (!ready(catalog) || binding == null || !rule.output().equals(binding.output())
                || !rule.output().id().equals(item) || !ResearchRecipeOutputs.plain(stack)
                || !stack.isItemEnabled(player.level().enabledFeatures())
                || !binding.output().equals(knowledge(player).permissions().get(binding.unlock().id()))) return false;
        if (!taking) return true;
        if (limited(player) && !player.getRecipeBook().contains(used)) return false;
        if (!ItemStack.matches(stack, result.getItem(0)) || preview.inputs().size() != grid.getContainerSize()) return false;
        for (int i = 0; i < grid.getContainerSize(); i++)
            if (!ItemStack.matches(preview.inputs().get(i), grid.getItem(i))) return false;
        return recipe.matches(grid.asCraftInput(), player.level());
    }

    /** Guard both a click (including item overrides) and each iteration of quickMoveStack. */
    public static boolean transfer(AbstractContainerMenu menu, Player player) {
        if (!(player instanceof ServerPlayer server) || !supported(menu)) return true;
        var catalog = restrictions();
        if (catalog == null && (previews.isEmpty() || !previews.containsKey(menu))) return true;
        var result = (ResultContainer) menu.getSlot(0).container;
        if (result.getItem(0).isEmpty()) return true;
        var grid = (CraftingContainer) menu.getSlot(1).container;
        var preview = previews.get(menu);
        if (server.containerMenu != menu) return false;
        if (preview != null && preview.catalog() == catalog && allowed(server, grid, result, preview, true)) return true;
        menu.slotsChanged(grid);
        menu.sendAllDataToRemote();
        return false;
    }

    public static void tick(ServerPlayer player) {
        var menu = player.containerMenu;
        if (!supported(menu)) return;
        var catalog = restrictions();
        if (catalog == null && previews.isEmpty()) return;
        var preview = previews.get(menu);
        if (catalog == null && preview == null) return;
        if (preview != null && preview.catalog() == catalog
                && preview.enabled() == ModConfigs.BLUEPRINT.enableBlueprints.get()
                && preview.ready() == ready(catalog)
                && preview.book().unchanged(limited(player), player.getRecipeBook()::contains)
                && (preview.knowledge() == null || preview.knowledge() == knowledge(player))) return;
        var grid = (CraftingContainer) menu.getSlot(1).container;
        if (!grid.isEmpty() || preview != null) menu.slotsChanged(grid);
    }
}
