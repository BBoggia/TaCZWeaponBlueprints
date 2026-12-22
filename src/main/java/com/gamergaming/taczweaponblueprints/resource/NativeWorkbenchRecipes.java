package com.gamergaming.taczweaponblueprints.resource;

import com.gamergaming.taczweaponblueprints.compat.LesRaisinsMelee;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.Optional;
import com.gamergaming.taczweaponblueprints.research.catalog.*;
import com.tacz.guns.resource.CommonAssetsManager;
import java.util.TreeSet;
import java.util.function.Function;
import java.util.function.Predicate;

import com.gamergaming.taczweaponblueprints.TaCZWeaponBlueprints;
import com.gamergaming.taczweaponblueprints.capabilities.PlayerProgressionLimits;
import com.gamergaming.taczweaponblueprints.compat.magazines.TaCZMagazinesAdapter;
import com.tacz.guns.api.DefaultAssets;
import com.tacz.guns.api.item.IAmmo;
import com.tacz.guns.api.item.IAmmoBox;
import com.tacz.guns.api.item.IAttachment;
import com.tacz.guns.api.item.IGun;
import com.tacz.guns.config.sync.SyncConfig;
import com.tacz.guns.crafting.GunSmithTableRecipe;
import com.tacz.guns.inventory.GunSmithTableMenu;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.RecipeManager;

/**
 * Server-only, revision-scoped evidence for third-party TaCZ recipes with ordinary
 * item results. Absence from the blueprint catalog is never itself an exemption.
 */
public final class NativeWorkbenchRecipes {
    public static final NativeWorkbenchRecipes EMPTY = new NativeWorkbenchRecipes(Map.of());
    private final Map<ResourceLocation, Entry> entries;

    private NativeWorkbenchRecipes(Map<ResourceLocation, Entry> entries) {
        this.entries = Map.copyOf(entries);
    }

    private record Cost(Ingredient ingredient, int count) {}

    private record Entry(int slot, GunSmithTableRecipe source, ResourceLocation tab,
            ItemStack output, List<Cost> costs, net.minecraft.core.component.DataComponentPatch meleePatch) {
        private boolean matchesOutput(ItemStack live) {
            if (meleePatch == null) return ItemStack.matches(output, live);
            // LesRaisins initializes durability on copy. Compare the original recipe components
            // exactly, including any explicit damage, without normalizing or modifying the source.
            return live != null && output.getItem() == live.getItem() && output.getCount() == live.getCount()
                    && meleePatch.equals(live.getComponentsPatch());
        }

        boolean matches(GunSmithTableRecipe current) {
            if (current != source || !tab.equals(current.getTab())
                    || !matchesOutput(current.getOutput())
                    || current.getInputs().size() != costs.size()) return false;
            for (int i = 0; i < costs.size(); i++) {
                var input = current.getInputs().get(i);
                Cost cost = costs.get(i);
                if (input.getIngredient() != cost.ingredient() || input.getCount() != cost.count()) return false;
            }
            return true;
        }
    }

    /** Called in catalog order so a full packet budget never depends on player knowledge. */
    static final class Builder {
        private final Map<ResourceLocation, Entry> entries = new LinkedHashMap<>();

        // Definitions load independently of the TaCZ catalog. Stage sources without assigning fallback access.
        boolean stage(ResourceLocation id, GunSmithTableRecipe recipe) {
            if (id == null || reserved(id) || id.toString().length() > PlayerProgressionLimits.MAX_RESOURCE_ID_LENGTH
                    || recipe == null || recipe.getClass() != GunSmithTableRecipe.class
                    || recipe.getTab() == null || TaCZMagazinesAdapter.MAGAZINE_TAB.equals(recipe.getTab())
                    || recipe.getInputs() == null || recipe.getInputs().isEmpty()
                    || entries.size() >= PlayerProgressionLimits.MAX_IDS_PER_COLLECTION) return false;
            ItemStack output = recipe.getOutput();
            if (output == null || output.isEmpty() || output.getItem() instanceof IGun
                    || output.getItem() instanceof IAmmo || output.getItem() instanceof IAttachment
                    || output.getItem() instanceof IAmmoBox) return false;
            var itemId = BuiltInRegistries.ITEM.getKey(output.getItem());
            if (itemId == null || reserved(itemId) || BuiltInRegistries.ITEM.get(itemId) != output.getItem()) return false;
            for (var input : recipe.getInputs()) {
                if (input == null || input.getCount() <= 0 || input.getIngredient() == null
                        || input.getIngredient().isEmpty() || input.getIngredient().getItems().length == 0) return false;
            }
            var costs = recipe.getInputs().stream().map(input -> new Cost(input.getIngredient(), input.getCount())).toList();
            var patch = ResearchUnlockDefinition.MELEE.equals(itemId) ? output.getComponentsPatch() : null;
            return entries.putIfAbsent(id, new Entry(entries.size(), recipe, recipe.getTab(), output.copy(), costs, patch)) == null;
        }

        private static boolean reserved(ResourceLocation id) {
            return switch (id.getNamespace()) {
                case "tacz", TaCZWeaponBlueprints.MODID, TaCZMagazinesAdapter.MOD_ID -> true;
                default -> false;
            };
        }

        NativeWorkbenchRecipes build() {
            return entries.isEmpty() ? EMPTY : new NativeWorkbenchRecipes(entries);
        }
    }

