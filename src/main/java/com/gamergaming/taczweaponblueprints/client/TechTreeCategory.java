package com.gamergaming.taczweaponblueprints.client;

import java.util.List;
import java.util.Map;
import java.util.Set;

import com.gamergaming.taczweaponblueprints.research.tree.ResearchDomainAvailability;
import com.gamergaming.taczweaponblueprints.research.tree.ResearchTechTreeContract;
import com.gamergaming.taczweaponblueprints.research.tree.ResearchTechTreeContract.Domain;

/** Browsing a published view and being allowed to research in it are independent. */
record TechTreeCategory(Domain domain, boolean browsable, State state) {
    enum State { LOADING, VISIBLE, EMPTY, SERVER_DISABLED, PROFILE_DISABLED, PROFILE_UNAVAILABLE, ALL_DISABLED }

    static boolean allDisabled(Map<Domain, ResearchDomainAvailability> availability) {
        return ResearchTechTreeContract.DOMAIN_ORDER.stream()
                .allMatch(d -> availability.get(d) == ResearchDomainAvailability.SERVER_DISABLED);
    }

    static List<TechTreeCategory> tabs(long generation, Set<Domain> published,
            Map<Domain, ResearchDomainAvailability> availability) {
        var order = ResearchTechTreeContract.DOMAIN_ORDER;
        boolean disabled = allDisabled(availability);
        return order.stream().map(domain -> {
            boolean visible = published.contains(domain);
            State state;
            if (generation == Long.MIN_VALUE) state = State.LOADING;
            else if (disabled) state = State.ALL_DISABLED;
            else state = switch (availability.getOrDefault(domain, ResearchDomainAvailability.AVAILABLE)) {
                case PROFILE_UNAVAILABLE -> State.PROFILE_UNAVAILABLE;
                case PROFILE_DISABLED -> State.PROFILE_DISABLED;
                case SERVER_DISABLED -> State.SERVER_DISABLED;
                case AVAILABLE -> visible ? State.VISIBLE : State.EMPTY;
            };
            return new TechTreeCategory(domain, visible && state != State.LOADING, state);
        }).toList();
    }
}
