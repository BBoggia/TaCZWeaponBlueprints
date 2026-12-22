package com.gamergaming.taczweaponblueprints.client.designer;

import static org.junit.jupiter.api.Assertions.*;

import com.gamergaming.taczweaponblueprints.client.designer.DesignerExportReview.Section;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;

class DesignerExportReviewTest {
    @Test void keepsProjectAndServerValuesSeparateAndIncludesCompatibilityWarnings() {
        var source = JsonParser.parseString("""
                {"minecraft":"version","pack_format":15,"compatibility_notices":["Check the profile"],
                 "dependencies":{"mods":["pack:example"],"resources":[]},"required_settings":{"tier":2},
                 "captured_settings":{"tier":1},"captured_dependencies":{"content":["pack:other"]}}
                """).getAsJsonObject();
        var report = new DesignerExportReview(source);
        var mods = report.lines(Section.MODS);
        assertEquals(2, mods.size());
        assertTrue(mods.get(0).contains("pack:example"));
        assertTrue(mods.get(1).contains("pack:other"));
        var settings = report.lines(Section.SETTINGS);
        assertEquals(2, settings.size());
        assertTrue(settings.get(0).endsWith("tier · 2"));
        assertTrue(settings.get(1).endsWith("tier · 1"));
        assertNotEquals(settings.get(0).split(" / ")[0], settings.get(1).split(" / ")[0]);
        assertTrue(report.lines(Section.COMPATIBILITY).contains("Check the profile"));
    }

    @Test void emptyDependenciesAndMissingCaptureStillHaveReadableSections() {
        var report = new DesignerExportReview(JsonParser.parseString("""
                {"minecraft":"version","pack_format":15,"compatibility_notices":[],
                 "dependencies":{"mods":[],"resources":[]},"required_settings":{}}
                """).getAsJsonObject());
        for (var section : Section.values()) assertFalse(report.lines(section).isEmpty());
        assertEquals(1, report.lines(Section.MODS).size());
    }
}
