package com.gamergaming.taczweaponblueprints.client;

/** Reserves a hit area for every domain before allocating the lane button and optional header text. */
record TechTreeToolbar(int groupingWidth, boolean compactGrouping, boolean compactDomains, int maxDomainWidth) {
    static TechTreeToolbar fit(int controlsLeft, int fullGroupingWidth, int fullDomainWidth, int domains) {
        int available = controlsLeft - 16;
        // Keep category names legible when only the grouping label needs to collapse.
        boolean compactGrouping = fullGroupingWidth + domains * 22 > available
                || (fullGroupingWidth + fullDomainWidth > available && fullDomainWidth + 20 <= available);
        int groupingWidth = compactGrouping ? 20 : fullGroupingWidth;
        int domainSpace = available - groupingWidth;
        int maxDomainWidth = Math.max(1, domainSpace / Math.max(1, domains) - 2);
        return new TechTreeToolbar(groupingWidth, compactGrouping, fullDomainWidth > domainSpace, maxDomainWidth);
    }

    record Panel(int x, int y, int width, int bottom, boolean modal) {
        int sheetWidth(int screenWidth) { return modal ? screenWidth : x; }
    }

    static Panel panel(int width, int height) {
        if (width < 440 || height < 260) {
            int size = Math.min(width - 16, 308);
            return new Panel((width - size) / 2, 8, size, height - 8, true);
        }
        int size = Math.max(190, Math.min(width / 3, 228));
        return new Panel(width - size, 24, size, height, false);
    }
}
