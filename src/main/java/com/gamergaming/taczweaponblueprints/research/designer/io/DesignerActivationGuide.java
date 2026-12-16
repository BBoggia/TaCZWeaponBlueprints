package com.gamergaming.taczweaponblueprints.research.designer.io;

import java.util.List;
import java.util.stream.IntStream;

/** The same ordered steps drive the in-game checklist and the portable English INSTALL.txt. */
public record DesignerActivationGuide(String profile, String tree) {
    private static final int CHAT_LIMIT = 256;
    private static final String STATUS_PREFIX = "/gg research status ";
    private static final String LIST_STEP = "As an operator, find the full profile ID with /gg research profiles. Save the current ID for rollback.";

    public boolean needsProfileList() {
        return STATUS_PREFIX.length() + profile.length() > CHAT_LIMIT;
    }

    public String checkCommand() {
        return needsProfileList() ? "/gg research profiles" : STATUS_PREFIX + profile;
    }

    private static final List<String> STEPS = List.of(
            "Back up your world. Check export-review.json for required content and settings.",
            "Copy datapack.zip to the world's datapacks folder. Keep editable-project.zip for editing.",
            "Enable the pack and run /reload or reopen the world. Check /datapack list enabled.",
            "As an operator, run /gg research status %1$s. Check the source and save the current ID for rollback.",
            "Open World & Server Settings → Advanced Settings → Datapacks and compatibility → Active Research Profile.",
            "All worlds sharing this config can be affected, including Analyzer odds, crafting and fragments. Choose or paste the ID. Use Queue, then Apply.",
            "Run /gg research status. Look for tree %2$s and verify its nodes at a Research Bench.");

    public record Step(String key, String fallback, String profile, String tree) {
        public String english() { return fallback.formatted(profile, tree); }
    }

    public List<Step> steps() {
        return IntStream.range(0, STEPS.size()).mapToObj(i -> {
            int number = i + 1;
            boolean list = number == 4 && needsProfileList();
            return new Step("gui.taczweaponblueprints.designer.export.step_" + number + (list ? "_list" : ""),
                    number + ". " + (list ? LIST_STEP : STEPS.get(i)), profile, tree);
        }).toList();
    }

    public String instructions(String minecraft, int format) {
        String header = "Minecraft " + minecraft + " (pack format " + format + ")\n"
                + "Required profile (activeResearchProfile)\n" + profile + "\nExpected Tech Tree\n" + tree
                + "\n\nEnabling a ZIP leaves the profile setting unchanged.\n";
        return header + String.join("\n", steps().stream().map(Step::english).toList()) + "\n\n"
                + "Install matching versions of [TaCZ] Weapon Research & Blueprints, TaCZ and any required content. "
                + "Captured settings can be stale. Supply custom artwork and translations separately.\n"
                + "If a reload fails, check the server log and fix the pack. Check pack priority for conflicting IDs.\n"
                + "To roll back, restore the previous profile ID and save. The bundled default is taczweaponblueprints:duplicate_recovery.\n"
                + "Share editable-project.zip only with trusted authors. It can include hidden blueprints and captured settings. "
                + "Import creates a separate local project with the original content IDs and recovery checkpoint. "
                + "Undo history and simulated players stay on the exporting client.\n";
    }
}
