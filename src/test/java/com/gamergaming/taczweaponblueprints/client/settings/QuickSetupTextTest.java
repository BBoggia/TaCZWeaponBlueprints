package com.gamergaming.taczweaponblueprints.client.settings;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.UUID;
import org.junit.jupiter.api.Test;

import com.gamergaming.taczweaponblueprints.compat.fzzy_config.BlueprintConfig;
import com.gamergaming.taczweaponblueprints.resource.research.BlueprintResearchProfile.DomainPolicy;
import com.gamergaming.taczweaponblueprints.settings.*;
import com.gamergaming.taczweaponblueprints.settings.SettingsCatalog.QuickControl;
import net.minecraft.network.chat.contents.TranslatableContents;

class QuickSetupTextTest {
    @Test void paceFollowsDraftCostMode() {
        var config = new BlueprintConfig();
        var enabled = new DomainPolicy(true, true);
        var profile = new SettingsPresentation.Profile(config.activeResearchProfile.getUnconditional(),
                true, enabled, enabled, enabled);
        var snapshot = new SettingsSnapshot(UUID.randomUUID(), "pace-test", true,
                FzzySettingsAdapter.capture(config), profile);
        var session = new SettingsEditSession(snapshot);
        for (var costs : QuickSetupSettings.choices(QuickControl.COSTS)) {
            QuickSetupSettings.select(session, QuickControl.COSTS, costs);
            boolean materialsOnly = SettingsValues.scalar(costs).equals("ITEMS_ONLY");
            for (var pace : SettingsPace.Pace.values()) {
                if (pace == SettingsPace.Pace.CUSTOM) session.set("researchCostPercent", SettingsValues.canonical("value = 123"));
                else SettingsPace.apply(session, pace);
                var summary = SettingsPresentation.describe(snapshot, session.preview());
                var hint = QuickSetupText.hint(QuickControl.PACE, summary);
                assertEquals("settings.taczweaponblueprints.quick.pace." + (materialsOnly ? "loot." : "") + pace,
                        ((TranslatableContents) hint.getContents()).getKey());
                if (materialsOnly) assertEquals(0, hint.getSiblings().size());
            }
        }
    }

    @Test void stationDescriptionsFollowTheDraftWithoutApplyingIt() {
        var config = new BlueprintConfig();
        var enabled = new DomainPolicy(true, true);
        var profile = new SettingsPresentation.Profile(config.activeResearchProfile.getUnconditional(),
                true, enabled, enabled, enabled);
        var snapshot = new SettingsSnapshot(UUID.randomUUID(), "hint-test", true,
                FzzySettingsAdapter.capture(config), profile);
        var session = new SettingsEditSession(snapshot);
        for (var control : new QuickControl[] {QuickControl.RESEARCH_ACCESS, QuickControl.ANALYZER}) {
            for (var choice : QuickSetupSettings.choices(control)) {
                QuickSetupSettings.select(session, control, choice);
                var summary = SettingsPresentation.describe(snapshot, session.preview());
                var hint = (TranslatableContents) QuickSetupText.hint(control, summary).getContents();
                String group = control == QuickControl.ANALYZER ? "analyzer." : "access.";
                assertEquals("settings.taczweaponblueprints.quick." + group + SettingsValues.scalar(choice),
                        hint.getKey());
            }
        }
        assertEquals(snapshot.values(), FzzySettingsAdapter.capture(config));
    }
}
