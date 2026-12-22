package com.gamergaming.taczweaponblueprints.client;

import com.gamergaming.taczweaponblueprints.research.catalog.UnlockKey;
import java.util.*;
import net.minecraft.resources.ResourceLocation;

/** One entry per disclosed owner. A matched reward is a destination within its details. */
final class ResearchSheetSearch {
    enum Filter { ALL, PARTIAL, MELEE }
    record Term(String name, UnlockKey reward, List<String> aliases) {
        Term(String name, UnlockKey reward, String... aliases) {
            this(name,reward,java.util.stream.Stream.concat(java.util.stream.Stream.of(name),
                    Arrays.stream(aliases)).map(ResearchSheetSearch::normalize).filter(s -> !s.isEmpty()).distinct().toList());
        }
        int rank(String query) {
            int best = 3;
            for (String alias : aliases) {
                if (alias.equals(query)) return 0;
                if (alias.startsWith(query)) best = 1;
                else if (alias.contains(query)) best = Math.min(best,2);
            }
            return best;
        }
    }
    record Entry(ResourceLocation id, Term owner, List<Term> rewards, boolean partial, boolean melee) {
        boolean accepts(Filter filter) {
            return switch (filter) { case ALL -> true; case PARTIAL -> partial; case MELEE -> melee; };
        }
    }
    record Hit(ResourceLocation id, String label, UnlockKey reward, int rank) {}
    record Context(boolean open, String text, Filter filter, int cursor, int index, boolean typing,
                   UnlockKey reward, int scroll) {}
    private final List<Entry> entries;
    final List<Filter> filters;
    ResearchSheetSearch(List<Entry> entries) {
        this.entries = List.copyOf(entries);
        filters = Arrays.stream(Filter.values()).filter(f -> f == Filter.ALL
                || entries.stream().anyMatch(e -> e.accepts(f))).toList();
    }
    boolean losesDisclosure(ResearchSheetSearch next) {
        var ids = new HashSet<ResourceLocation>();
        for (var entry : next.entries) ids.add(entry.id());
        return entries.stream().anyMatch(entry -> !ids.contains(entry.id()));
    }

    private static String normalize(String s) { return s.strip().toLowerCase(Locale.ROOT); }
    List<Hit> find(String input, Filter filter) {
        String query = normalize(input);
        if (query.isEmpty() && filter == Filter.ALL) return List.of();
        var results = new ArrayList<Hit>();
        for (var e : entries) {
            if (!e.accepts(filter)) continue;
            Term best = e.owner();
            int rank = best.rank(query);
            for (var term : e.rewards()) {
                int candidate = term.rank(query);
                if (candidate < rank) { best = term; rank = candidate; }
            }
            if (rank == 3) continue;
            String label = best == e.owner() || best.name().equals(e.owner().name()) ? e.owner().name()
                    : best.name() + " — " + e.owner().name();
            results.add(new Hit(e.id(),label,best.reward(),rank));
        }
        results.sort(Comparator.comparingInt(Hit::rank).thenComparing(Hit::label,String.CASE_INSENSITIVE_ORDER)
                .thenComparing(Hit::id));
        return List.copyOf(results);
    }
}
