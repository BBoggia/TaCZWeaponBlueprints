# [TaCZ] Weapon Research & Blueprints

This addon adds blueprint progression to **Timeless and Classics Zero (TaCZ)**. Find a blueprint in loot, research a weapon at a **Research Bench**, or analyze a gun you’ve recovered for a chance at its blueprint. Once you learn a recipe, you can craft that weapon at the required Workbench level.

Learned recipes are saved per player and carry over through death, dimension changes, logout, and server restarts.

I use the default progression in my own modpack. You can adjust loot, costs, bench requirements and weapon availability.

## Research several weapons together

Keep Classic for individual blueprints or select **Grouped** to follow six weapon branches. Start with the CZ 75, then choose your next project. Already learned the M9A4? Service Pistols charges only for the P320. Modpack authors can create their own projects, require milestones and restrict selected crafting recipes.

## Explore, Research, and Craft

- **Find blueprints while exploring.** Loot chests can contain blueprints, Scrap, Research Data, and Blueprint Fragments. Right-click a blueprint to learn its recipe. You can recycle eligible duplicates at a **Blueprint Analyzer**.
- **Collect and spend Scrap.** Scrap is a physical item you can find, earn from player kills, trade, or spend on research. It follows normal item-drop rules when you die. Servers can also use banked **Research Points (RP)**.
- **Find a weapon.** Individual blueprints, projects and milestones share one **Tech Tree**. Press **Ctrl+F**, type a weapon name and press **Enter** to see what unlocks it. Press **F** to fit the tree and again to return.
- **Check the cost before spending.** Select a tile to see rewards, requirements and materials. The numbered path shows what you can learn together. Choose **Research full path** to check the total. Confirm only when you want the whole path.
- **Research and craft at separate stations.** Three Research Bench tiers unlock blueprints. Three Crafting Workbench levels let you make learned items in TaCZ’s crafting screen. Servers can set research and crafting tier requirements independently, use a single Research Bench, or enable **Portable Research** through the Journal / Research key.
- **Keep track of what you know.** The **Blueprint Journal** lists discoveries, learned recipes, recent unlocks, and collection progress. Select a blueprint and choose **View in Tech Tree** to explore its branch without spending.

## Analyze Weapons and Research Data

Bring a recovered weapon to a **Basic**, **Advanced**, or **Experimental Blueprint Analyzer** for a chance at its blueprint or matching analysis fragments. Higher-tier Analyzers improve your odds. An attempt above the Analyzer’s tier can consume the weapon without producing a reward. Servers can enable **Single Analyzer** mode to handle every tier at the basic station.

For eligible ammunition, bring the number of rounds its recipe produces, up to one stack by default. Your modpack can set a different amount for each ammo type.

You can also process **Research Data**. By default, **Research Notes** target Tier 1 weapons, **Research Reports** cover Tiers 1–2, and **Research Dossiers** cover Tiers 1–3. Archive enough matching analysis fragments to reconstruct a blueprint.

Blueprint Fragments found in loot have their own collection progress. Depending on server settings, a completed set can reduce a weapon’s research cost, produce its blueprint, or return currency if you already know the recipe.

## Establish Village Traders

Place a job site near an unemployed adult villager to establish either profession in an existing village.

- **Gunsmith Station.** Gunsmiths sell guns, matching ammo, and attachments. On Forge, they can also offer matching empty basic magazines when **TaCZ Magazines** is installed.
- **Ballistics Desk.** Ballistics Researchers sell Research Data and analysis fragments for specific weapons. Take these to the Blueprint Analyzer to work toward the blueprint you want.

Both professions have five levels. Players share stock, and restocks keep the same products. Traders accept your server’s physical research currency or Emeralds in banked RP mode. Buying a gun leaves its blueprint locked.

## Design and Configure Progression

Build a Tech Tree with **Research Designer** from the title menu, pause menu or `/researchdesigner`. Add weapons, connect prerequisites, set costs and test a route. Edit a local copy of the current tree or start empty with the server’s items. Operators can review and apply changes to the world or restore a previous version. Share the editable project or export a datapack. After enabling the pack, select the exported profile ID in server settings and save.

Server settings control progression, prices and exemptions. Datapacks can change branches, Blueprint Analyzer rewards, Research Data pools and trades. On NeoForge, **Quick Setup → Pace** offers Relaxed, Normal and Hard presets.

**Require earlier research** is on by default. Turn it off to research one blueprint at a time without paying for or learning earlier ones. The selected blueprint’s own requirements still apply.

Select a marked Research Bench tab to see why it’s empty. The default profile enables weapon research. Operators can change prerequisites and enable the other categories here.

- **Forge 1.20.1** — Open **Server Settings → Research Progression** in Fzzy Config. Keep **Enable Research** on, turn on **Ammo Research** or **Attachment Research**, and save.
- **NeoForge 1.21.1** — Open **World & Server Settings → Quick Setup**. Keep **Research** on, enable **Ammo research** or **Attachment research**, and choose **Apply**.

**TaCZ Magazines on Forge** adds empty-magazine crafting at all three Crafting Workbench levels and TaCZ’s ammo Workbench. Servers can require a compatible weapon blueprint or a minimum Workbench level. Eject an inserted magazine before analysis.

## Getting Started

1. Install the matching addon and dependencies on the server and every client.
2. Find a blueprint in loot and right-click it to learn the recipe. Open the **Blueprint Journal** to check your unlocks.
3. For a specific weapon, open a **Research Bench**, select it in the Tech Tree, and gather the listed Scrap and materials.
4. Take your crafting ingredients to the required **Crafting Workbench** to make the item.
5. Build a **Blueprint Analyzer** when you have recovered equipment, Research Data, or fragments to process. Leave room for two adjacent blocks when placing it.

## Requirements

| | Forge | NeoForge |
| --- | --- | --- |
| **Minecraft** | 1.20.1 | 1.21.1 |
| **Loader** | Forge 47.x | NeoForge 21.1.233 or later in the 21.1 series |
| **Java** | 17 | 21 |
| **TaCZ** | Official Forge build, 1.2.0 or newer | Official NeoForge build, 1.2.0 or newer |
| **Fzzy Config** | Forge 0.7.6 or later in the 0.7 series | NeoForge 0.7.7 or later in the 0.7 series |
| **Kotlin dependency** | Kotlin for Forge | Kotlin for Forge, NeoForge variant |
| **Optional recipe viewers** | JEI 15.x or EMI 1.1.x | JEI 19.x or EMI 1.1.x |

Use the official TaCZ build for your loader. If you previously used the unofficial NeoForge port, replace it with the official NeoForge file. Back up your world before updating and start a separate world when moving from Forge 1.20.1 to NeoForge 1.21.1.

If you’re switching an existing server from banked RP to physical Scrap, follow the [currency migration guide](https://github.com/BBoggia/TaCZWeaponBlueprints/blob/main/docs/research-currency-migration.md). For support, include your Minecraft version, loader, addon and TaCZ versions, installed content packs, and relevant `latest.log` when you [report an issue](https://github.com/BBoggia/TaCZWeaponBlueprints/issues).
