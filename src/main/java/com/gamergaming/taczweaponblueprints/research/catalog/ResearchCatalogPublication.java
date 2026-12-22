package com.gamergaming.taczweaponblueprints.research.catalog;

import java.util.*;
import net.minecraft.resources.ResourceLocation;

/** All indexes belong to one successful policy revision. This is metadata, never a crafting authorization. */
public final class ResearchCatalogPublication {
    private final Map<ResourceLocation, ResearchUnlockDefinition> managed;
    private final Map<ResourceLocation, ResearchUnlockDefinition> grid;
    private final Set<ResourceLocation> gridItems;
    private final Set<UnlockKey> activePermissions;
    private final long revision;
    private final ResourceLocation activeProfile;
    private final Map<ResourceLocation, ResolvedResearchCatalog> profiles;
    private final Map<ResourceLocation, RecipeBinding> bindings;
    private final Map<UnlockKey, RecipeBinding.Output> meanings;
    private final Map<UnlockKey, RecipeBinding> canonical;
    private final Map<UnlockKey, String> unavailable;

    ResearchCatalogPublication(long revision, ResourceLocation activeProfile,
            Map<ResourceLocation, ResolvedResearchCatalog> profiles, Map<ResourceLocation, RecipeBinding> bindings,
            Map<UnlockKey, RecipeBinding.Output> meanings, Map<UnlockKey, String> unavailable,
            Map<ResourceLocation, ResearchUnlockDefinition> managed) {
        this.managed = Map.copyOf(managed);
        var routes = new HashMap<ResourceLocation, ResearchUnlockDefinition>();
        var items = new HashSet<ResourceLocation>();
        managed.forEach((id, rule) -> {
            if (rule.grid()) {
                routes.put(id, rule);
                if (rule.recipes().isEmpty()) items.add(rule.output().id());
            }
        });
        this.grid = Map.copyOf(routes);
        this.gridItems = Set.copyOf(items);
        var permissions = new HashSet<UnlockKey>();
        for (var binding : bindings.values())
            if (binding.unlock().type() == UnlockKey.Type.PERMISSION) permissions.add(binding.unlock());
        this.activePermissions = Set.copyOf(permissions);
        if (revision <= 0) throw new IllegalArgumentException("Invalid research catalog revision");
        this.revision = revision;
        this.activeProfile = Objects.requireNonNull(activeProfile);
        this.profiles = Collections.unmodifiableMap(new LinkedHashMap<>(profiles));
        this.bindings = Collections.unmodifiableMap(new LinkedHashMap<>(bindings));
        this.meanings = Map.copyOf(meanings);
        var canonical = new HashMap<UnlockKey, RecipeBinding>();
        for (var binding : bindings.values()) {
            if (binding.canonical()) canonical.put(binding.unlock(), binding);
        }
        this.canonical = Map.copyOf(canonical);
        this.unavailable = Collections.unmodifiableMap(new LinkedHashMap<>(unavailable));
    }

    public Map<ResourceLocation, ResearchUnlockDefinition> managed() { return managed; }

    public Map<ResourceLocation, ResearchUnlockDefinition> grid() { return grid; }
    public Set<ResourceLocation> gridItems() { return gridItems; }

    public long revision() { return revision; }
    public ResourceLocation activeProfile() { return activeProfile; }
    public Optional<ResolvedResearchCatalog> active() { return Optional.ofNullable(profiles.get(activeProfile)); }
    public Map<ResourceLocation, ResolvedResearchCatalog> profiles() { return profiles; }
    public Map<ResourceLocation, RecipeBinding> bindings() { return bindings; }
    public Map<UnlockKey, String> unavailable() { return unavailable; }
    public Optional<RecipeBinding> canonical(UnlockKey key) { return Optional.ofNullable(canonical.get(key)); }

    public Optional<RecipeBinding.Output> permissionOutput(UnlockKey key) {
        return !activePermissions.contains(key) ? Optional.empty() : Optional.ofNullable(meanings.get(key));
    }

    Map<UnlockKey, RecipeBinding.Output> meanings() { return meanings; }

    /** Never transfer a retained recipe ID to a different result after a failed reload. */
    public Optional<RecipeBinding> verifiedBinding(ResourceLocation recipe, RecipeBinding.Output currentOutput) {
        return Optional.ofNullable(bindings.get(recipe)).filter(binding -> binding.output().equals(currentOutput));
    }
}
