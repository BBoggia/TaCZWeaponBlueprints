package com.gamergaming.taczweaponblueprints.client.settings;

import java.util.*;
import com.gamergaming.taczweaponblueprints.settings.*;
import com.gamergaming.taczweaponblueprints.settings.SettingsCatalog.QuickControl;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;

/** Translates an already resolved summary; no config mutation or gameplay resolution in rendering. */
final class QuickSetupText {
    private QuickSetupText() {}
    static MutableComponent text(String suffix, Object... args) {
        return Component.translatable("settings.taczweaponblueprints.quick." + suffix, args);
    }
    static Component onOff(boolean value) {
        return Component.translatable("settings.taczweaponblueprints.choice." + value);
    }
    static Component effective(Optional<Boolean> value) { return value.map(QuickSetupText::onOff).orElse(text("unknown")); }
    static Component category(SettingsPresentation.Control control) {
        return effective(control.effective().map(SettingsValues::booleanValue));
    }
    static Component currency(SettingsPresentation.Summary summary) {
        if (summary.currencyKind().equals("BANKED_RP")) return text("rp");
        var id = ResourceLocation.tryParse(summary.currencyItem());
        if (id != null && BuiltInRegistries.ITEM.containsKey(id)) return BuiltInRegistries.ITEM.get(id).getDescription();
        return text("missing_currency", summary.currencyItem());
    }
    static Component choice(QuickControl control, String value, SettingsPresentation.Summary summary) {
        return Component.translatable(QuickSetupSettings.choiceKey(control, value), currency(summary));
    }
    static Component hint(QuickControl control, SettingsPresentation.Summary summary) {
        var state = summary.controls().get(control.presentationField());
        String value = SettingsValues.scalar(QuickSetupSettings.selected(control, summary));
        Component details = switch (control) {
            case PACE -> {
                if (summary.costMode().equals("ITEMS_ONLY")) yield text("pace.loot." + value);
                var hint = text("pace." + value);
                if (value.equals("CUSTOM")) {
                    hint.append(" ").append(text("pace.values", stored(summary, "researchCostPercent")));
                    if (summary.researchTiers()) {
                        hint.append(" ").append(text("pace.tiers", stored(summary, "tierTwoResearchCostPercent"),
                                stored(summary, "tierThreeResearchCostPercent")));
                    }
                }
                yield hint;
            }
            case AMMO_RESEARCH, ATTACHMENT_RESEARCH -> text("domain." + value, category(state));
            case RESEARCH_ACCESS -> text("access." + value, onOff(summary.researchTiers()));
            case ANALYZER -> {
                var hint = text("analyzer." + value);
                if (value.equals("SINGLE") && stored(summary, "researchDataBehavior").equals("ANALYSIS")) {
                    hint.append(" ").append(Component.translatable("config.taczweaponblueprints.blueprint.singleAnalyzerDataTier."
                            + stored(summary, "singleAnalyzerDataTier")));
                }
                yield hint;
            }
            case CRAFTING_TIERS -> {
                var hint = text("crafting." + value);
                if (summary.specialCraftingRules()) hint.append(" ").append(text("crafting.overrides"));
                yield hint;
            }
            case DISCOVERY -> {
                var discovery = summary.discovery();
                var visibility = Component.translatable("config.taczweaponblueprints.blueprint.maximumUndiscoveredVisibility."
                        + discovery.maximumUndiscoveredVisibility().name());
                if (discovery.lootChance() == 0 || discovery.maximumLootRolls() == 0)
                    yield text("discovery.none", visibility);
                var rolls = discovery.minimumLootRolls() == discovery.maximumLootRolls()
                        ? Integer.toString(discovery.maximumLootRolls())
                        : discovery.minimumLootRolls() + "–" + discovery.maximumLootRolls();
                yield text(rolls.equals("1") ? "discovery.single" : "discovery_hint",
                        String.format(Locale.ROOT, "%.1f", discovery.lootChance() * 100), rolls, visibility);
            }
            case COSTS -> text("costs." + value, currency(summary));
            case BLUEPRINTS, RESEARCH, EARLIER_RESEARCH, GUNSMITH, BALLISTICS_RESEARCHER ->
                    text(control.name().toLowerCase(Locale.ROOT) + "." + value);
        };
        if (control == QuickControl.RESEARCH_ACCESS && !SettingsValues.booleanValue(summary.controls().get("enableResearch").effective().orElseThrow()))
            details = text("access_dormant").append(" ").append(details);
        if ((control == QuickControl.DISCOVERY || control == QuickControl.PACE) && !SettingsValues.booleanValue(summary.controls().get("enableBlueprints").stored()))
            details = text("progression_off").append(" ").append(details);
        return state.reasonKey().isEmpty() ? details
                : Component.translatable(state.reasonKey()).append(" ").append(details);
    }
    private static String stored(SettingsPresentation.Summary summary, String field) {
        return SettingsValues.scalar(summary.controls().get(field).stored());
    }
    static Component compact(SettingsPresentation.Summary summary) {
        if (!SettingsValues.booleanValue(summary.controls().get("enableBlueprints").stored())) return text("progression_off");
        return text("compact", category(summary.controls().get("enableResearch")), onOff(summary.craftingTiers()));
    }
}
