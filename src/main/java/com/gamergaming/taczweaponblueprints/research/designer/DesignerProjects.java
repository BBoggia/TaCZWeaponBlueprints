package com.gamergaming.taczweaponblueprints.research.designer;

import com.gamergaming.taczweaponblueprints.research.catalog.*;
import com.gamergaming.taczweaponblueprints.research.tree.automatic.tacz.AutomaticWeaponPlacementCandidateManager;
import com.gamergaming.taczweaponblueprints.resource.research.*;
import com.google.gson.*;
import net.minecraft.resources.ResourceLocation;
import java.util.*;

/** Explicit nodes overlay the original entries. Splitting never reconstructs a lossy copy. */
public final class DesignerProjects {
    private DesignerProjects() {}

    static Map<ResourceLocation, RecipeBinding.Output> grid(ResearchDesignerCapture capture) {
        var grid = capture.json().getAsJsonObject("registry_facts").getAsJsonObject("crafting_grid");
        if (grid == null) return Map.of();
        var outputs = new TreeMap<ResourceLocation, RecipeBinding.Output>();
        grid.entrySet().forEach(e -> outputs.put(ResourceLocation.tryParse(e.getKey()),
                new RecipeBinding.Output(ResearchUnlockDefinition.GRID, ResourceLocation.tryParse(e.getValue().getAsString()))));
        return outputs;
    }

    static ResearchCatalogPublication resolve(BlueprintResearchSnapshot snapshot, DesignerCapturedContext context, String profile) {
        var config = DesignerCapturedSettings.progression(context.capture(), ResourceLocation.parse(profile));
        var tiers = BlueprintProgressionPolicyResolver.resolve(snapshot.withDomainSettings(config.domainSettings()),
                context.catalog(), 1, 1, Map.of(), DesignerCapturedSettings.features(context.capture()));
        return ResearchCatalogCompiler.compile(1, snapshot, context.catalog(), tiers,
                new AutomaticWeaponPlacementCandidateManager.Publication(1, 1, Map.of(), Map.of(), 1),
                new ResearchCatalogInputs(config, Map.of(), grid(context.capture()), context::blocked, context::exempt, false,
                        DesignerWorkbenchRoutes.decode(context.capture())), Optional.empty());
    }

    /** Editing a toggle must leave no hidden, invalid multiplier in the draft. */
    public static void setReproduction(JsonObject options, boolean enabled) {
        options.addProperty("reproduce", enabled);
        if (!enabled) options.remove("copy_percent");
    }

    public static JsonObject reference(String type, String id) {
        var result = new JsonObject();
        result.addProperty("type", type);
        result.addProperty("id", id);
        return result;
    }

    public static boolean needsProfileAccess(ResearchDesignerProject project) {
        var profile = project.draft().profile().definition().json();
        return !profile.has("tree_enabled") || !profile.get("tree_enabled").getAsBoolean()
                || !profile.has("visibility") || !"full".equals(profile.get("visibility").getAsString());
    }

    /** Deliberately separate from grouping. Changing profile defaults can affect unrelated entries. */
    public static ResearchDesignerStructure.Proposal profileAccess(ResearchDesignerProject source) {
        var root = source.json();
        var profile = root.getAsJsonObject("draft").getAsJsonObject("profile").getAsJsonObject("definition");
        var notes = new ArrayList<String>();
        notes.add("This changes the whole exported profile, including entries that inherit its defaults.");
        notes.add("Default tree access becomes enabled and default visibility becomes full.");
        notes.add("Inherited entries may become visible before discovery. Cancel if this pack needs those secrets.");
        notes.add("Individual overrides, disabled categories, server limits and discovery requirements still apply.");
        profile.addProperty("tree_enabled", true);
        profile.addProperty("visibility", "full");
        return new ResearchDesignerStructure.Proposal(source.digest(), "Enable profile access",
                ResearchDesignerProject.fromJson(root), notes);
    }

    public static JsonObject create(ResearchDesignerProject project, String kind, String category) {
        var node = new JsonObject();
        node.addProperty("format", 1);
        node.addProperty("profile", project.draft().profile().id());
        node.addProperty("id", project.namespace() + ":node/" + UUID.randomUUID());
        node.addProperty("kind", kind);
        var display = new JsonObject();
        display.addProperty("name", "");
        display.addProperty("icon", "minecraft:paper");
        node.add("display", display);
        var placement = new JsonObject();
        placement.addProperty("category", category);
        placement.addProperty("branch", project.namespace() + ":" + category);
        placement.addProperty("rank", 0);
        node.add("placement", placement);
        node.add("requirements", new JsonArray());
        node.add("grants", new JsonArray());
        if (kind.equals("milestone")) {
            node.addProperty("completion", "manual");
            node.addProperty("shares", "fixed");
            var cost = new JsonObject();
            cost.addProperty("points", 1);
            cost.add("ingredients", new JsonArray());
            node.add("cost", cost);
        }
        return node;
    }

