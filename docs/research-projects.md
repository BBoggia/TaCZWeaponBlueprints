# Research Projects and crafting permissions

For pack authors testing a new profile, use a separate world with matching
client and server builds. Classic remains the default. Try [Grouped](grouped-research.md) for six ready-made weapon branches. Use the [Research Designer](research-designer-workspace.md#group-rewards-and-add-milestones)
to create projects and milestones or define them directly in a datapack.
Custom permissions can restrict third-party TaCZ Workbench recipes and
ordinary recipes in player crafting grids. Machines have separate rules.

## Find and research a project

Select the pack's profile in Research Purchases on Forge or the profile
selector in Quick Setup on NeoForge. Open the Research Bench or Portable
Research. The Tech Tree shows individual weapons, projects and milestones
together. Each project has one tile for all its rewards.

- Drag anywhere on the tree to move, including over a tile. Scroll to zoom
  toward the pointer. Shift-scroll moves sideways. Turn on **Scroll to pan**
  to scroll up and down and use Ctrl-scroll (Command-scroll on Mac) to zoom.
  **Reduce Motion** makes zoom changes instant.
- Press **F** to fit the whole tree and **F** again to return. Use **+** and
  **−** to zoom or **0** for 1:1. When tiles are tiny, click once to zoom
  into the area, then choose a tile. Hover over a short branch heading to
  see its full name.
- Open search with the magnifying glass or Ctrl+F. Type a name, category
  or ID. Use Up and Down to browse matches, then press Enter or click
  the result. Searching for a weapon such as P320 opens its project and
  highlights the matching recipe. The surrounding path stays visible.
  If available, use the filter to find partial projects or melee recipes.
  Press Esc to leave search, then Backspace to return to your previous
  view. Backspace also takes you back after you follow a prerequisite.
- Open **View options** to switch between branches and weapon types,
  adjust spacing and links, or change the grid, scrolling and motion.
  The same menu includes zoom controls on small screens.
- Choose a tile to see its rewards, requirements and cost. Details open
  beside the tree when there is room. On smaller screens they cover the
  tree until you close them. Press Esc to back out of review, then close
  details with **×** to return to the full tree.
- **Have** shows the currency balance and the materials the bench can
  apply to this purchase. An **or** row accepts any of the listed items.
  Each item counts once, even when it could meet two requirements.
- Select a target to see the full path and total cost. The numbers on the
  tree match the list. Choose **Research full path** to check the purchase.
  Open a **+** row for its cost. Finish separate requirements first.
  Use Page Up and Page Down to scroll. Use Tab to focus the details, then
  Up, Down and Enter to open a step or follow a link.
- Confirm only when you want the entire path. Hold the button if you enabled
  hold to confirm. Research teaches the listed rewards. A crafting permission
  makes a recipe available. Printing puts a blueprint or document in your
  inventory to study. You still craft the item yourself.
- Moving focus to search or another control cancels a keyboard hold. Release the
  key before holding it again. If your resources change during confirmation,
  choose **Review again** to check the current cost.
- If the Tech Tree fails to load in a profile with projects, press F5 or use
  **Retry** in the details panel. Retrying refreshes the tree without repeating
  a purchase.
- Select a blueprint in the Blueprint Journal and choose **View in Tech Tree** to
  see what unlocks it. The Journal is read-only. Leave Spectator mode to view
  a tree that uses projects. A group with a concealed reward stays hidden until
  the server can reveal all its members.

With **Undiscovered Blueprint Detail** below **Full Details**, each
player must discover or learn every blueprint in a project before it
appears. Datapack restrictions still apply. Milestones and projects that
only grant permissions have no blueprint discovery requirement. If you
disable discovery tracking or use `research_only` rewards, choose **Full
Details** or provide another way to discover each blueprint.

A project cannot teach a missing reward with `research_enabled` set to
`false`. Players who already know that reward keep their progress and can
research the rest. Use `blueprint_only` to require a reward from another source.

If the server's cost mode removes all charges, direct research of a project
or milestone requires `options.free` set to `true`. For example, a server
that charges only materials needs an ingredient cost on each paid project.
Automatic currency prices alone cannot cover that case. Confirming a project
with every reward already learned remains free. Printing has its own
`allow_free_print` setting.

## Choose stable IDs

| What the ID names | Where it applies | Example |
| --- | --- | --- |
| Node | One profile | `example:fundamentals` |
| Blueprint | The same knowledge across profiles | `example:b` |
| Permission | One provider and output across profiles | `example:navigation` |
| Recipe | One way to produce a result | `example:compass` |

Each node owns an ordered list of rewards, called grants. An unlock is the pair
of its type and ID. A blueprint and a permission can have the same name and
still represent different knowledge. A grant can have only one owner in a
profile. Multiple recipes can refer to the same unlock.

Existing profile and rule formats 1 through 5 keep their meaning. A rule that
matches several blueprints still configures individual entries. The server
resolves Classic placements, entry points, tiers and prices before building the
project catalog. In that catalog, an explicit project replaces its members'
individual nodes in the specified profile. A Classic prerequisite for a member
continues to refer to that member. Other profiles keep their own nodes.

## Define a project

Place one JSON file per node in
`data/<namespace>/taczweaponblueprints/research_projects/`. The file name
controls datapack overrides. The `profile` and `id` fields together identify
the node. Use the same path to replace a file in a higher-priority pack.

This example uses the test profile and three example blueprint IDs. Replace
them with a loaded profile and blueprint IDs from your catalog.

```json
{
  "format": 1,
  "profile": "example:classic",
  "id": "example:fundamentals",
  "kind": "project",
  "display": { "name": "Fundamentals", "icon": "minecraft:paper" },
  "placement": { "category": "weapons", "branch": "example:basics", "rank": 0 },
  "grants": [
    { "type": "blueprint", "id": "example:a" },
    { "type": "blueprint", "id": "example:b" },
    { "type": "blueprint", "id": "example:c" }
  ],
  "requirements": [],
  "cost": {
    "points": 30,
    "ingredients": [{ "items": ["minecraft:paper"], "count": 2 }]
  }
}
```

| Field | Meaning and defaults |
| --- | --- |
| `format` | Required integer `1` for both new resource types. |
| `profile`, `id` | Required namespaced IDs. Two files cannot define the same node in one profile. |
| `kind` | `individual` has exactly one grant. `project` has 1–64 distinct grants. `milestone` has an empty `grants` list. |
| `display` | Required `name` of 1–128 characters and a registered item `icon`. Optional `description` up to 512 characters. |
| `placement` | Required `category` of `weapons`, `ammo` or `attachments`, a namespaced `branch` and integer `rank` from 0 to 1,000,000. Blueprints must belong to the chosen category. A branch does not create a prerequisite. |
| `grants` | Each entry needs a `type` of `blueprint` or `permission` and its `id`. Optional integer `weight` defaults to 1. Only weighted shares allow other values, up to 1,000,000. |
| `requirements` | Defaults to an empty list. See the examples below. |
| `cost` | Optional for blueprint grants. Omit it to sum the effective currency prices of the members. List project materials separately. Permissions need a cost or explicit free mode. Milestones need a cost. Use integer `points` and up to six ingredient entries. Server cost settings still apply. |
| `tier` | Defaults to the highest member research tier, or 1 without a blueprint. An explicit tier must be 1, 2 or 3. |
| `visibility` | Defaults to `full`. Other levels are `hidden`, `silhouette`, `name` and `preview`. Profile and server limits still apply. |
| `enabled` | Defaults to `true`. Server and category settings can suspend an entry. |
| `shares` | `proportional` by default. Other modes are `weighted` and `fixed`. |
| `completion` | `automatic` by default. Use `manual` for an explicit confirmation. |
| `acquisition` | `standard` by default. Other modes are `research_only` and `blueprint_only`. The latter accepts only blueprint grants. |
| `mandatory` | Defaults to `false`. Only a milestone can be mandatory. |

A milestone requires `"shares": "fixed"`, `"completion": "manual"`, standard
acquisition and an explicit cost. Ordinary milestones can be purchased as
part of a route. Complete mandatory milestones separately.

## Specify what must be learned

Every outer group must be satisfied. Inside a group, any one alternative
suffices. To require all of Fundamentals and a mandatory Workshop milestone,
put each condition in a separate group.

```json
[
  [{ "type": "node", "id": "example:fundamentals" }],
  [{ "type": "gate", "id": "example:workshop" }]
]
```

To require only blueprint B or the Navigation permission, use one group.

```json
[
  [
    { "type": "blueprint", "id": "example:b" },
    { "type": "permission", "id": "example:navigation" }
  ]
]
```

Node and gate references stay within the current profile. An unlock reference
identifies just the specified reward. A gate must be the only entry in its
group and must point to a mandatory milestone. Disabling **Require Earlier
Research** skips ordinary purchase requirements and keeps mandatory gates.
The structural links remain available for placement and validation.

## Progress and acquisition

An automatic project is complete when the player knows every grant. A blueprint
learned elsewhere counts immediately. Carrying blueprints, fragments or a
Research Document grants no credit. Adding a reward leaves just that reward
to learn. A manual project also requires confirmation. Once its grants are
known, confirmation costs nothing. Use a priced milestone for a separate fee.

A grant can override a project's `standard` acquisition mode. For example,
`{"type":"blueprint","id":"example:b","acquisition":"research_only"}`
keeps that reward inside project research. A restricted project cannot be
relaxed by overriding an individual grant.

| Mode | How the player learns it |
| --- | --- |
| `standard` | Through the project or an allowed independent source. |
| `research_only` | Through a research purchase or an authorized Research Document. Independent physical blueprints, starter grants, loot, trades, Research Data and the Blueprint Analyzer cannot supply this knowledge. |
| `blueprint_only` | Learn this blueprint independently before buying or studying the project. Its price and grant are excluded from automatic totals and documents. Verify that your pack provides a usable source. |

Changing these rules keeps prior knowledge. Operators can inspect the active
profile with `/gg research project <player> <node>`. The result distinguishes
missing purchases and missing external blueprints. A learned-progress reset
also clears paid milestones, manual confirmations and crafting permissions.

## Pricing and document options

Place an optional `options` object alongside `cost`. This example charges
80% of the base currency price, scales materials with missing grants and lets
a player who finished the project print a copy at half the original price.

```json
{
  "percent": 80,
  "proportional_materials": true,
  "reproduce": true,
  "copy_percent": 50
}
```

| Option | Default | Meaning |
| --- | --- | --- |
| `revision` | `1` | Positive integer. Increase it to invalidate old documents and manual confirmations. Renaming or moving a node keeps them valid. |
| `percent` | `100` | Currency multiplier from 1 to 10,000 percent. |
| `proportional_materials` | `false` | Scale each merged ingredient by the missing share and round up. Otherwise charge the full materials on a nonempty purchase. |
| `free` | `false` | Waive currency and ingredients. Omit the cost or supply an empty zero cost and keep the default percentage. Milestones still need a cost entry. |
| `transferable` | `true` | When false, only the original buyer can study the document. Players can still move it. |
| `require_study_prerequisites` | `true` | Check ordinary prerequisites at study when earlier research is enabled. A mandatory gate always applies. |
| `reproduce` | `false` | Allow players who completed the project to print copies. Applies to projects only. |
| `copy_percent` | `100` | With reproduction enabled, multiply the original currency price by 1 to 10,000 percent. Materials stay at full price. |
| `allow_free_print` | `false` | Explicitly permit printing when both active cost channels charge nothing. |

With `proportional` shares, a 30 Scrap project with three purchasable grants
costs 20 Scrap when one is known. With `weighted` shares, set a positive
integer `weight` on each grant. A 100 RP price with weights 60, 25 and 15
costs 40 RP when the first grant is known. With `fixed` shares the price
stays at the full amount until all rewards are known. Currency rounds up once.
Only applicable complete fragment sets can reduce a missing blueprint's share.
For example, with three equal shares at a fixed price of 30 Scrap, a 50%
discount on the last missing reward saves 5 Scrap. The player pays 25 Scrap.
Creative players skip personal research costs only when both the server
and the project's profile allow it. Classic entries use their own research
rules together with the server setting.
A failed purchase preserves payment and fragments.

## Research Documents

In physical mode, a project produces one unstackable Research Document.
Ordinary individual blueprints keep their existing item. Restricted individual
rewards can require a document. A milestone takes effect directly. Study
required blueprints or documents before confirming a milestone or a
manual project. Confirmation cannot teach missing parent rewards. Printing
requires the prerequisites and the full price, even for partial knowledge or
Creative players. A player who has yet to complete a project may pay again
for a replacement. A completed player needs reproduction enabled.

Study consumes one valid document and grants only the missing original rewards.
If the player knows them all, the item stays in hand. Adding a reward never
expands an old document. An incompatible change to the original rewards,
project revision, acquisition rules or recipe output blocks study. Restore
the compatible definition and reload before retrying.

The issuing world's overworld data stores up to 4,096 outstanding documents.
Every dimension uses this same record. The item carries a one-use ticket.
Duplicating the item cannot duplicate the authorization. Back up this record,
inventories and player progress together. A different world cannot verify
the ticket. Lost items still occupy a record. When the limit is reached,
players must study existing documents before new ones can be issued.

## Restrict a TaCZ Workbench recipe

Add a file such as
`data/example/taczweaponblueprints/research_unlocks/navigation.json`.
The file defines the global permission `example:navigation`. Add
`{"type":"permission","id":"example:navigation"}` to the grants of a
project with an explicit cost. Provide a way to earn it in each playable
profile. A permission applies to the listed recipes even in a profile
without a granting project.

### Select exact recipes

```json
{
  "format": 1,
  "provider": "tacz:custom",
  "output": "minecraft:compass",
  "recipes": ["example:compass", "example:field_compass"],
  "crafting_tier": 2
}
```

Both recipes must produce a plain compass. One purchase unlocks both.
Other compass recipes keep their usual access. Use 1–64 distinct recipe
IDs. The Workbench must support the tab, accept the recipe through its
filter and meet the crafting tier when tier checks are enabled.
`crafting_tier` accepts 1, 2 or 3 and defaults to 1.

### Select an item or tag

- **Item** — Omit `recipes` from the example to cover all supported
  TaCZ custom recipes for the plain item. An empty array is invalid.
  If an item also has variants, select exact recipes instead.
- **Item tag** — Set `provider` to `tacz:item_tag`, set `output` to the
  tag ID without a leading # and omit `recipes`. You must include
  `"dynamic_tag": true`. Every reload updates membership. Players who
  already learned this permission gain access to newly included plain items.
  Removed recipes return to normal access unless another rule covers them.
  Use separate item permissions to keep the original selection fixed.
- **Variant** — Set `provider` to `tacz:variant` and list exact recipes.
  For an item named `example:tool` with a `ResearchVariant` string of
  `red`, use `"output": "example:tool/red"`. The marker must be the only
  custom data on the output. Use 1–64 lowercase letters, digits, underscores,
  dots or hyphens. Display names and other item data cannot identify variants.

For the variant example, use this item inside the TaCZ custom result.

```json
{"id":"example:tool","components":{"minecraft:custom_data":{"ResearchVariant":"red"}}}
```

Use third-party recipe IDs and supported ordinary item outputs. Existing
guns, ammo, attachments, ammo boxes and magazine recipes keep their own
rules. Reserved recipe and item namespaces, special recipe subclasses and
unrecognized item data cannot be claimed through this provider.

### Add LesRaisins melee research

This option targets LesRaisins Tactical Equipements 0.4.4. Install the same
version on the server and clients. The default tree stays unchanged. To
require research for the dagger, create
`data/example/taczweaponblueprints/research_unlocks/dagger.json`.

```json
{
  "format": 1,
  "provider": "lrtactical:melee",
  "output": "lrtactical:dagger",
  "recipes": ["lrtactical:melee/dagger"],
  "optional": true,
  "crafting_tier": 1
}
```

Add `{"type":"permission","id":"example:dagger"}` to a project's grants.
The dagger, karambit and baseball bat share the item ID `lrtactical:melee`.
Use a separate permission for each weapon. For the others, replace
`dagger` in the example with `karambit` or `baseball_bat`. A single project
can grant several permissions together.

The LesRaisins table still controls which recipes it offers. Research adds
no tabs to stock Workbenches. If you raise `crafting_tier`, give
`lrtactical:smith_table` a matching or higher external workstation tier.
The Research Bench tier controls when players can learn the project.

Keep `optional` set to `true`. If the provider or recipe is missing,
affected projects become unavailable. Restore the same permission and
weapon IDs to reuse saved knowledge. These rewards grant crafting access.
They do not create gun blueprints, fragments or Blueprint Analyzer recipes.

### Check access and coverage

Disabling blueprint progression restores normal TaCZ access. To keep a
specific permission active, set `"enforce_when_disabled": true` in that
permission. Make sure players can obtain the required knowledge before
turning progression off. The server checks saved knowledge and the current
recipe again before taking ingredients. A missing optional route suspends
the entire permission, including its remaining routes.

Capture the running server and review the Designer diagnostics before
export. Check which Workbenches can craft each result and look for
unrestricted alternatives. Captured permission files remain dependencies
of the exported profile. Keep the original pack installed.

## Restrict player crafting recipes

Place `example:navigation` in
`data/example/taczweaponblueprints/research_unlocks/navigation.json`. Here the
file path supplies the permission ID. Both example recipes must exist and
produce a plain compass. Use `{"type":"permission","id":"example:navigation"}`
as a grant in a node with an explicit cost.

```json
{
  "format": 1,
  "provider": "minecraft:crafting",
  "output": "minecraft:compass",
  "recipes": ["example:compass", "example:alternative"],
  "optional": false
}
```

**Exact recipes** use 1–64 distinct IDs. The example restricts only those two
recipes. If the vanilla compass recipe is present, players can still use it.
A recipe can belong to only one permission or Classic blueprint, including aliases.

**All supported recipes for an item** use the same file with the `recipes`
field omitted. The server checks the installed recipes again on reload.
For example, this version includes the vanilla compass recipe and both
custom alternatives when installed.

```json
{
  "format": 1,
  "provider": "minecraft:crafting",
  "output": "minecraft:compass"
}
```

Use **Projects → Grid recipes** in a fresh Designer capture to check the
recipe IDs. Select a row to copy its recipe ID. The validation report
flags other supported routes to the same item that remain open.

The 2×2 inventory and 3×3 crafting table accept ordinary shaped and shapeless
recipes with plain results, including modded items using those recipe types.
Until the player learns the permission, the result slot stays empty. Recipe
books and viewers may still show the recipe or arrange ingredients. Vanilla
limited crafting can require a recipe-book unlock as well.

These rules only control crafting. Players can still find, trade and use the
item. Check stonecutting, machines, automated crafting, special recipes,
custom menus and results with extra item data separately. The vanilla
Crafter in Minecraft 1.21.1 is outside this scope. Creative inventory access
stays unchanged. A player using a supported grid still needs the permission.
Workbench tiers do not apply. Disabling blueprints lifts the restriction
unless the permission sets `enforce_when_disabled` to `true`.

If an integration may be absent, set `optional` to `true`. A missing provider
or recipe then disables all routes for that permission and the affected nodes.
The log identifies the missing route. A different output still rejects a new
definition. Give a different provider or output a new permission ID. The server
remembers that association across reloads, including temporary removals,
until it stops.

## Check a reload

Run `/reload` on a test server. Look for `Compiled research catalog` in the
server log. Resolve unknown IDs, duplicate owners, conflicting recipes,
category mismatches, impossible mandatory milestones and cycles before retrying.
A project cannot require its own grant, even through another node.

A rejected update retains the committed data. If the live recipe manager has
already changed, recovery rechecks each recipe and suspends every route for
an affected permission. Fix the recipe or use a new permission ID, then run
`/reload` again. A successful reload rebuilds the indexes together.

Use canonical `namespace:path` IDs up to 256 characters and whole numbers.
Each node supports 64 requirement groups and 64 alternatives in total.
Groups must be nonempty and references unique. Project dependency chains are
limited to 64 nodes. The catalog allows up to 4,096 files of each new type,
4,096 nodes per profile and 65,536 combined grant, requirement and recipe
references. Unknown fields, duplicate JSON keys and explicit nulls are invalid.
