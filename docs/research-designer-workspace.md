# Research Designer workspace

Open **Research Designer** from the title or pause menu, use
`/researchdesigner`, or assign **Open Research Designer** in Controls.
You can open and edit saved local projects without joining a world.

## Start with installed weapons

Join a world as an operator and choose one of these starting points:

- **Edit Current Tree** copies the current tree and its saved weapon catalog.
- **Create New Tree** starts with an empty canvas and the server’s items and settings.

Both require operator permission level 2 and a server with the matching mod
build. **Blank** creates a blank local draft without a catalog; it is mainly useful
for advanced document work. **Import project** opens a shared editable bundle.
Opening or saving a project leaves the active server tree unchanged.
Leave the title blank to generate a name, or enter a title before starting.
If a local project matches this world’s tree and settings, **Edit Current Tree**
offers to resume it or start a new copy. Opening a new tree and leaving without
editing or saving creates no project.

## Check player crafting recipes

Open **Projects → Grid recipes** with a current server capture. Search by
output, recipe ID or permission ID. Each row shows the item, recipe and
permission recorded at capture time. Select a row to copy the recipe ID.
Use these IDs in a [player crafting permission](research-projects.md#restrict-player-crafting-recipes).
Reload the datapack and capture again to check the results. The list covers
ordinary player grids. Check machines and special recipes separately.

## Check custom crafting access

Define [Workbench permissions](research-projects.md#restrict-a-tacz-workbench-recipe)
in a datapack. Capture the active profile after reloading it. Review the
matching stations, missing recipes and alternative routes in the validation
report. A warning about an unrestricted alternative means players can still
make the same result by another route. Update the permission file and
capture again if that access was unintended.

## Add melee weapons

Capture a server with [LesRaisins melee recipes](research-projects.md#add-lesraisins-melee-research).
In **Projects**, upgrade a copy if prompted and review profile access.
Choose **Add melee research** to start a group, or **Add individual** and
choose the Weapons category for one reward. In **Choose rewards**, search
for a weapon such as `dagger`. Select the weapons, set the price and
Research Bench tier, then review the changes before applying them.

The Designer includes new melee permissions in the export. Captured
permissions still depend on the original pack. Check the listed recipes
before installation. Players can filter Projects by **Melee** in the
Research Bench and Blueprint Journal when melee rewards are visible.

## Group rewards and add milestones

1. Start with a server capture. Add the weapons you want to the canvas.
   Choose **Projects** in the top bar. If prompted, **Upgrade a copy** keeps
   the original document intact. Open **Projects** again on the copy.
2. If you see **Review profile access**, read the warning before applying.
   The stock profile hides projects even when individual weapons are visible.
   This option enables the tree and full visibility for the entire profile.
   Entries that inherit those defaults can become visible before discovery.
   Individual overrides, server limits and disabled categories still apply.
3. Shift-click entries on the canvas or in the weapon list, then choose
   **Projects → Add project**. You can also use **Choose rewards** to search
   the entries already placed in your tree. Use one category per project.
   **Add individual** gives one reward its own explicit node.
   **Add milestone** creates a manual checkpoint without an item reward.
4. Enter a name and choose an icon. Automatic pricing adds currency costs only.
   To charge materials, select a base price and use **Advanced → Add a material**.
   Automatic tier uses the highest member tier. Advanced settings also control
   placement, acquisition, documents and partial progress.
5. Use **Prerequisites** to require a specific blueprint, a whole project or a
   milestone. Grouping keeps outside links to specific blueprints. Resolve any
   OR group that mixes selected and unselected alternatives before combining.
   Review internal links carefully because one purchase replaces those steps.
   When you change rewards, the editor recalculates the links it added for
   those rewards. It keeps links you added yourself. Older drafts and captured
   datapacks lack this history, so check their existing links before adding
   a prerequisite as a reward. Save the editable bundle to keep that history.
6. Choose **Review** and read the changes, then **Apply**. Use **Undo** for the
   entire edit. The canvas retains individual entries for layout and splitting.
   Reopen the saved node under **Projects** to test, edit or split it. Replace
   whole-project dependencies before splitting. Use **Save** on the toolbar
   to persist the document.

**Test** inside a project uses a simulated player. Try a known first reward,
fragments, a lower bench tier, or printing. **Repeat** uses the previous
result. The main **Test** screen supplies inventory and player assumptions.
Verify external conditions, document delivery and actual item availability
on the target server.

## Apply a tree to the current world

1. Join as an operator with permission level 2. Choose **Edit Current Tree**
   or **Create New Tree**. A blank offline draft cannot be applied.
2. Edit the tree and finish any open fields. **Save** keeps your local project.
3. Choose **Project → Apply to World** in singleplayer or **Project → Apply to
   Server** in multiplayer. The server checks the current draft, including
   edits since your last save. Review the target profile, counts and warnings.
4. Choose **Confirm change** to update research for everyone in this world.
   Open research, analysis and trading menus close. Learned blueprints remain
   saved. To continue editing, copy the updated tree.

When you copy a tree, the Designer offers to resume a matching project from
this world or server. Older projects and copies from other servers remain
available in the local project list. The source hint stays on your computer.

Apply lists added and removed blueprints, cost and prerequisite changes,
layout edits and project changes. An unchanged copy leaves the world and
its revision history untouched.

Under **Restore tree**, choose **Previous version** to go back one change.
Choose **Use datapacks** to clear the world override, even if a missing
dependency prevents the saved tree from loading. Review and confirm either
choice. Returning to installed datapacks ends the current restore history.
Neither choice undoes player progress.

Each world can override one profile at a time. Changing the active profile
in settings leaves the override attached to its original profile. Switch
back to that profile to update or restore it. The server keeps revisions
under `<world>/taczweaponblueprints/designer/` across reloads and restarts.
Include this directory in world backups. Applying leaves installed datapacks
and shared configuration files intact.

## Share a tree

Export through **Project → Export**. Keep the editable bundle private if it
contains secret rewards. Install the datapack ZIP, reload and select the
profile named in the export instructions. An enabled pack can still be
inactive if a different profile is selected.

## Build a first branch

1. Open the **Add** tab, search for a weapon by name, and click its catalog entry.
   It becomes a starting node without prerequisites.
2. Select that node and choose **Add next**. Click another weapon to add it below
   the selected weapon and connect it in one action.
3. Keep adding weapons to make a split from that same parent. Press Escape when
   finished, or select a different parent and choose **Add next** again.
4. Drag a node to arrange it. The outlined destination shows where it will land.
   Drop into a named branch to change its membership.
5. Choose **Test** to check a simulated player, then **Project → Export** when ready to
   create a datapack.

Catalog entries already in the tree say **In tree** and select that node instead
of creating another copy. The category button switches between weapons, ammo,
and attachments. The Bench filter uses the saved catalog's research tier.

The catalog scrolls independently of the canvas. Use its scrollbar or mouse wheel;
Page Up/Down moves through results, and Up/Down moves between focused weapon rows.
Search stays visible. A checkmark means the weapon is already in the tree; hover
or keyboard-focus a row for its full name and details. Fit and zoom controls sit
inside the canvas. The top **Project** menu holds Back, Export, Advanced and help.
The project name carries an asterisk while changes are unsaved.

## Connections and groups

**Connect** makes the selected weapon a prerequisite: select the parent, choose
Connect, then click the weapon that should come after it. Escape cancels the
connection. Duplicate required links, self-links and cycles are rejected.

Select a node and open **Unlock after…** to see and edit its requirements. Each
listed group is required. A group containing alternatives means that any one
of those weapons is sufficient. **Add prerequisite** lets you choose whether
all selected weapons are required or any one will do. Adding an ordinary
connection preserves existing alternatives.

Shift-click nodes to select several, then choose **Group selection** and name the
branch. The **Groups** tab lists branches; clicking a branch header also opens
its controls. Branches have separate canvas regions. Collapse hides a branch's
own nodes in this editing view without changing the document. Nested branch
settings and broader arrangement tools remain under **Project → Advanced**.

Moving a node changes placement and branch membership. It preserves prerequisites,
costs and Research Bench requirements. Dependent nodes can move to later rows to
keep the prerequisite order valid. Routine additions, connections and moves apply
immediately and can be undone. Broad arrangement and deletion that leaves broken
references open a review first. Deleting a prerequisite retains surviving
references so research cannot silently become easier.

## Edit research rules

The selected node's inspector contains cost, materials, Research Bench tier and
prerequisites. Use a whole number for cost, then **Apply**. Escape while editing
that field restores the previous cost. Costs use the currency from the saved
server settings. **Materials** offers item search and quantity controls.

The Research Bench button cycles through tiers and the inherited default.
**More research rules** opens detailed properties, including visibility,
discovery, availability, and inherited/effective values. **Project → Advanced** retains
mapping, nested branches, templates and other document tools.

On wide windows the inspector appears beside the canvas. Clicking empty canvas
space clears the selection and returns that space to the tree. On narrower
windows the **Node** tab uses the left panel. Very small windows use the detailed
forms for costs and prerequisite editing to keep controls reachable.

## Navigate and repair drafts

Drag empty canvas space to pan, scroll to zoom, or choose **Fit**. Arrow keys pan
and `F` fits the view outside text inputs. `E` opens Advanced. Use **Project → How to build** for help. Tab and Enter navigate buttons, catalog entries and forms; advanced tools
also provide selection and arrangement forms for keyboard use.

The Build canvas keeps incomplete nodes visible while you repair them. An
unassigned node offers **Assign a weapon**. **Issues** lists validation messages
and can select the affected node. It also provides Cancel/Retry for background
checks. Missing local artwork uses a blueprint item fallback.

Build shows editable branch regions and placement order. **Test → Player view**
uses the gameplay renderer and disclosure rules, so its spacing and visible
content can differ. Draft nodes are never inserted as fabricated gameplay nodes.
Checks use saved dependency facts, not the connected player's inventory or
current server state. A failed check leaves the draft available for editing.

## Save, recover and export

**Save** or `Ctrl+S` saves the project. `Ctrl+Shift+S` saves a separate project
identity. Undo/Redo buttons and `Ctrl+Z`, `Ctrl+Y`, or `Ctrl+Shift+Z` operate on
project history outside text inputs. On macOS, use Command instead of Ctrl.
Camera changes do not add Undo entries.

When you leave with changes, **Save** updates your local project, **Discard**
returns to the last save, and **Cancel** keeps the editor open. Apply unfinished
fields before saving or choose **Undo unfinished fields** to clear just those
inputs. The camera, category and selection are stored separately.

The Designer backs up changes in the background. A **Draft** label means
there are unsaved edits or unfinished fields. Choose **Resume** to inspect
them. Discarding a draft with no earlier save moves it to local Trash.

The project list shows recent edits first. Select a project to rename it,
duplicate it or delete it. Save a draft before renaming. **Delete** asks for
confirmation and moves the project folder to `taczweaponblueprints/designer/trash/`.
Shared captures, exports and installed datapacks stay in place.

Projects live beneath the game directory in
`taczweaponblueprints/designer/projects/<project UUID>/`; saved captures are in
`taczweaponblueprints/designer/captures/`. Hover the project name in the top toolbar for save status, the project
location and capture date. The date describes saved context, not a live server check.

A conflicting disk edit is not overwritten. Save a separate copy or reopen the
externally changed project. Abrupt termination can lose changes newer than the
last completed checkpoint. Unsupported documents are not silently rewritten.

**Project → Export** creates an installable datapack and a separate editable project bundle
after review. Installing that datapack, choosing pack priority and activating
its profile remain explicit server steps. See [export and installation](research-designer-export.md),
[player simulation](research-designer-simulation.md), and
[troubleshooting](research-designer-troubleshooting.md).
