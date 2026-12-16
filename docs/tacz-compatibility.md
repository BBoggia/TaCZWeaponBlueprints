# TaCZ compatibility

## Forge 1.20.1 target

Version 1.3.14 uses the official TaCZ 1.2.0-hotfix for Minecraft 1.20.1
Forge, Modrinth file `4yAbMXbz`. The required TaCZ range remains `[1.2.0,)`.
[Official Forge hotfix and release notes](https://modrinth.com/mod/timeless-and-classics-zero/version/4yAbMXbz)

The workbench screen, menu, block entity, recipe, and loot-injection classes
the addon integrates with are unchanged from 1.2.0. Blueprint research and
crafting use the same hooks with either TaCZ file.

## Workbench recipes

The 1.3.14 checks used Forge 47.3.0 on the dedicated server and 47.4.10 on clients, using Java 17.
A pack can supply a native equipment recipe with no blueprint entry. It can
appear when the workstation supports its tab and the recipe passes its filters.
Recipes for managed items still require the corresponding access. A missing,
disabled or invalid recipe does not gain access through this rule.

In Survival, a Crafting Workbench checks how many items each selected slot
can supply. If a slot is locked or two ingredients compete for the same
stack, it looks for another combination. If the inventory supplies fewer
items than it promised, the Workbench cancels the craft and returns the
items it received. The original slots get the first chance to accept them.
Any remainder goes to the player's inventory or drops nearby if it's full.

For a pack report, include the exact pack and TaCZ versions, workstation,
active filters, recipe ID and whether the recipe appears on the native TaCZ
table. Check `latest.log` for `Workbench recipe diagnostics` on both sides.
A server reload can replace a recipe or change a station filter. Check again
after the reload finishes. Coverage of ordinary equipment uses a test recipe
and does not certify every third-party content pack.

## Integration changes

- Workbench tab membership now targets `lambda$getRecipe$3`, and crafted-output
  tracking targets `lambda$doCraft$4`. The native server crafting entry point
  still enforces blueprint access and physical workstation permissions.
- TaCZ copies recipe results through `getResultItem` before splitting them
  into legal output stacks. The addon preserves that split and its remainder
  reduction, then stamps each emitted weapon. Forge recipes still supply their
  own IDs through `getId`; no NeoForge recipe-holder or data-component code is
  used in this integration.
- All three Crafting Workbenches expose `tacz:dmr`. Marksman blueprints appear
  in the Rifle Blueprints creative tab and use gun artwork sizing and naming.
  Subgroup settings offer `dmr`, and automatic placement uses the sniper
  fallback score band when weapon evidence is unavailable.
- Free factory attachment choices no longer count as removable attachments
  during physical-item inspection. Both TaCZ's virtual-factory marker and
  membership in the gun's declared factory choices are required. An unmarked
  physical copy of the same attachment still blocks consumption.

The inspected blueprint catalog, item identity, ammo recovery, weapon evidence,
artwork, native block-entity menu, and loot-injector APIs retain the signatures
used by the addon. The new JEI recipe selection path still reaches the addon's
selection guard and native crafting authorization. These are static findings,
not runtime acceptance results.

## Existing worlds and packs

No addon configuration or saved player knowledge is rewritten by these changes.
Existing 1.1.8 research reference catalogs remain historical scoring baselines.
New recipe-backed weapons continue to enter the server's blueprint catalog.

TaCZ moved some weapons, including the MK14, into the `dmr` category. Review
pack rules or configured exemptions that select only `rifle` or `sniper` if
they should also apply to those weapons. Custom crafting workbench definitions
with explicit tab lists need `tacz:dmr` too.

Install the same addon build on the client and server. For hotfix testing, use
the 1.3.11 Forge build with the Forge TaCZ file on both sides.

## Release validation

The packaged 1.3.11 addon ran on a Minecraft 1.20.1 Forge 47.4.10 client and
dedicated server with the official TaCZ hotfix. The client selected a blueprint
in the Research Bench, confirmed that an unlearned recipe was hidden in the
Tier 3 Crafting Workbench, learned its physical blueprint, and found the recipe
in the native TaCZ screen. The server retained player progression through a
datapack reload and shut down cleanly.

The release checks used a fresh world. Existing-world upgrades, third-party
gun packs, TaCZ Magazines with the hotfix, and Forge recipe-viewer combinations
remain outside this runtime check.

The 1.3.12 development build also ran on a dedicated Forge 47.4.10 server with
TaCZ 1.2.0-hotfix and TaCZ Magazines 0.2.0-Beta. The server built its Creative
tabs with 25 ammo blueprints. After a datapack reload, magazine discovery
accepted 160 families and 160 recipes.
