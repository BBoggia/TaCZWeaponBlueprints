package com.gamergaming.taczweaponblueprints.client;

/** A menu-wide result never identifies a particular hidden recipe or its tier. */
public enum CraftingFeedback {
    CHECKING_ACCESS, CHECK_TIMED_OUT, INVALID_WORKSTATION, INVALID_REQUEST, UNKNOWN_RECIPE, POLICY_MISSING,
    ACCESS_UNAVAILABLE, NOT_LEARNED, WORKBENCH_TIER_REQUIRED, PROGRESSION_GATE_REQUIRED,
    CRAFTING_DISABLED, FILTERS, NO_COMPATIBLE_MAGAZINES, NO_ACCESSIBLE_RECIPES, NATIVE_EMPTY;

    private final String key = "gui.taczweaponblueprints.gun_smith_table." + name().toLowerCase(java.util.Locale.ROOT);

    public String reasonKey() { return key; }
    public String adviceKey() { return key + ".hint"; }

    public boolean showAdvice() {
        return switch (this) {
            case CHECKING_ACCESS, CHECK_TIMED_OUT, NOT_LEARNED, WORKBENCH_TIER_REQUIRED,
                    PROGRESSION_GATE_REQUIRED, FILTERS -> false;
            default -> true;
        };
    }

    public static boolean filtersActive(String query, java.util.Set<String> selected,
            java.util.Set<String> namespaces) {
        return !query.isBlank() || !selected.containsAll(namespaces);
    }

    /** One clock per open screen. Widget rebuilds and partial replies do not restart it. */
    public static final class Wait {
        private long since;
        private long request;
        private boolean waiting;

        public boolean timedOut(ClientCraftingAccessState.Snapshot access, boolean enabled, long now) {
            if (!access.requested() || access.receivedForMode(enabled)) {
                waiting = false;
                return false;
            }
            if (!waiting || request != access.requestId()) {
                request = access.requestId();
                since = now;
                waiting = true;
            }
            return now - since >= 2 * ClientCraftingAccessState.REQUEST_RETRY_DELAY_NANOS;
        }
    }

    public static CraftingFeedback forEmptyList(ClientCraftingAccessState.Snapshot access,
            boolean enabled, boolean filtered, boolean heldGunMagazines) {
        return forEmptyList(access, enabled, filtered, heldGunMagazines, false);
    }

    public static CraftingFeedback forEmptyList(ClientCraftingAccessState.Snapshot access,
            boolean enabled, boolean filtered, boolean heldGunMagazines, boolean timedOut) {
        if (!access.receivedForMode(enabled)) return timedOut ? CHECK_TIMED_OUT : CHECKING_ACCESS;
        return switch (access.status()) {
            case INVALID_WORKSTATION -> INVALID_WORKSTATION;
            case INVALID_REQUEST -> INVALID_REQUEST;
            case UNKNOWN_RECIPE -> UNKNOWN_RECIPE;
            case CRAFTING_POLICY_MISSING -> POLICY_MISSING;
            case POLICY_UNAVAILABLE -> ACCESS_UNAVAILABLE;
            case RECIPE_NOT_LEARNED -> NOT_LEARNED;
            case WORKBENCH_TIER_REQUIRED -> WORKBENCH_TIER_REQUIRED;
            case PROGRESSION_GATE_REQUIRED -> PROGRESSION_GATE_REQUIRED;
            case CRAFTING_DISABLED -> CRAFTING_DISABLED;
            case ALLOWED -> {
                // The user should get the same advice whether a query matches
                // hidden entries or no entries at all.
                if (filtered) yield FILTERS;
                if (heldGunMagazines) yield NO_COMPATIBLE_MAGAZINES;
                yield access.unrestrictedCrafting(enabled) ? NATIVE_EMPTY : NO_ACCESSIBLE_RECIPES;
            }
        };
    }
}
