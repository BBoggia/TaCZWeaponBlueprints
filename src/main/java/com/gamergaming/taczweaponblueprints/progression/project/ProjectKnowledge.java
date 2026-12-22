package com.gamergaming.taczweaponblueprints.progression.project;

import java.util.*;
import com.gamergaming.taczweaponblueprints.research.catalog.*;
import net.minecraft.nbt.*;
import net.minecraft.resources.ResourceLocation;

import static com.gamergaming.taczweaponblueprints.capabilities.PlayerProgressionLimits.*;

/** Server-only progress. Recipe IDs and player-editable item tags never confer a permission. */
public record ProjectKnowledge(Map<ResourceLocation, RecipeBinding.Output> permissions,
        Map<ResearchNodeId, String> confirmations, List<Batch> recent) {
    public static final ProjectKnowledge EMPTY = new ProjectKnowledge(Map.of(), Map.of(), List.of());

    public record Batch(ResearchNodeId target, int nodes, int total, List<UnlockKey> sample) {
        public Batch {
            Objects.requireNonNull(target);
            sample = List.copyOf(sample);
            if (nodes < 1 || nodes > 1024 || total < 0 || total > 1024
                    || sample.size() != Math.min(total, MAX_RECENT_UNLOCK_MEMBERS_PER_BATCH)
                    || new HashSet<>(sample).size() != sample.size()) throw new IllegalArgumentException("Invalid project history");
        }
    }

    public ProjectKnowledge {
        permissions = Map.copyOf(permissions);
        confirmations = Map.copyOf(confirmations);
        recent = List.copyOf(recent);
        if (permissions.size() > MAX_IDS_PER_COLLECTION || confirmations.size() > MAX_IDS_PER_COLLECTION
                || recent.size() > MAX_RECENT_UNLOCK_BATCHES) throw new IllegalArgumentException("Project capacity exceeded");
        permissions.keySet().forEach(UnlockKey::permission);
        for (String stamp : confirmations.values()) {
            if (stamp.length() != 64 || !stamp.matches("[0-9a-f]+")) throw new IllegalArgumentException("Invalid confirmation");
        }
    }

    public ProjectKnowledge withBatch(ResearchNodeId target, int nodes, List<UnlockKey> grants) {
        var history = new ArrayList<>(recent);
        history.add(new Batch(target, nodes, grants.size(), grants.stream().limit(MAX_RECENT_UNLOCK_MEMBERS_PER_BATCH).toList()));
        while (history.size() > MAX_RECENT_UNLOCK_BATCHES
                || history.stream().mapToInt(b -> b.sample().size()).sum() > MAX_RECENT_UNLOCK_MEMBER_IDS) history.remove(0);
        return new ProjectKnowledge(permissions, confirmations, history);
    }

    private static CompoundTag address(ResearchNodeId id) {
        var tag = new CompoundTag();
        tag.putString("Profile", id.profile().toString());
        tag.putString("Id", id.id().toString());
        return tag;
    }

    public CompoundTag save() {
        var tag = new CompoundTag();
        var unlocks = new ListTag();
        new TreeMap<>(permissions).forEach((id, output) -> {
            var value = new CompoundTag();
            value.putString("Id", id.toString());
            value.putString("Provider", output.provider().toString());
            value.putString("Output", output.id().toString());
            unlocks.add(value);
        });
        tag.put("Permissions", unlocks);
        var stamps = new ListTag();
        confirmations.keySet().stream().sorted(Comparator.comparing(ResearchNodeId::profile)
                .thenComparing(ResearchNodeId::id)).forEach(id -> {
            var value = address(id);
            value.putString("Stamp", confirmations.get(id));
            stamps.add(value);
        });
        tag.put("Confirmations", stamps);
        var history = new ListTag();
        for (var batch : recent) {
            var value = address(batch.target());
            value.putInt("Nodes", batch.nodes());
            value.putInt("Total", batch.total());
            var members = new ListTag();
            for (var key : batch.sample()) {
                var member = new CompoundTag();
                member.putString("Type", key.type().name());
                member.putString("Id", key.id().toString());
                members.add(member);
            }
            value.put("Members", members);
            history.add(value);
        }
        tag.put("History", history);
        return tag;
    }

    static ResourceLocation id(CompoundTag value, String field) {
        String raw = value.getString(field);
        var id = raw.length() <= MAX_RESOURCE_ID_LENGTH ? ResourceLocation.tryParse(raw) : null;
        if (id == null || !id.toString().equals(raw) || id.getPath().isEmpty()) throw new IllegalArgumentException(field);
        return id;
    }

    private static ResearchNodeId node(CompoundTag value) {
        return new ResearchNodeId(id(value, "Profile"), id(value, "Id"));
    }

    private static <K,V> Map<K,V> read(CompoundTag root, String name,
            java.util.function.Function<CompoundTag,K> key, java.util.function.Function<CompoundTag,V> value) {
        var list = root.getList(name, Tag.TAG_COMPOUND);
        var result = new HashMap<K,V>();
        var duplicate = new HashSet<K>();
        if (list.size() > MAX_IDS_PER_COLLECTION) return Map.of();
        for (int i = 0; i < list.size(); i++) {
            try {
                var tag = list.getCompound(i);
                K identity = key.apply(tag);
                if (result.putIfAbsent(identity, value.apply(tag)) != null) duplicate.add(identity);
            } catch (IllegalArgumentException ignored) { /* Isolate invalid entries. */ }
        }
        duplicate.forEach(result::remove);
        return result;
    }

    public static ProjectKnowledge load(CompoundTag tag) {
        var permissions = read(tag, "Permissions", t -> id(t, "Id"),
                t -> new RecipeBinding.Output(id(t, "Provider"), id(t, "Output")));
        var confirmations = read(tag, "Confirmations", ProjectKnowledge::node, t -> {
            String stamp = t.getString("Stamp");
            if (stamp.length() != 64 || !stamp.matches("[0-9a-f]+")) throw new IllegalArgumentException();
            return stamp;
        });
        var batches = new ArrayList<Batch>();
        var history = tag.getList("History", Tag.TAG_COMPOUND);
        int remaining = MAX_RECENT_UNLOCK_MEMBER_IDS;
        for (int i = 0; i < Math.min(history.size(), MAX_RECENT_UNLOCK_BATCHES); i++) {
            try {
                var saved = history.getCompound(i);
                var members = saved.getList("Members", Tag.TAG_COMPOUND);
                if (members.size() > Math.min(remaining, MAX_RECENT_UNLOCK_MEMBERS_PER_BATCH)) continue;
                var sample = new ArrayList<UnlockKey>();
                for (int j = 0; j < members.size(); j++) {
                    var member = members.getCompound(j);
                    sample.add(new UnlockKey(UnlockKey.Type.valueOf(member.getString("Type")), id(member, "Id")));
                }
                batches.add(new Batch(node(saved), saved.getInt("Nodes"), saved.getInt("Total"), sample));
                remaining -= members.size();
            } catch (IllegalArgumentException ignored) { /* Invalid history cannot affect knowledge. */ }
        }
        return new ProjectKnowledge(permissions, confirmations, batches);
    }
}
