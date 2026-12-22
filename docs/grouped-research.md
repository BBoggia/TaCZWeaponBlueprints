# Play with Grouped research

Classic is the default. Grouped gives you six weapon branches with a shared
starting point. Some projects teach two blueprints together. You can still
find and learn each weapon separately.

## Choose a profile

1. Back up your world, datapacks and `config/taczweaponblueprints/blueprint.toml`.
   Record your current **Active Research Profile** ID. The setting affects
   every world that shares this config.
2. As the host, open **Research Purchases** on Forge or **Quick Setup** on
   NeoForge. Select **Grouped** and save. For a dedicated server, you can
   stop the server, set `activeResearchProfile = "taczweaponblueprints:grouped"`
   in that file and restart. Check the loaded profile with `/gg research profiles`.
3. Open the Research Bench or Portable Research. Select **Field Basics**
   on the Tech Tree. Projects share the map with individual weapons.
   To find a weapon by name, open search, enter **P320** and press Enter.
   This takes you to **Service Pistols**, which teaches both the P320 and M9A4.

With **Scarce**, discover the CZ 75 by picking up its blueprint or a
fragment to reveal **Field Basics**. For a project with two weapons, discover
both. If you prefer to see projects from the start, use **Balanced**.

An upgrade leaves your selected profile in place. To switch back, restore
the previous ID. Classic uses `taczweaponblueprints:duplicate_recovery`.
Players keep learned blueprints. Manual confirmations and milestones
belong to their profile. Keep custom project IDs stable and retain the
original pack if players have unstudied documents.

## Check a route

Select **Compact Actions** to see what it teaches. If you still need
**Field Basics** and **Compact Frames**, the numbered path lists both
before **Compact Actions**. Choose **Research full path** to see all
the rewards together. Expand a row with **+** for its cost. Learning a weapon separately can lower the remaining price.

To look up a known weapon without spending, select it in the Blueprint
Journal and choose **View in Tech Tree**. Return to the Research Bench
or Portable Research to make a purchase.

## Plan your first purchase

With the default Balanced preset, Field Basics teaches the CZ 75 for 4 Scrap, 2 paper
and 1 iron ingot. No exploration or optional weapon pack is required.
For example, with default awards and trades, Acquire Hardware pays 2 Scrap.
Sell 8 iron ingots twice to a novice Gunsmith for the other 2 Scrap.
If you disable those sources and world loot, provide another way to earn
the selected currency.

| Branch | Last project | Purchases including Field Basics | Blueprints | Scrap before awards |
| --- | --- | ---: | ---: | ---: |
| Sidearms | Heavy Handguns | 4 | 7 | 44 |
| Close quarters | Compact Actions | 3 | 4 | 20 |
| Shotguns | Automatic Shotgun | 3 | 4 | 24 |
| Rifles | Modular Carbines | 4 | 7 | 52 |
| Precision | Long Range | 4 | 6 | 46 |
| Support | Rotary Drive | 3 | 4 | 34 |

Each row starts from scratch with earlier research required. You only pay
for Field Basics once. Banked RP uses the same numbers. Materials-only
servers charge the listed ingredients without currency. Check the offer
for the required bench tier, which can vary with the installed catalog.

Service Pistols normally costs 8 Scrap, 4 paper and 2 iron ingots.
Learn the M9A4 from a physical blueprint first and the P320 costs
4 Scrap, 2 paper and 1 iron ingot. Learning both independently completes
the project. A weapon acquired through trade is still just a weapon.
Analyze it at the Blueprint Analyzer if you want a chance at its blueprint.

## Customize a pack

The bundled projects use explicit prices equal to the sum of stock member
prices and materials. Edit the project cost when changing individual prices
in a pack. Server cost modes still apply. Ammo and attachments follow the
server category settings. Additional weapons use individual placement where
the profile allows it. Authored-only trees can leave content out.

If a bundled member is missing, has the wrong kind, is blocked or is exempt
from progression, check the server log for its ID. The affected stock project
and its dependent projects step aside. Eligible weapons return to individual
placement. Restore the gun or edit the project to recover the branch.
Keep custom files and IDs outside the reserved
`taczweaponblueprints:grouped/` project path. Custom references to missing
nodes can prevent a reload.

See the [example packs](../examples/research-projects/README.md) and
[project and permission reference](research-projects.md) for acquisition
rules, manual milestones, recipe scope and optional providers.
