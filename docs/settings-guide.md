# Settings guide

This guide covers the NeoForge settings screens. Forge 1.20.1 retains
its existing Fzzy Config interface and section names.

Open the mod's settings from the Mods screen. **Personal Settings** changes
your own controls and Tech Tree display. While connected to a world,
**World & Server Settings** opens **Quick Setup**. Shared settings affect everyone
in that world; editing them requires operator permission level 2.

At the main menu, **Local Defaults** edits local configuration through the native
Fzzy editor. It does not change a connected remote server.

## Select a custom Tech Tree

After enabling the datapack, open **Advanced Settings → Datapacks and
compatibility → Active Research Profile**. Select a tree or paste the profile
ID from the Designer. Use **Queue**, then **Apply**. The profile can affect
Analyzer odds, crafting and fragments across worlds sharing the configuration.
See [activation and rollback](research-designer-export.md#activate-the-datapack-on-a-server)
to check which tree the server is using.

## Start with Quick Setup

Quick Setup covers blueprint progression, research, ammo and attachment
research, Research Bench access, crafting tiers, discovery pacing, research
costs, and the two villager professions. Use **Advanced Settings** whenever you
need a more specific rule. Both views share the same pending changes.

**Pace** is the first choice. It sets how fast players progress by changing
five settings together, and you can still adjust each one in Advanced Settings.

| Pace | Blueprint loot | Currency loot | Research price | Tier 2 | Tier 3 |
| --- | --- | --- | --- | --- | --- |
| Relaxed | Generous | 150% | 75% | 150% | 200% |
| Normal | Normal | 100% | 100% | 200% | 300% |
| Hard | Scarce | 75% | 150% | 250% | 400% |

With the bundled weapons, the whole tree costs about 650 Scrap on Relaxed,
1,170 on Normal and 2,250 on Hard. Pace reads **Custom** when the five settings
match none of the three, which includes a server that kept its earlier prices
through an update. Choosing a pace then replaces those five values.

**Require earlier research** starts on in **World & Server Settings → Quick Setup**. You can also find it in
**Advanced Settings → Research, stations and crafting**.
Turn it off to buy a blueprint without paying for or learning earlier ones.
The Research Bench and Portable Research still check the selected blueprint's
own requirements. For example, a Tier 2 purchase still needs a suitable bench
when bench tiers apply. Switching back keeps everything already learned.

To enable the bundled ammo and attachment Tech Trees, set **Ammo research** and
**Attachment research** to **Enabled**, keep **Research** enabled, and choose
**Apply**. No additional datapack or reload is needed. **Use Profile** follows
your active datapack; the bundled profile enables weapon research only.

**Gameplay Summary** switches between the saved settings and your unsaved
changes. Select a setting in the summary to open its Advanced category.
Switching screens does not save changes: **Apply** asks the server to save
them, and **Discard** returns to the saved settings. If another operator or a reload changes the
server while you edit, review the fresh values before applying your proposal.

**Presets** offers **Recommended setup** and **Simpler Stations**. Each shows
exactly which values it would change before you add them to your changes. Simpler Stations selects a single
Research Bench and a single Analyzer; it does not change crafting Workbench tiers.
Neither preset applies itself or resets unrelated custom settings.

## Find a detailed setting

Advanced Settings has seven categories and search across them:

| Category | What it controls |
| --- | --- |
| Blueprint loot and discovery | Loot chance, quantities, discovery pacing and visibility. |
| Research, stations and crafting | Research access, category research, purchases, tiers and crafting rules. |
| Currency, rewards and Research Data | Physical Scrap or banked RP, rewards and Data behavior. |
| Blueprint Analyzer and fragments | Analyzer setup, recovery, recycling and ordinary loot fragments. |
| Villager trading | Professions, stock, prices, currency and trade categories. |
| Starting unlocks and exceptions | Starting knowledge and recipes that do not require blueprints. |
| Datapacks and compatibility | Profiles, exclusions and external workstation mappings. |

Inactive controls explain which mode or switch enables them. Unsupported
TaCZ Magazines controls remain saved but are unavailable on NeoForge.

## Personal preferences

Personal Settings lets you choose branch or weapon-type lanes, set the research
confirmation hold and its duration, and toggle reward messages. The Lanes button
on the Research Bench saves the same grouping preference. Apply saves your edits.
Restore Tree Appearance resets lane grouping and saved legacy layout values.

## Enter values in familiar units

- Blueprint Loot Chance uses percentages: enter `20` for a 20% chance.
- Confirmation Hold Time uses seconds: enter `0.6` for a short hold.
- Research Discount Amount uses percentages when its type is Percentage:
  enter `25` for 25%. With Currency Units selected, enter a whole number of
  Scrap or RP. Changing the type changes how the existing stored value is used;
  review the amount after switching types.
- Large counts, such as banked RP caps and fragment set sizes, use number boxes.
- Bounded whole-number shares and small counts use sliders.
- Presets and multi-option crafting rules open a list of choices, so you can
  compare them without cycling through intermediate settings.
- Blueprint lists support searching by name or resource ID. Resource IDs such
  as `tacz:ak47` identify pack content; the shared backing gun item is not a
  weapon blueprint ID.

Saved TOML values remain compatible with existing files. Blueprint chance is
still stored as a fraction (`0.2`), hold time as milliseconds (`600`), and a
percentage discount as basis points (`2500` for 25%). The screen converts these
units for editing. Do not copy the screen's number directly into a differently
scaled TOML field.

## Analyzer and fragment settings

The found-weapon action setting selects analysis, direct currency recycling,
or player choice. It does **not** set analysis odds or guarantee a blueprint.
The bundled tier matrix can produce blueprints, fragments, or no reward;
no-reward chances apply only when the weapon is above the Analyzer's tier.

Datapacks configure each Analyzer/weapon tier pair, blueprint/fragment/no-reward
weights, fragment quantity ranges, costs, eligibility, and reconstruction
requirements. See the [default tier matrix](analyzer-presets-and-balancing.md)
and [policy fields](analyzer-policy-authoring.md). A guaranteed legacy mode
remains available as a profile override.

Ordinary loot fragments and analysis fragments are different item types.
The Ordinary Fragment Result preset and detailed fragment controls affect
ordinary loot fragments. Fragments earned from weapon or Research Data analysis
use the shared reconstruction rules in datapacks. See
[Research Data policies](research-data-policies.md) and
[analysis fragment storage](analysis-fragment-storage.md).

## Optional magazine crafting

TaCZ Magazines integration is available only on the Forge branch. It is not
enabled by the NeoForge settings screens. The [magazine integration guide](tacz-magazines-integration.md)
describes the existing Forge controls; compatibility with TaCZ 1.2.0 requires
separate validation.

## Currency and Research Data

Physical Item currency uses Scrap by default. Banked Research Points saves a
balance on each player. Changing currency mode or item ID does not convert
existing items or saved balances. The banked cap only applies to banked RP.

Currency loot, gameplay rewards, and Research Data loot have separate switches.
Disabling Data processing does not automatically remove Data from loot.
In Data analysis mode, turning off already-learned targets excludes those
weapons; it blocks processing only when no eligible target remains. Per-item
Data policies can override the default target options.