    /** The same guarded sources back managed and ordinary recipes. Capture alone grants no exemption. */
    public Map<ResourceLocation, WorkbenchRoute> routes(RecipeManager manager, boolean includeStations) {
        var routes = new java.util.TreeMap<ResourceLocation, WorkbenchRoute>();
        var assets = includeStations ? CommonAssetsManager.getInstance() : null;
        entries.forEach((id, entry) -> {
            var stack = entry.output();
            var item = BuiltInRegistries.ITEM.getKey(stack.getItem());
            var stations = new TreeSet<ResourceLocation>();
            if (assets != null) for (var block : assets.getAllBlocks()) {
                if (stationAllows(block.getKey(), id, entry.tab())) stations.add(block.getKey());
            }
            var tags = stack.getTags().map(tag -> tag.location()).collect(java.util.stream.Collectors.toSet());
            var identity = entry.matches(current(manager, id)) ? identify(stack) : Optional.<RecipeBinding.Output>empty();
            routes.put(id, new WorkbenchRoute(item, identity, tags, stations));
        });
        return Map.copyOf(routes);
    }

    static Optional<RecipeBinding.Output> identify(ItemStack stack) {
        if (stack.isEmpty()) return Optional.empty();
        var item = BuiltInRegistries.ITEM.getKey(stack.getItem());
        if (ResearchUnlockDefinition.MELEE.equals(item))
            return LesRaisinsMelee.identify(stack).map(id -> new RecipeBinding.Output(item, id));
        if (stack.getComponentsPatch().isEmpty()) return Optional.of(new RecipeBinding.Output(ResearchUnlockDefinition.CUSTOM, item));
        var custom = stack.get(net.minecraft.core.component.DataComponents.CUSTOM_DATA);
        if (custom == null || stack.getComponentsPatch().size() != 1) return Optional.empty();
        var payload = custom.copyTag();
        // Only the dedicated marker has defined identity semantics. Never infer a variant from lore or a name.
        String variant = payload.getString("ResearchVariant");
        if (payload.size() != 1 || !variant.matches("[a-z0-9_.-]{1,64}")) return Optional.empty();
        String id = item + "/" + variant;
        if (id.length() > PlayerProgressionLimits.MAX_RESOURCE_ID_LENGTH) return Optional.empty();
        return Optional.of(new RecipeBinding.Output(ResearchUnlockDefinition.VARIANT, ResourceLocation.tryParse(id)));
    }

    private static boolean stationAllows(ResourceLocation station, ResourceLocation recipe, ResourceLocation tab) {
        try {
            var block = WorkbenchIndexes.lookup(station).orElse(null);
            if (block == null || block.getData().getTabs().stream().noneMatch(t -> tab.equals(t.id()))) return false;
            return DefaultAssets.DEFAULT_BLOCK_ID.equals(station) && !SyncConfig.ENABLE_TABLE_FILTER.get()
                    || block.getFilter() == null || block.getFilter().contains(recipe);
        } catch (RuntimeException invalidStation) {
            return false;
        }
    }

    public boolean currentMelee(ResourceLocation recipe, ResourceLocation expected) {
        var entry = entries.get(recipe);
        return entry != null && LesRaisinsMelee.identify(entry.output()).filter(expected::equals).isPresent();
    }

    public boolean contains(ResourceLocation id) {
        return entries.containsKey(id);
    }

    /** The menu caches its filter at open time. Also respect a stricter live filter after reload. */
    public static boolean selectable(GunSmithTableMenu menu, RecipeManager manager, ResourceLocation id) {
        return currentFilterAllows(menu, id) && canSelect(menu, manager, id);
    }

    private static boolean canSelect(GunSmithTableMenu menu, RecipeManager manager, ResourceLocation id) {
        try {
            return menu.canSelectRecipe(id, manager);
        } catch (RuntimeException malformedFilter) {
            // Skip only the affected entry, including during a live pack refresh.
            return false;
        }
    }

    /** Also enforce newly restricted IDs when blueprint progression is disabled. */
    public static boolean currentFilterAllows(GunSmithTableMenu menu, ResourceLocation id) {
        try {
            var index = WorkbenchIndexes.lookup(menu.getBlockId()).orElse(null);
            if (index == null) return false;
            boolean filterEnabled = !DefaultAssets.DEFAULT_BLOCK_ID.equals(menu.getBlockId())
                    || SyncConfig.ENABLE_TABLE_FILTER.get();
            return !filterEnabled || index.getFilter() == null || index.getFilter().contains(id);
        } catch (RuntimeException malformedFilter) {
            return false;
        }
    }

    public static GunSmithTableRecipe current(RecipeManager manager, ResourceLocation id) {
        var holder = manager.byKey(id).orElse(null);
        return holder != null && id.equals(holder.id()) && holder.value() instanceof GunSmithTableRecipe table
                ? table : null;
    }

    public boolean allows(ResourceLocation id, int reservedSlots, Function<ResourceLocation, GunSmithTableRecipe> current,
            Predicate<ResourceLocation> selectable) {
        var entry = entries.get(id);
        if (entry == null || reservedSlots < 0
                || entry.slot() >= PlayerProgressionLimits.MAX_IDS_PER_COLLECTION - reservedSlots) return false;
        try {
            return entry.matches(current.apply(id)) && selectable.test(id);
        } catch (RuntimeException invalidRecipe) {
            // A malformed third-party recipe or filter cannot authorize a craft or hide other entries.
            return false;
        }
    }

    public Set<ResourceLocation> allowedIds(int reservedSlots, Function<ResourceLocation, GunSmithTableRecipe> current,
            Predicate<ResourceLocation> selectable) {
        if (entries.isEmpty()) return Set.of();
        var allowed = new TreeSet<ResourceLocation>();
        for (var id : entries.keySet()) {
            if (allows(id, reservedSlots, current, selectable)) allowed.add(id);
        }
        return allowed;
    }
}
