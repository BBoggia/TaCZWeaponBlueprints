package com.gamergaming.taczweaponblueprints.progression.project;

import java.util.*;
import com.gamergaming.taczweaponblueprints.research.catalog.*;
import com.gamergaming.taczweaponblueprints.research.catalog.ResearchNodeDefinition.*;
import com.gamergaming.taczweaponblueprints.research.catalog.ResolvedResearchCatalog.Node;
import com.gamergaming.taczweaponblueprints.resource.research.BlueprintResearchCost;
import net.minecraft.nbt.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.saveddata.SavedData;

/** Only the issuing world's ledger can authorize a document. The item carries an opaque one-use ticket. */
final class ResearchDocuments extends SavedData {
    private static final String NAME = "taczweaponblueprints_research_documents";
    private static final int MAX_OUTSTANDING = 4096;
    private final Map<UUID,Manifest> outstanding = new LinkedHashMap<>();

    static ResearchDocuments of(ServerPlayer player) {
        return player.server.overworld().getDataStorage().computeIfAbsent(
                new SavedData.Factory<>(ResearchDocuments::new, (tag, provider) -> read(tag), null), NAME);
    }

    record Member(UnlockKey key, RecipeBinding.Output output, Optional<ResourceLocation> recipe,
            Acquisition acquisition) {
        static Member resolve(ResearchCatalogPublication publication, Node node, UnlockKey key) {
            var binding = publication.canonical(key);
            var output = binding.map(RecipeBinding::output).or(() -> publication.permissionOutput(key)).orElseThrow();
            return new Member(key, output, binding.map(RecipeBinding::recipe), ProjectProgress.acquisition(node, key));
        }
    }

    record Manifest(ResearchNodeId project, Kind kind, int revision, UUID issuer, boolean transferable,
            boolean prerequisites, boolean copy, List<Member> members) {
        Manifest {
            members = List.copyOf(members);
            if (kind == Kind.MILESTONE || revision < 1 || members.isEmpty() || members.size() > ResearchNodeDefinition.MAX_GRANTS
                    || members.stream().map(Member::key).distinct().count() != members.size())
                throw new IllegalArgumentException("Invalid document");
        }

        static Manifest issue(ResearchCatalogPublication publication, ProjectPlanner.Plan plan, UUID issuer) {
            var node = plan.steps().get(0).node();
            var options = node.definition().orElseThrow().options();
            if (!plan.prints() || !ProjectProgress.transferable(node).equals(plan.grants()))
                throw new IllegalArgumentException("Invalid document offer");
            return new Manifest(plan.target(), node.definition().orElseThrow().kind(), options.revision(), issuer, options.transferable(),
                    options.requireStudyPrerequisites(), plan.action() == ProjectPlanner.Action.COPY,
                    plan.grants().stream().map(k -> Member.resolve(publication, node, k)).toList());
        }

        Optional<ProjectPlanner.Plan> study(ResearchCatalogPublication publication, ProjectProgress progress,
                UUID recipient, ProjectPlanner.Rules rules) {
            Node node = publication.active().orElseThrow().nodes().get(project);
            if (node == null || !node.available() || node.definition().isEmpty()) return Optional.empty();
            var def = node.definition().orElseThrow();
            var options = def.options();
            if (def.kind() != kind || revision != options.revision() || copy && !options.reproduce()
                    || ((!transferable || !options.transferable()) && !issuer.equals(recipient))
                    || !progress.requirementsMet(node, prerequisites || options.requireStudyPrerequisites())
                    || !progress.state(node).external().isEmpty() || !progress.state(node).purchasable()) return Optional.empty();
            var missing = new ArrayList<UnlockKey>();
            for (var member : members) {
                var key = member.key();
                if (!node.grants().contains(key) || member.acquisition() == Acquisition.BLUEPRINT_ONLY
                        || !member.equals(Member.resolve(publication, node, key))) return Optional.empty();
                if (!progress.knows(key)) missing.add(key);
            }
            if (missing.isEmpty() || !rules.eligible().test(node, members.stream().map(Member::key).toList()))
                return Optional.empty();
            var price = new ProjectPrice.Quote(new BlueprintResearchCost(0, List.of()), Map.of());
            return Optional.of(new ProjectPlanner.Plan(publication.revision(), project, ProjectPlanner.Action.STUDY,
                    List.of(new ProjectPlanner.Step(node, missing, price))));
        }
    }

