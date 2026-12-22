package com.gamergaming.taczweaponblueprints.research.catalog;

/** Identity changes are explicit. Display, layout and price changes do not invalidate paid progress. */
public record ProjectOptions(int revision, int percent, boolean proportionalMaterials, boolean free,
        boolean transferable, boolean requireStudyPrerequisites, boolean reproduce, int copyPercent,
        boolean allowFreePrint) {
    public static final ProjectOptions DEFAULT = new ProjectOptions(1, 100, false, false, true, true, false, 100, false);

    public ProjectOptions {
        if (revision < 1 || percent < 1 || percent > 10_000 || copyPercent < 1 || copyPercent > 10_000
                || free && percent != 100 || !reproduce && copyPercent != 100) {
            throw new IllegalArgumentException("Invalid research pricing or document options");
        }
    }
}
