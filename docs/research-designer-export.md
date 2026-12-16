# Share and install a custom Tech Tree

Open **Project → Export** in the Research Designer. Review the required
profile, dependencies, settings, and compatibility notes, then choose **Export
files**. The Designer validates the draft and reads the generated resource bytes
back through the normal research codecs before reporting a local export.
Unresolved errors and unfinished field inputs block export.

Exports appear under `taczweaponblueprints/designer/exports/<name>/` in the game
folder. Choose a new name for each export; existing exports are never overwritten.

| File | Purpose |
| --- | --- |
| `datapack.zip` | Installable research definitions and `pack.mcmeta`. |
| `editable-project.zip` | Portable source project, current recovery checkpoint, and captured context when present. |
| `export-review.json` | Required profile, dependencies, captured settings, source assumptions, validation notices, and datapack checksum. |
| `INSTALL.txt` | Installation and activation instructions. |

The datapack uses the running Minecraft version’s datapack format (48 for
Minecraft 1.21.1). The review screen, export report, and installation instructions
use the same version information. It contains only definitions
owned by the project's namespace. TaCZ gun packs, external definitions, and other
mods remain dependencies. Supply custom artwork or translations in a separate
resource pack. The server does not need the editable project bundle.

## Import an editable project

In the project chooser, select **Import project**, then **Open folder**. Put the
editable project ZIP in that imports folder and enter its filename, including
`.zip`. Select **Review bundle**, inspect its title and contents, then select
**Import as new project**. If the ZIP changes after review, review it again before
importing; this includes changes to recovery text or captured context.

Import creates a new local project identity. Stable node, blueprint, and resource
IDs retain their meaning. The current source and recovery checkpoint are included;
session Undo history, camera position, and synthetic player scenarios are not.
Captured context travels with the bundle, so reopening does not need the original
host's capture folder. Captures can become stale when server settings or content
change. Project bundles reveal full authored information, including hidden
blueprints; share them with that in mind.

Unsupported versions, unexpected files, duplicate entries, invalid checksums,
unsafe paths, symlinks, and oversized archives are rejected. Import never extracts
archive paths into arbitrary locations or overwrites an existing project.

## Activate the datapack on a server

Enabling a ZIP loads its definitions. The **Active Research Profile** setting
chooses the Tech Tree. These steps work for a single-player world or a server.
The commands require operator level 2 or the server console.

1. Back up the world. Check the dependencies in `export-review.json`.
   On the completed export screen, select **Copy profile ID**. The same ID and
   expected tree appear in `INSTALL.txt`.
2. Copy only `datapack.zip` into the world's `datapacks` folder. Enable the pack
   and run `/reload` or reopen the world. Verify `/datapack list enabled`.
3. Use **Copy status command** and run it in chat. For example, run
   `/gg research status mypack:profile` for a project with that ID. Check
   the profile and tree sources. Save the current setting for rollback.
   If the command would exceed the chat limit, use **Copy list command**.
   Run `/gg research profiles` to browse loaded IDs. Click an ID to copy it.
4. Review the impact. The profile can change Blueprint Analyzer odds, crafting
   rules and fragment behavior. It applies to all players and all worlds sharing
   this installation's server configuration. Install the required pack in each
   affected world.
5. Open **World & Server Settings → Advanced Settings → Datapacks and
   compatibility → Active Research Profile** while connected. Choose a loaded
   entry or paste the ID. Select **Queue**, then **Apply**. To cancel a queued
   change, use **Discard**.
6. Run `/gg research status`. Confirm the setting matches the export, the
   profile is loaded and the server is serving the expected tree. Check a
   distinctive branch at the Research Bench. Player progress and visibility
   rules can affect which nodes each player sees.

The NeoForge picker reads the server's list when you open or refresh settings.
The title comes from the linked tree. Always compare the full ID. The list can
be shorter than the command output on large servers. You can still paste an
exact ID, including one for a future pack. Applying a missing ID can leave the
Tech Tree empty. Refresh settings after changing packs or when another operator
applies an edit. Review pending changes before keeping them.

### If the tree looks wrong

- **Loaded but unchanged.** Compare the ID you checked with the configured ID.
  The profile and tree can come from different packs. A higher-priority pack
  can replace either definition, or individual rules and entries. Resolve
  duplicate IDs and reload. An unknown source does not confirm which ZIP won.
- **Reload failed.** Fix the first error in the server log, reload and check
  again. The command distinguishes retained definitions from incomplete
  recovery. A loaded profile can still belong to the previous successful load.
- **No tree.** Verify dependencies, the exact ID, the Blueprint Journal,
  category settings and the profile's research rules.
- **Switch back.** Restore the previous ID and save. The command remembers
  the last change during the current server session. After a restart use your
  recorded ID. The bundled default is `taczweaponblueprints:duplicate_recovery`.

External progression gates, inventory delivery, and survival resource supply are
not proven by detached export validation. Test them on the destination server.
The Designer only writes local exports; it never installs a pack into the
connected world or changes server settings.

## Archive contract

Generated definition JSON uses canonical object ordering; ZIP entries are sorted,
with fixed timestamps and uncompressed storage. Re-exporting identical semantic
resource content produces identical datapack bytes. Project/capture identity and
other review metadata are kept outside the datapack.

Bundles use a versioned manifest with SHA-256 checksums. Import review records
the SHA-256 of the entire archive, and import checks that same digest before
writing the new project. Informational compiler notices do not block export;
errors do.

ZIP input and total expanded data are limited to 96 MiB, individual entries to 32 MiB, and entry count
to 16,384. Exported research definitions have a stricter 2,000,000-byte limit.
Multi-disk and ZIP64 archives are unsupported. These limits protect local import;
checksums detect corruption and are not a signature of the author's identity.

Files are written into a temporary export directory and flushed before the final
directory is published. A failed write does not report success or expose a partly
written final export. A process crash may leave a hidden temporary directory,
which is not treated as an export.