    Optional<Manifest> find(UUID ticket) { return Optional.ofNullable(outstanding.get(ticket)); }

    boolean canIssue() { return outstanding.size() < MAX_OUTSTANDING; }

    void issue(UUID ticket, Manifest manifest) {
        if (!canIssue() || outstanding.putIfAbsent(ticket, manifest) != null)
            throw new IllegalStateException("Research document ledger full or duplicate ticket");
        setDirty();
    }

    void remove(UUID ticket, Manifest manifest) {
        if (!outstanding.remove(ticket, manifest)) throw new IllegalStateException("Unknown research document");
        setDirty();
    }

    @Override public CompoundTag save(CompoundTag root, net.minecraft.core.HolderLookup.Provider provider) {
        return write(root);
    }

    CompoundTag write(CompoundTag root) {
        var entries = new ListTag();
        outstanding.forEach((ticket, manifest) -> {
            var entry = new CompoundTag();
            entry.putInt("Format", 1);
            entry.putUUID("Ticket", ticket);
            entry.putUUID("Issuer", manifest.issuer());
            entry.putString("Profile", manifest.project().profile().toString());
            entry.putString("Project", manifest.project().id().toString());
            entry.putString("Kind", manifest.kind().name());
            entry.putInt("Revision", manifest.revision());
            entry.putBoolean("Transferable", manifest.transferable());
            entry.putBoolean("Prerequisites", manifest.prerequisites());
            entry.putBoolean("Copy", manifest.copy());
            var members = new ListTag();
            for (var member : manifest.members()) {
                var m = new CompoundTag();
                m.putString("Type", member.key().type().name());
                m.putString("Id", member.key().id().toString());
                m.putString("Provider", member.output().provider().toString());
                m.putString("Output", member.output().id().toString());
                member.recipe().ifPresent(id -> m.putString("Recipe", id.toString()));
                m.putString("Acquisition", member.acquisition().name());
                members.add(m);
            }
            entry.put("Members", members);
            entries.add(entry);
        });
        root.put("Documents", entries);
        return root;
    }

    static ResearchDocuments read(CompoundTag root) {
        var store = new ResearchDocuments();
        var entries = root.getList("Documents", Tag.TAG_COMPOUND);
        if (entries.size() > MAX_OUTSTANDING) throw new IllegalArgumentException("Oversized research ledger");
        var seen = new HashSet<UUID>();
        for (int i = 0; i < entries.size(); i++) {
            var entry = entries.getCompound(i);
            if (!entry.hasUUID("Ticket")) continue;
            UUID ticket = entry.getUUID("Ticket");
            if (!seen.add(ticket)) { store.outstanding.remove(ticket); continue; }
            if (entry.getInt("Format") != 1 || !entry.hasUUID("Issuer")
                    || !entry.contains("Prerequisites", Tag.TAG_BYTE)
                    || !entry.contains("Transferable", Tag.TAG_BYTE) || !entry.contains("Copy", Tag.TAG_BYTE)) continue;
            var list = entry.getList("Members", Tag.TAG_COMPOUND);
            if (list.isEmpty() || list.size() > ResearchNodeDefinition.MAX_GRANTS) continue;
            try {
                var members = new ArrayList<Member>();
                for (int j = 0; j < list.size(); j++) {
                    var m = list.getCompound(j);
                    members.add(new Member(new UnlockKey(UnlockKey.Type.valueOf(m.getString("Type")), ProjectKnowledge.id(m,"Id")),
                            new RecipeBinding.Output(ProjectKnowledge.id(m,"Provider"), ProjectKnowledge.id(m,"Output")),
                            m.contains("Recipe") ? Optional.of(ProjectKnowledge.id(m,"Recipe")) : Optional.empty(),
                            Acquisition.valueOf(m.getString("Acquisition"))));
                }
                var id = new ResearchNodeId(ProjectKnowledge.id(entry, "Profile"), ProjectKnowledge.id(entry, "Project"));
                store.outstanding.put(ticket, new Manifest(id, Kind.valueOf(entry.getString("Kind")), entry.getInt("Revision"), entry.getUUID("Issuer"),
                        entry.getBoolean("Transferable"), entry.getBoolean("Prerequisites"), entry.getBoolean("Copy"), members));
            } catch (IllegalArgumentException ignored) { /* Reject just this unverifiable document. */ }
        }
        return store;
    }
}