    public static ResearchDesignerStructure.Proposal review(ResearchDesignerProject before,
            ResearchDesignerCapture capture, JsonObject input, boolean split) {
        return review(before, capture, input, split, split ? Optional.of(input) : Optional.empty());
    }

    public static ResearchDesignerStructure.Proposal review(ResearchDesignerProject before,
            ResearchDesignerCapture capture, JsonObject input, boolean split, Optional<JsonObject> original) {
        if (!before.supportsProjects()) throw new IllegalArgumentException("Upgrade a copy first.");
        var root = before.json();
        var nodes = root.getAsJsonObject("draft").getAsJsonArray("projects");
        var node = input.deepCopy();
        String id = node.get("id").getAsString();
        var notes = new ArrayList<String>();
        var members = new LinkedHashSet<String>();
        for (var grant : node.getAsJsonArray("grants")) {
            var g = grant.getAsJsonObject();
            if ("blueprint".equals(g.get("type").getAsString())) members.add(g.get("id").getAsString());
        }
        int index = -1;
        for (int i = 0; i < nodes.size(); i++) {
            var other = nodes.get(i).getAsJsonObject();
            if (id.equals(other.get("id").getAsString())) { index = i; continue; }
            if (other.has("requirements")) for (var group : other.getAsJsonArray("requirements")) for (var term : group.getAsJsonArray()) {
                var ref = term.getAsJsonObject();
                if (Set.of("node", "gate").contains(ref.get("type").getAsString()) && id.equals(ref.get("id").getAsString())) {
                    if (split) throw new IllegalArgumentException("Replace the whole-project requirement on " +
                            other.getAsJsonObject("display").get("name").getAsString() + " before splitting.");
                    notes.add("Required by " + other.get("id"));
                }
            }
        }
        if (index >= 0 && original.isEmpty()) throw new IllegalArgumentException("That node ID is taken. Choose a unique stable ID.");
        if (original.isPresent() && (index < 0 || !nodes.get(index).equals(original.get())))
            throw new IllegalArgumentException("The original node changed. Reopen it before editing.");
        if (!split && node.getAsJsonObject("display").get("name").getAsString().isBlank())
            throw new IllegalArgumentException("Enter a name for this node.");
        if (!split && !"milestone".equals(node.get("kind").getAsString()) && node.getAsJsonArray("grants").isEmpty())
            throw new IllegalArgumentException("Choose at least one reward.");
        if (split && index < 0) throw new IllegalArgumentException("No saved project to split.");
        // Keep provenance in the editable draft only. Never infer ownership of an imported author's links.
        var draft = root.getAsJsonObject("draft");
        var links = draft.has("inherited_requirements") ? draft.getAsJsonObject("inherited_requirements") : new JsonObject();
        var inherited = links.has(id) ? links.getAsJsonArray(id) : new JsonArray();
        links.remove(id);
        if (index < 0) inherit(before, node, members, notes, inherited);
        else {
            var saved = nodes.get(index).getAsJsonObject();
            if (!split && !saved.get("grants").equals(node.get("grants"))) {
                notes.add("Previous rewards " + saved.get("grants") + ". Removed entries regain individual rules.");
                notes.add("Review prerequisites and saved confirmations.");
                var groups = node.getAsJsonArray("requirements");
                if (groups != null) for (var group : inherited)
                    if (groups.remove(group)) notes.add("Recalculate inherited requirement " + group);
                inherited = new JsonArray();
                inherit(before, node, members, notes, inherited);
            }
            if (split) notes.add("Remove this node and restore the original individual rules and placements.");
        }
        if (!split && node.has("requirements")) {
            var retained = new JsonArray();
            for (var group : inherited) if (node.getAsJsonArray("requirements").contains(group)) retained.add(group);
            if (!retained.isEmpty()) links.add(id, retained);
        }
        if (links.size() == 0) draft.remove("inherited_requirements");
        else draft.add("inherited_requirements", links);
        if (split && !nodes.get(index).equals(input))
            throw new IllegalArgumentException("Review the saved node before splitting.");
        if (split) for (var entry : before.draft().nodes()) {
            if (entry.blueprintId().filter(members::contains).isEmpty()) continue;
            notes.add("Restore " + entry.blueprintId().get() + " in " + entry.branchId().orElse("its original lane")
                    + " · prerequisites " + entry.requirements().stream().map(ResearchDesignerDraft.Requirement::anyOf).toList());
        }
        if (split) nodes.remove(index);
        else if (index >= 0) nodes.set(index, node);
        else nodes.add(node);
        DesignerMelee.reconcile(root, before, capture, notes);
        for (var entry : before.draft().nodes()) for (var group : entry.requirements())
            for (String target : group.anyOf()) if (members.contains(target) && !entry.blueprintId().filter(members::contains).isPresent())
                notes.add(entry.blueprintId().orElse(entry.id()) + " keeps its requirement for " + target);
        var result = ResearchDesignerProject.fromJson(root);
        var context = new DesignerCapturedContext(capture);
        var compiled = ResearchDesignerCompiler.compile(result, context.catalog(), Optional.of(capture));
        var candidate = compiled.candidate().orElseThrow(() -> new IllegalArgumentException(compiled.diagnostics().stream()
                .filter(d -> d.severity() == ResearchDesignerCompiler.Severity.ERROR)
                .map(ResearchDesignerCompiler.Diagnostic::cause).findFirst().orElse("Invalid project")));
        if (!split) {
            var graph = resolve(candidate.snapshot(), context, before.draft().profile().id()).active().orElseThrow();
            var resolved = graph.nodes().get(new ResearchNodeId(candidate.profile(), ResourceLocation.parse(id)));
            var def = resolved.definition().orElseThrow();
            notes.add(0, "Tier " + resolved.tier() + " · base cost " + resolved.cost().points() + " · " + def.shares());
            notes.add("Materials " + resolved.cost().ingredients());
            notes.add("Branch " + def.placement().branch() + " · rank " + def.placement().rank());
            notes.add("Requires " + def.requirements());
            if (def.options().percent() != 100) notes.add("Price multiplier " + def.options().percent() + "%");
            if (def.grants().stream().anyMatch(g -> def.acquisitionOf(g.key()) == ResearchNodeDefinition.Acquisition.BLUEPRINT_ONLY))
                notes.add("Blueprint-only rewards must be obtained separately. Check their supply before publishing.");
            if (!resolved.visibility().revealsExactPolicy()) notes.add("Hidden in Projects. Check profile access, node visibility and the server visibility limit.");
            notes.add("Fragments use each missing member's policy for direct research only.");
            notes.add(def.completion() + " · " + def.acquisition() + " · visibility " + def.visibility());
        }
        notes.add("Rewards " + members);
        compiled.diagnostics().stream().filter(d -> d.severity() == ResearchDesignerCompiler.Severity.WARNING)
                .forEach(d -> notes.add(d.cause()));
        return new ResearchDesignerStructure.Proposal(before.digest(), split ? "Split research node" : "Save research node", result, notes);
    }

