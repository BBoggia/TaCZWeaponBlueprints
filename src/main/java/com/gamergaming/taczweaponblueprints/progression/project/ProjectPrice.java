package com.gamergaming.taczweaponblueprints.progression.project;

import java.math.BigInteger;
import java.util.*;
import java.util.function.Function;
import com.gamergaming.taczweaponblueprints.capabilities.PlayerProgressionLimits;
import com.gamergaming.taczweaponblueprints.progression.fragment.BlueprintFragmentPolicy;
import com.gamergaming.taczweaponblueprints.research.catalog.*;
import com.gamergaming.taczweaponblueprints.research.catalog.ResearchNodeDefinition.*;
import com.gamergaming.taczweaponblueprints.research.catalog.ResolvedResearchCatalog.Node;
import com.gamergaming.taczweaponblueprints.resource.research.*;
import net.minecraft.resources.ResourceLocation;

/** Calculate once per node. Fragment savings apply only after choosing the route. */
public final class ProjectPrice {
    private ProjectPrice() {}
    public record Discount(int stored, int consumed, int saved) {}
    public record Quote(BlueprintResearchCost cost, Map<ResourceLocation, Discount> discounts, boolean partialCredit) {
        public Quote(BlueprintResearchCost cost, Map<ResourceLocation, Discount> discounts) {
            this(cost, discounts, false);
        }
        public Quote { discounts = Map.copyOf(discounts); }
    }
    private static final BlueprintResearchCost ZERO = new BlueprintResearchCost(0, List.of());

    /** Check the base price before discounts, Creative bypass and manual confirmation. */
    public static boolean needsPrice(Node node) {
        if (node.definition().isEmpty() || node.definition().get().options().free()) return false;
        if (node.cost().points() != 0 || !node.cost().ingredients().isEmpty()) return false;
        return node.grants().isEmpty() || !ProjectProgress.transferable(node).isEmpty();
    }

    public static Quote quote(Node node, List<UnlockKey> grants, boolean print, boolean copy, boolean bypass,
            Map<String,Integer> archived, Function<ResourceLocation, BlueprintFragmentPolicy> fragments) {
        var definition = node.definition();
        var options = definition.map(ResearchNodeDefinition::options).orElse(ProjectOptions.DEFAULT);
        boolean milestone = node.grants().isEmpty();
        if (options.free() || (!print && bypass) || (!milestone && grants.isEmpty())) return new Quote(ZERO, Map.of());
        var weights = new HashMap<UnlockKey, Integer>();
        if (definition.isPresent()) {
            for (var member : definition.get().grants()) {
                if (ProjectProgress.acquisition(node, member.key()) != Acquisition.BLUEPRINT_ONLY)
                    weights.put(member.key(), member.weight());
            }
        } else weights.put(node.grants().get(0), 1);
        long total = weights.values().stream().mapToLong(Integer::longValue).sum();
        long missing = grants.stream().mapToLong(weights::get).sum();
        boolean fixed = definition.map(d -> d.shares() == Shares.FIXED).orElse(false);
        boolean scale = !milestone && !print && !fixed;
        long percent = (long) options.percent() * (copy ? options.copyPercent() : 100);
        int price = ceil(node.cost().points(), percent * (scale ? missing : 1), 10000 * (scale ? total : 1));
        // Count only real reductions after rounding. Fragment savings are a separate line.
        boolean partialCredit = scale && missing < total && (long) price * 10000 < (long) node.cost().points() * percent;
        var materials = new ArrayList<BlueprintResearchIngredient>();
        for (var part : node.cost().ingredients()) {
            int count = part.count();
            if (!milestone && !print && options.proportionalMaterials()) count = ceil(count, missing, total);
            partialCredit |= count < part.count();
            materials.add(new BlueprintResearchIngredient(part.items(), part.tag(), count));
        }
        var uses = new LinkedHashMap<ResourceLocation, Discount>();
        if (!print && !milestone && price > 0 && !archived.isEmpty()) {
            // Fixed prices keep each member's original share even after the other rewards are known.
            if (!fixed) weights.keySet().retainAll(grants);
            var portions = apportion(price, weights);
            for (var key : grants) {
                if (key.type() != UnlockKey.Type.BLUEPRINT) continue;
                int stored = archived.getOrDefault(key.id().toString(), 0);
                var policy = fragments.apply(key.id());
                int share = portions.get(key);
                int saving = policy == null ? 0 : Math.min(share, policy.researchDiscountFor(share, stored));
                if (saving > 0) {
                    price -= saving;
                    uses.put(key.id(), new Discount(stored, policy.threshold(), saving));
                }
            }
        }
        return new Quote(new BlueprintResearchCost(price, materials), uses, partialCredit);
    }

    // The full product of a legal base price, percentage and 64 weights can exceed long.
    private static int ceil(int n, long multiplier, long divisor) {
        var denominator = BigInteger.valueOf(divisor);
        var value = BigInteger.valueOf(n).multiply(BigInteger.valueOf(multiplier))
                .add(denominator.subtract(BigInteger.ONE)).divide(denominator);
        if (value.compareTo(BigInteger.valueOf(PlayerProgressionLimits.MAX_RESEARCH_POINTS)) > 0)
            throw new IllegalArgumentException("Project price exceeds the supported maximum");
        return value.intValueExact();
    }

    static Map<UnlockKey,Integer> apportion(int price, Map<UnlockKey,Integer> weights) {
        long total = weights.values().stream().mapToLong(Integer::longValue).sum();
        var parts = new HashMap<UnlockKey,Integer>();
        var order = new ArrayList<>(weights.keySet());
        order.sort(Comparator.<UnlockKey>comparingLong(k -> (long) price * weights.get(k) % total)
                .reversed().thenComparing(k -> k.id().toString()).thenComparing(UnlockKey::type));
        int left = price;
        for (var key : order) {
            int part = (int) ((long) price * weights.get(key) / total);
            parts.put(key, part);
            left -= part;
        }
        for (int i = 0; i < left; i++) parts.merge(order.get(i), 1, Integer::sum);
        return parts;
    }
}
