package com.gamergaming.taczweaponblueprints.client;

import java.util.Optional;
import com.gamergaming.taczweaponblueprints.menu.ResearchSelectionPreview;
import com.gamergaming.taczweaponblueprints.progression.ResearchRouteFingerprint;
import net.minecraft.resources.ResourceLocation;

/** A hold confirms one quoted purchase and can activate only once before release. */
final class ResearchPurchaseConfirmation {
    record Intent(ResourceLocation target, ResearchRouteFingerprint quote) {
        static Optional<Intent> from(ResearchSelectionPreview preview) {
            if (preview == null || !preview.researchable() || preview.blueprintId().isEmpty()) return Optional.empty();
            return preview.routeFingerprint().map(quote -> new Intent(preview.blueprintId().orElseThrow(), quote));
        }
        boolean matches(ResearchSelectionPreview preview) { return from(preview).filter(this::equals).isPresent(); }
    }
    private final ResearchTreeHoldActivationController hold = new ResearchTreeHoldActivationController();
    private Intent intent;
    private java.util.UUID token;
    private boolean pressed, byKey;
    private int downKeys, activationKey;

    int activationKey() { return activationKey; }

    // Keep the physical press separate from the offer. A new quote, a retry or a change
    // of focus must never turn keyboard repeat into fresh permission to spend.
    boolean keyPressed(int key) {
        // A shortcut or another activation key ends this hold, even before focus moves.
        if (pressed && byKey && key != activationKey) cancel();
        int bit = keyBit(key);
        if (bit == 0) return true;
        boolean first = downKeys == 0;
        if (first) activationKey = key;
        downKeys |= bit;
        return first;
    }

    void keyReleased(int key) { downKeys &= ~keyBit(key); }

    private static int keyBit(int key) {
        return switch (key) {
            case 257 -> 1; // Enter
            case 335 -> 2; // keypad Enter
            case 32 -> 4;  // focused button activation
            default -> 0;
        };
    }


    void begin(ResearchSelectionPreview preview, boolean byKey, long now, int duration) {
        if (pressed) return;
        pressed = true;
        this.byKey = byKey;
        intent = Intent.from(preview).orElse(null);
        if (intent != null) hold.begin(intent.target(), now, duration);
    }
    Optional<Intent> advance(ResearchSelectionPreview preview, long now) {
        if (intent == null) return Optional.empty();
        if (!intent.matches(preview)) { cancel(); return Optional.empty(); }
        return hold.advance(now) == ResearchTreeHoldActivationController.Outcome.ACTIVATE
                ? Optional.of(intent) : Optional.empty();
    }
    void validate(ResearchSelectionPreview preview) { if (intent != null && !intent.matches(preview)) cancel(); }
    void beginToken(ResourceLocation target, java.util.UUID consent, boolean keyboard, long now, int duration) {
        if (pressed || consent.equals(com.gamergaming.taczweaponblueprints.network.ProjectQuery.NONE)) return;
        pressed = true;
        byKey = keyboard;
        token = consent;
        hold.begin(target,now,duration);
    }
    boolean advanceToken(java.util.UUID consent, long now) {
        if (token == null || !token.equals(consent)) { cancel(); return false; }
        return hold.advance(now) == ResearchTreeHoldActivationController.Outcome.ACTIVATE;
    }
    void cancel() { token = null; intent = null; hold.cancel(); }
    void release() { cancel(); pressed = false; }
    boolean pressed() { return pressed; }
    boolean byKey() { return byKey; }
    boolean holding(long now) { return hold.snapshot(now).status() == ResearchTreeHoldActivationController.Status.HOLDING; }
    float progress(long now) { return holding(now) ? (float) hold.snapshot(now).progress() : -1F; }
}
