# Try project datapacks

Use the examples for your Minecraft version in a test world. Back up the
world and existing packs first. Copy one or more of the folders below into
the world's `datapacks` directory. Each folder has its own `pack.mcmeta`.
Run `/reload`, check `/datapack list enabled` and select
[Grouped](../../docs/grouped-research.md). These examples extend that
profile. They leave Classic selected until you change the setting.

- **training** adds Handgun Training with two standard rewards. Complete
  the Workshop Exam manually before researching Compact Training. Its MP5
  requires research. Field Study requires an independent Rhino blueprint.
  Keep an external source such as a physical blueprint available. The pack
  does not distribute it.
- **navigation** adds two TaCZ Workbench recipes to the pistol tab.
  Navigation unlocks exactly `workshop:compass` and all supported plain
  TaCZ custom outputs in the `workshop:timepieces` item tag. The tag starts
  with the clock. Adding another item extends the permission for existing
  owners on reload. Other compass recipes, vanilla crafting, loot and
  machines outside this provider can still supply items.
- **dagger** uses the optional LesRaisins melee provider. Dagger Training
  stays unavailable until the matching dagger recipe and provider are
  installed. No other example requires the add-on.

To undo the example, remove its folder and reload. Restore the backup if
you need the original player knowledge as well. See the
[author guide](../../docs/research-projects.md) before changing IDs or
restricting other recipes.
