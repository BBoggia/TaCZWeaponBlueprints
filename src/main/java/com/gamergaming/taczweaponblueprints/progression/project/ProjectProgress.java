package com.gamergaming.taczweaponblueprints.progression.project;

import java.nio.charset.StandardCharsets;
import java.security.*;
import java.util.*;
import com.gamergaming.taczweaponblueprints.capabilities.IPlayerRecipeData;
import com.gamergaming.taczweaponblueprints.research.catalog.*;
import com.gamergaming.taczweaponblueprints.research.catalog.ResolvedResearchCatalog.Node;
import com.gamergaming.taczweaponblueprints.research.catalog.ResearchNodeDefinition.*;

/** A read-only evaluation for one stable player snapshot and one published profile. */
public final class ProjectProgress {
    public enum Status { UNAVAILABLE, EXTERNAL, COMPLETE, CONFIRM, PARTIAL, AVAILABLE }

    public record State(Status status, List<UnlockKey> missing, List<UnlockKey> external) {
        public State { missing = List.copyOf(missing); external = List.copyOf(external); }
        public boolean complete() { return status == Status.COMPLETE; }
        public boolean purchasable() { return status == Status.AVAILABLE || status == Status.PARTIAL || status == Status.CONFIRM; }
    }

    private final ResearchCatalogPublication publication;
    private final ResolvedResearchCatalog graph;
    private final IPlayerRecipeData data;
    private final Map<ResearchNodeId, State> states = new HashMap<>();

    public ProjectProgress(ResearchCatalogPublication publication, IPlayerRecipeData data) {
        this.publication = publication;
        this.graph = publication.active().orElseThrow();
        this.data = Objects.requireNonNull(data);
    }

    public boolean knows(UnlockKey key) {
        if (key.type() == UnlockKey.Type.BLUEPRINT) return data.hasBlueprint(key.id().toString());
        return publication.permissionOutput(key).filter(output -> output.equals(data.projects().permissions().get(key.id()))).isPresent();
    }

    public boolean satisfies(NodeRequirement requirement) {
        if (requirement.isUnlock()) return knows(requirement.unlock());
        return graph.dependency(requirement).map(node -> state(node).complete()).orElse(false);
    }

    public boolean requirementsMet(Node node, boolean ordinary) {
        return graph.purchaseRequirements(node.identity()).stream()
                .allMatch(group -> (!ordinary && group.get(0).type() != NodeRequirement.Type.GATE)
                        || group.stream().anyMatch(this::satisfies));
    }

    public State state(Node node) {
        return states.computeIfAbsent(node.identity(), ignored -> evaluate(node));
    }

    private State evaluate(Node node) {
        List<UnlockKey> missing = new ArrayList<>(), external = new ArrayList<>();
        boolean valid = node.available();
        for (var key : node.grants()) {
            if (knows(key)) continue;
            if (key.type() == UnlockKey.Type.PERMISSION && (publication.permissionOutput(key).isEmpty()
                    || data.projects().permissions().containsKey(key.id()))) valid = false;
            if (acquisition(node, key) == Acquisition.BLUEPRINT_ONLY) external.add(key);
            else missing.add(key);
        }
        boolean known = missing.isEmpty() && external.isEmpty();
        boolean manual = manual(node);
        boolean confirmed = !manual || stamp(node).equals(data.projects().confirmations().get(node.identity()));
        var status = !valid ? Status.UNAVAILABLE : known && confirmed ? Status.COMPLETE :
                !external.isEmpty() ? Status.EXTERNAL : known ? Status.CONFIRM :
                missing.size() < node.grants().size() ? Status.PARTIAL : Status.AVAILABLE;
        return new State(status, missing, external);
    }

    public static boolean manual(Node node) {
        return node.definition().map(d -> d.completion() == Completion.MANUAL).orElse(false);
    }

    public static Acquisition acquisition(Node node, UnlockKey key) {
        return node.definition().map(d -> d.acquisitionOf(key)).orElse(Acquisition.STANDARD);
    }

    public static List<UnlockKey> transferable(Node node) {
        return node.grants().stream().filter(k -> acquisition(node, k) != Acquisition.BLUEPRINT_ONLY).toList();
    }

    /** Ignore ordering and cosmetics. An author can deliberately retire a stamp by raising revision. */
    public static String stamp(Node node) {
        var def = node.definition().orElseThrow();
        String identity = def.kind() + "/" + def.options().revision() + "/" + def.mandatory() + "/"
                + node.grants().stream().map(k -> k.type() + "/" + k.id()).sorted().toList();
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                    .digest(identity.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException impossible) {
            throw new AssertionError(impossible);
        }
    }
}
