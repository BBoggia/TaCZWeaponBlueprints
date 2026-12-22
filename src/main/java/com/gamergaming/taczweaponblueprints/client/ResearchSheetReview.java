package com.gamergaming.taczweaponblueprints.client;

import java.util.HashSet;
import java.util.Set;
import net.minecraft.resources.ResourceLocation;

/** One press may open a review or accept it. Consent never transfers to another offer. */
final class ResearchSheetReview {
    record Offer(ResourceLocation target, long generation, Object quote, int steps) {}
    private Offer reviewed;
    private final Set<Integer> expanded = new HashSet<>();
    private boolean changed;
    private boolean about;
    boolean about() { return about; }
    void toggleAbout() { about = !about; revision++; }
    private long revision;

    long revision() { return revision; }
    boolean changed() { return changed; }
    boolean open() { return reviewed != null; }
    boolean fullPath() { return reviewed != null && reviewed.steps() > 1; }
    boolean expanded(int step) { return expanded.contains(step); }

    void toggle(int step) {
        if (!open() || step < 0 || step >= reviewed.steps()) return;
        if (!expanded.add(step)) expanded.remove(step);
        revision++;
    }

    void reset() {
        reviewed = null;
        expanded.clear();
        about = false;
        changed = false;
        revision++;
    }

    boolean invalidateIfChanged(Offer offer) {
        if (!open() || reviewed.equals(offer)) return false;
        reset();
        changed = true;
        return true;
    }

    boolean canConfirm(Offer offer) {
        return offer != null && !changed && (open() ? offer.equals(reviewed) : offer.steps() <= 1);
    }

    void inspect(Offer offer) {
        if (offer == null) return;
        reset();
        reviewed = offer;
    }
}
