package com.gamergaming.taczweaponblueprints.client.designer;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

/** A compact view of the verified export report. Captured values may differ from project assumptions. */
final class DesignerExportReview {
    enum Section {
        MODS("mods"), SETTINGS("settings"), COMPATIBILITY("compatibility");
        final String key;
        Section(String key) { this.key = "export." + key; }
    }

    private static final int LIMIT = 1024;
    private final Map<Section, List<String>> sections = new EnumMap<>(Section.class);

    DesignerExportReview(JsonObject report) {
        sections.put(Section.MODS, details(report, "dependencies", "captured_dependencies"));
        sections.put(Section.SETTINGS, details(report, "required_settings", "captured_settings"));
        var compatibility = new ArrayList<String>();
        compatibility.add(DesignerText.tr("export.version", report.get("minecraft").getAsString(),
                report.get("pack_format").getAsInt()));
        report.getAsJsonArray("compatibility_notices").forEach(n -> compatibility.add(n.getAsString()));
        compatibility.add(DesignerText.tr("export.text_22"));
        compatibility.add(DesignerText.tr("export.text_23"));
        sections.put(Section.COMPATIBILITY, List.copyOf(compatibility));
    }

    List<String> lines(Section section) { return sections.get(section); }

    private static List<String> details(JsonObject report, String project, String captured) {
        var lines = new ArrayList<String>();
        flatten(lines, DesignerText.tr("export.defined"), report.get(project));
        flatten(lines, DesignerText.tr("export.captured"), report.get(captured));
        if (lines.isEmpty()) lines.add(DesignerText.tr("export.none"));
        if (lines.size() > LIMIT) lines.set(LIMIT, DesignerText.tr("export.more"));
        return List.copyOf(lines);
    }

    private static void flatten(List<String> lines, String path, JsonElement value) {
        if (value == null || lines.size() > LIMIT) return;
        if (value.isJsonObject()) {
            for (var entry : value.getAsJsonObject().entrySet()) {
                if (lines.size() > LIMIT) break;
                flatten(lines, path + " / " + entry.getKey(), entry.getValue());
            }
        } else if (value.isJsonArray()) {
            int index = 0;
            for (var entry : value.getAsJsonArray()) {
                if (lines.size() > LIMIT) break;
                flatten(lines, path + " / " + (++index), entry);
            }
        } else {
            lines.add(path + " · " + (value.isJsonNull() ? "—" : value.getAsString()));
        }
    }
}