    private static void inherit(ResearchDesignerProject source, JsonObject node, Set<String> members, List<String> notes, JsonArray inherited) {
        if (!node.has("requirements")) node.add("requirements", new JsonArray());
        var groups = node.getAsJsonArray("requirements");
        var branches = new HashSet<String>();
        var policies = new HashSet<JsonObject>();
        for (var entry : source.draft().nodes()) {
            if (entry.blueprintId().filter(members::contains).isEmpty()) continue;
            if (!node.getAsJsonObject("placement").get("category").equals(entry.placement().json().get("domain")))
                throw new IllegalArgumentException("Choose rewards from the node's category. Change category on the canvas first.");
            var policy = entry.policy().json();
            var gates = new JsonObject();
            for (String field : List.of("visibility", "requires_discovery", "research_enabled", "tree_enabled", "gates"))
                if (policy.has(field)) gates.add(field, policy.get(field));
            if (policy.has("progression") && policy.getAsJsonObject("progression").has("gates"))
                gates.add("progression_gates", policy.getAsJsonObject("progression").get("gates"));
            policies.add(gates);
            branches.add(entry.branchId().orElse("unassigned"));
            for (var group : entry.requirements()) {
                var refs = new JsonArray();
                for (String bp : group.anyOf()) if (!members.contains(bp)) refs.add(reference("blueprint", bp));
                if (refs.size() != group.anyOf().size()) {
                    if (!refs.isEmpty()) throw new IllegalArgumentException("An OR group mixes selected and outside rewards. Edit that group first.");
                    notes.add("Internal prerequisite " + group.anyOf() + " becomes part of the same purchase.");
                } else if (!groups.contains(refs)) {
                    groups.add(refs);
                    inherited.add(refs.deepCopy());
                }
            }
        }
        if (policies.size() > 1) throw new IllegalArgumentException("Match member visibility and research gates before grouping.");
        if (branches.size() > 1) notes.add("Combine branches " + branches + " at the selected placement.");
        if (!members.isEmpty() && !node.has("cost")) notes.add("Automatic cost adds currency only. No individual materials carry over.");
    }
}
