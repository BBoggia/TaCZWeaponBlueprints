# Release validation reference

This reference explains the technical evidence required for a release of
[TaCZ] Weapon Research & Blueprints. Use the shorter
[release checklist](release-checklist.md) for the reusable prepare, validate,
and publish workflow.

## Live Tech Tree sign-off

Record the exact JAR hash, loader, dependency versions, profile, save copy
and GUI scale. Run the [current bench checks](research-tree-manual-qa.md#live-tech-tree)
on that artifact in integrated play and with two cold dedicated clients.
Test without viewers, then with each supported viewer separately. Repeat
with an upgraded save. Compare learning, permissions and inventory after
dimension travel, death, reconnect and restart.

Compare cold open, warm selection, purchase and idle exploration on the
same hardware with matched data, camera, inputs and player state. Record
client frame intervals, server tick work, traffic and time until a usable
offer separately. Keep screenshots and record outstanding failures and
untested cases per loader. Require uncoached player observations before
signing off on learnability. Automated certification covers only the
checks it runs.

## Research Projects

Use a clean test installation and a separate copy of an existing world.
Record the exact addon hash, loader, dependencies, settings and datapack
order. Keep test players and their inventories separate from personal saves.

1. Start with Classic. Compare each player's Journal, learned recipes,
   pending recipes, fragments, currency and history with the backup.
   Save, restart and check again. Version 6 keeps the previous player data.
2. Select [Grouped](grouped-research.md). Use two players with different
   balances. Buy a branch while the other player learns a member independently.
   Check the remaining materials, price and crafting access for each player.
   Repeat after death, dimension travel, reconnect and a profile change.
3. Test direct learning and printed documents separately. Try a stale
   confirmation after a reload. Check for a single charge and one combined
   update on success. A rejected purchase must preserve the inventory.
4. Load the [project examples](../examples/research-projects/README.md).
   Check restricted and alternative recipes, both player grids, the
   Workbench and the optional melee provider present and absent. Check
   revocation with an existing result in the output slot.
5. Repeat with exploration disabled and each currency mode. A balance
   change alone must leave a current tree intact. Check that unrelated
   advancements do not cause a new progression publication.

## NeoForge 1.21.1

The NeoForge branch requires JDK 21. Its regression, artifact, and installed-game
commands are documented in [NeoForge development](neoforge-development.md#packaged-runtime-matrix).
Run the complete packaged runtime matrix before `certifyReleaseCandidate`.
Then run `verifyPublicationReadiness` after preparing the release version and
public copy. Evidence and JARs are under `build/neoforge/`; each game result is
bound to the exact artifact and verification fixture.

The sections below describe the preserved Forge 1.20.1 release process on
`v1.3.8`, which uses JDK 17 and Forge reobfuscation. Those commands and report
formats are not the NeoForge certification contract.

## Automated validation

Run:

```text
./gradlew cleanTest build --warning-mode all
./gradlew certifyReleaseCandidate
```

The first command runs the tests, reobfuscates the mod JAR, and validates the
packaged metadata, JSON, loot-modifier index, and archive hygiene. The second
also rejects unresolved publication choices, including a development version,
pending Unreleased entries, or the stock Forge MDK license. Run it only after
choosing and preparing the release version; it is expected to remain blocked
during development. The selected root license is packaged into the verified JAR.
Certification rejects a non-JDK-17 runtime and writes
`build/reports/release-candidate.json`; retain that report with the exact JAR it
describes.

For physical currency and Research Data changes, also use the
[research economy validation guide](research-economy-validation.md). It covers
the candidate artifact, two connected clients, item conservation, reloads,
and saved-player compatibility.

The build also runs `verifyTieredProgressionReleaseContract`. This integration
gate requires clean preset, authored and automatic tree, workstation,
Blueprint Fragment, Progression Gate, migration, lifecycle, and TaCZ
compatibility suites. It opens the exact reobfuscated JAR, verifies the runtime
classes and recipes for all three Bench tiers, fragments, native
crafting enforcement, public criterion API, and supplemental packets, and
writes `build/reports/tiered-progression-release.json`. Confirm the report pins
`tiered-progression-fragments-gates-v1`, protocol 70, player-data version 6,
server-config version 5, the default presets and thresholds, and the same JAR
SHA-256 used by the final candidate report. A passing report remains marked
`requires_runtime_matrix`; it is not evidence that multiplayer and in-game
checks were completed.

The candidate report also records the research-workstation ownership and
presentation contract: the permanent fullscreen research-only Bench, the
Blueprint Analyzer with one input, one output, three station tiers, seven
context-sensitive server actions, and two-block station models. It records
recipe discovery, artifact checks, and the still-required manual-QA matrix.

Confirm `unifiedTechTree.viewOrder` contains only `tech_tree` and that
`dormantCompatibilityViews` lists `branches` and `all_weapons`. Neither dormant
view may be reachable from compact controls, the fullscreen rail, search,
recommendations, portals, publication fallback, or restored client state.

Confirm the candidate report records exact/category/subgroup progression
exemptions as live policy, exact idempotent starting grants as durable
knowledge, and the no-award grant policy. Exercise representative exemption
removal and starter-list removal before release; only the former should revoke
access, while neither may delete learned progress.

Confirm the candidate report records `journal_getting_started`, optional JEI
and EMI versions, generic-information-only viewer content, and `none` for both
recipe transfer and hidden catalog enumeration. Run the onboarding and viewer
presence/absence cases in the manual matrix; compile-only API success does not
prove optional runtime classloading.

The build also runs `verifyResearchGuidanceReleaseContract`. Its Phase 9
stabilization gate opens the reobfuscated JAR and requires the runtime classes
and English translations for
the tracked research goal, server-authoritative route, exact currency and material
progress, Affordable Now filter, Recent Journal view, and fullscreen minimap.
It binds 21 named route, allocation, lifecycle, packet, persistence, rollback,
scale, input, migration, cost-mode, compatibility, navigation, paging, and
lost-response invariants to exact clean JUnit cases and writes
`build/reports/research-guidance-release.json`. Confirm the report pins
`research-guidance-qol-v1`, protocol 70, player-data version 6, client-settings
version 3, 16 packaged feature classes, the 4,096-node public limit, and
eight-target affordability batches. The release-candidate report must
reference the same contract and report.

This automated evidence does not certify visual hierarchy, pointer feel,
narration quality, translated text fit, or simultaneous-player behavior in a
running game. Complete the research-guidance checks in
`docs/research-tree-manual-qa.md` before publication.

`verifyResearchGuidanceCandidateHandoff` is the Phase 10 boundary between that
automated evidence and hands-on release testing. It rejects drift in the full
Phase 9 report, including its feature order, compatibility tuple, packaged
surface counts, limits, unique passed invariants, and manual-QA path. It then
writes `build/reports/research-guidance-candidate-handoff.json` with SHA-256
identities for the source report, exact manual-QA matrix, and exact JAR. A
passing handoff is explicitly marked `requires_manual_qa`; it must never be
interpreted as proof that the unchecked runtime matrix has been completed.
Artifact verification requires this handoff, and release-candidate
certification rejects a handoff whose JAR digest differs from the candidate it
is describing.

Confirm the candidate report records the setup assistant as
`discovery_pacing_only`, with all four presets, preview plus explicit
confirmation, preserved custom values, unchanged player progression, and export
format 1. On a disposable world, assess an empty catalog and a loaded add-on
catalog, preview every preset, apply one with `confirm`, switch back to
`custom`, and verify the original custom values become effective again.

The build also runs `verifySharedLayoutKernelMigration`. It rejects any live
production reference to the two compatibility-only Research Tree engines,
missing shared-kernel source, or non-client registration of the visual layout
policy. Packaged-artifact verification separately requires every kernel and
configuration class plus all twelve localized setting surfaces.

The build also runs `verifyTaperedAutomaticTopologyContract`. It pins automatic
topology `tacz-gun-placement-v13`, Research Tree protocol 70, export format 22,
and the canonical-coordinate/decision/finalized-rank publication contract;
requires clean server planning, finalization, diagnostics, client layout,
network, and packaged-data suites; and writes
`build/reports/tapered-automatic-topology.json`. Confirm the JAR manifest and
release-candidate report contain the same tuple.

The build also runs `verifyAutomaticPublicationRecoveryContract`. It requires
clean health/recovery tests and localized operator diagnostics, pins publication
health contract `staged-failure-recovery-v1`, and writes
`build/reports/automatic-publication-recovery.json`. Confirm the report lists
all four publication states and all six rebuild stages, and that the JAR
manifest contains the same health contract.

The build also runs `verifyGroupedPrerequisiteAcceptanceContract`. It requires
all 20 named Phase 7 semantic and integration invariants to resolve to exact,
clean JUnit cases and writes
`build/reports/grouped-prerequisite-acceptance.json`. Confirm the report pins
`truth-tables-integration-v1`, protocol 70, export format 22, and
`grouped_routes_v1`, and that the JAR manifest and release-candidate report
contain the same acceptance contract.

The build also runs `verifyGroupedRouteRolloutContract`. It requires the Phase
7 acceptance report plus 20 exact Phase 8 rollout invariants and writes
`build/reports/grouped-route-rollout.json`. Confirm it pins
`grouped-routes-v1-rollout-v1`, records the grouped merge interval as ignored,
labels the group-aware route-balance guard plus its separate legacy-AND
compatibility guard, and keeps Weapons
enabled while Attachment and Ammunition research remain disabled. Confirm the
JAR manifest and release-candidate report contain the same rollout contract.

The build also runs `verifyGroupedRouteSelectionContract`. It consumes the
Phase 8 rollout evidence, requires 12 clean Phase 9 selection/economy/client
invariants, and writes `build/reports/grouped-route-selection.json`. Confirm it
pins `group-aware-route-balance-v1`, the grouped
`group_aware_route_balance_v1` guard, the separate legacy union guard, the
8.0x proven-imbalance threshold (with 4.0x retained as a p95 warning), protocol
59, and export format 22. Confirm the
JAR manifest and release-candidate report contain the same selection contract.

The build also runs `verifyGroupedRouteStabilizationContract`. It consumes the
Phase 7–9 reports, requires the exact Phase 10 migration, disclosure, packet,
cache, save-compatibility, scale, and viewport cases, and writes
`build/reports/grouped-route-stabilization.json`. Confirm it pins
`default-rollout-migration-v1`, records `grouped_routes_v1` as the packaged
default, retains explicit or omitted `legacy_and` as the compatibility
fallback, and never permits semantic fallback after grouped-generation
failure. Confirm the JAR manifest and release-candidate report contain the same
stabilization contract. Before public release, also complete the report's
manual acceptance items from `docs/research-tree-manual-qa.md` at normal and
maximum zoom-out.

The build also runs `verifyHybridRouteGenerationContract`. It requires the six
exact Phase 11 profile, scheduling, planner, canonical-cost, diagnostics/export,
and quality-audit cases and writes
`build/reports/hybrid-route-generation.json`. Confirm it pins
`deliberate-hybrid-generation-v1`, records `hybrid_routes_v1` as an explicit
opt-in while preserving `grouped_routes_v1` as the packaged default, limits
scheduled mandatory gateways to at most one per eligible transition rank, and
records export format 22. Confirm the JAR manifest and release-candidate report
contain the same hybrid-generation contract.

The build also runs `verifyGroupedVisualRefinementContract`. It requires the
exact Phase 12 clean-boundary, severe-underfill guard, capacity-forced split,
one-column bounded-state, dense shared-row, single-family/authored cohesion,
end-to-end responsive-family wrapping, ordinary and maximum valid
multi-junction clearance, branch-gutter, terminal, hybrid-authority, and
287/4,096-scale cases and writes
`build/reports/grouped-visual-refinement.json`. Confirm it pins
`branch-aware-visual-refinement-v1`, declares client-only visual geometry,
preserves semantic ranks and canonical AND-of-OR authority, retains the
tree-owned dynamic-width and 15% zoom contracts, and leaves
`grouped_routes_v1` as the packaged default. Confirm the JAR manifest and
release-candidate report contain the same visual-refinement contract. The
automated report does not replace the before/after Minecraft screenshots in
`docs/research-tree-manual-qa.md`.

For the unified Tech Tree, packaged-artifact verification reconstructs the
exact release data and requires a format-2 dynamic-band tree, a contiguous
explicit-rank 53-weapon bundle bounded to nine nodes per rank, preserved
format-1 opt-in placement data for 95 attachments and 24 ammunition types,
Glock 17/RK-6/9mm authored roots, same-domain monotonic prerequisites, complete
authored root reachability, correctly routed kind fallbacks, and all live or
data-referenced localization. It also requires the format-2 packaged profile
to publish/research Weapons only while retaining disabled Attachment and Ammo
domain policies. The automatic merge interval is validated as bounded policy,
not frozen to one release value; it is explicitly ignored by
`grouped_routes_v1` and remains active only where the legacy strategy/layering
classification says so. Format-2 layering has no required levels-per-tier
value. Do not certify from source-only JSON inspection; this
gate intentionally reads the reobfuscated JAR.

For the unified Research Tree release, artifact verification also requires the
exact 53-weapon recipe-backed connected default progression, preferred Glock 17 root, complete
seven-group membership, curated-overview defaults, runtime classes, and localized
UI surface. Runtime-log verification rejects Research Tree invariant exceptions
and crash reports that identify this mod even if the normal startup markers were
reached first.

For automatic add-on placement, artifact verification requires exactly one
built-in profile targeting the default tree in bounded `connected` mode with
format-2 dynamic layering, a two-weapon foundation, a population-resolved
tree-owned 9–20-node layer capacity, no configured bands, and
`place_connected` review handling, the pinned TaCZ 1.1.8 mechanical-v2 and
capability-v3 references and fingerprints, all runtime authority classes, and
nonblank operator diagnostics. Confirm the packaged format-4 profile selects
`capability_v3`, while omission remains the migration-safe `mechanical_v2`
default. Confirm the release report records formula `tacz-gun-capability-v3`,
reference `tacz-1.1.8-capability-v3`,
capability metric fingerprint
`2ab8c81e48fff1ba1a419c85423c5981e13fe9eeac8dba9f6f8e4170e2e42d89`,
placement `tacz-gun-placement-v13`, dynamic layering, the 4:3 population formula,
a configured 9–20 width range plus the baseline effective width, authored-slot
reservation, and a 15% manual zoom floor,
a branch-aware shared trunk, deterministic 100%–20% second-parent taper through
the lower three quarters and specialization, branch-local upper requirements,
third-parent-only legacy merge intervals, group-aware alternative-route balance
evidence plus legacy RP-union-closure rejection evidence,
two-occupied-rank automatic edges at normal catalog scale, a depth-safe
scale-aware bound at the 4,096-item ceiling, and progressive branch-envelope spacing,
adaptive one-to-three-member terminal clusters with full-metric safeguards,
bounded four-point score tolerance, and explicit truncation diagnostics,
family-preserving responsive row boundaries and bounded ten-pixel lanes for
additional any-of junctions,
tree-owned optional/dynamic/configured presentation bands, the 4,096-candidate
ceiling, protocol 70, export format 22, and packaged automatic prerequisite
strategy `grouped_routes_v1`. Confirm canonical branch coordinates
round-trip for every automatic member, two-family layouts receive a visible
gutter, planned and published ranks are reported separately, and complete
automatic semantic rows remain together when authored occupancy forces a lift.
Confirm generated any-of pairs converge through one diamond and one outgoing
arrow, singleton requirements retain direct arrows, selected-node details say
`Requires one of`, anonymous alternatives remain counts, and satisfaction-only
updates change gate state without invalidating cached layout geometry.
Confirm status and export also report the `distributions-warnings-v1` grouped-
route quality contract: effective alternatives, ancestry/cost distributions,
phase fan-out and family density, branch entries, single-route chains, and
terminal affordability. Observed warning counts are evidence, not release
thresholds.
Confirm the same surfaces expose the `evidence-gate-v1` motif decision: the
representative grouped fixture retains current routes, named motif prototypes
appear only for decisive semantic signals, incomplete authority cannot
authorize a prototype, and pre-junction crossings remain manual visual evidence.
For a current connected publication, status must report equal candidate,
canonical-coordinate, decision, and finalized-rank counts with `complete=true`.
Confirm the export contains the topology audit, per-weapon authoring evidence,
and current economy review. Historical authored-policy fixtures retain a
418-unit weapon-only baseline and 218 finite award units. Those reference
figures are not a live automatic-tree price or the current Scrap supply. Use
the resolved export for the installed catalog and enabled cost policy.

For compatibility-sensitive changes, repeat the dedicated-server and client
smoke tests documented in `docs/operations-and-migration.md`.
Validate their complete logs with:

```text
./gradlew verifyRuntimeSmokeLog -PsmokeKind=client -PsmokeLog=<client-log>
./gradlew verifyRuntimeSmokeLog -PsmokeKind=server -PsmokeLog=<server-log>
```

For Journal/research releases, complete one integrated-server Research Bench
interaction pass:

- obtain a blueprint, Research Bench, and Research Data in separate fresh-player
  checks and confirm each path unlocks the same Blueprint Analyzer recipe once;
- craft the Blueprint Analyzer and confirm the Research Bench is not consumed
  or required;
- place the Blueprint Analyzer facing north, east, south, and west; confirm the paper
  intake faces the player, the top/side/control textures remain correctly
  oriented, the inventory icon is centered, adjacent faces do not disappear,
  and its selection/collision outline matches the shaped model;
- place the bench with two horizontal spaces available, verify both parts face
  correctly, and confirm interacting with either part opens the same menu;
- break each half in separate tests and confirm the complete bench is removed
  with exactly one item drop; confirm pistons cannot split the bench;
- browse without exposing inventory slots, select an unlearned blueprint, and
  verify the exact currency and player-inventory material preview in its tooltip;
- confirm single and double clicks only select, the Research button sends one
  request while pending, and confirm the Bench exposes no tab or turn-in action;
- confirm insufficient currency, missing ingredients, and unmet prerequisites
  consume nothing;
- in the packaged `DIRECT_LEARN` mode, complete one research transaction and
  confirm the recipe is learned immediately, no physical blueprint is created,
  and the exact currency/material cost is consumed;
- select an unlearned node several ranks above the learned frontier and confirm
  the numbered path appears before **Research full path**, the preview reports aggregate currency and
  every displayed material count, and one confirmation learns the target plus
  the deterministic shortest prerequisite closure while charging shared nodes
  once; repeat without enough currency and without one material and confirm no node,
  currency, recipe alias, or inventory slot changes;
- test mandatory any-of joins with shared prerequisites, one already learned
  route, one progression-exempt alternative, two equal-length routes with
  different materials, and one blocked alternative; confirm the globally
  shortest combined closure wins regardless of current inventory, learned and
  progression-exempt routes cost nothing, remaining ties use stable currency cost,
  total-material-unit, then resource-ID order, and blocked alternatives are
  never silently traversed;
- preview a path with more than six material predicates in compact and
  fullscreen modes; confirm both report the additional material-type count and
  readiness still reflects the complete server allocation;
- temporarily select `CREATE_BLUEPRINT`, complete one compatibility transaction,
  and confirm exactly one normal physical blueprint is produced without
  learning until that item is used; restore `DIRECT_LEARN` afterward;
- open the dedicated Blueprint Analyzer, recycle one learned duplicate, and
  confirm exactly one item is consumed for the complete configured award;
- place an eligible unloaded, attachment-free TaCZ item in the Blueprint
  Analyzer and confirm its logical target, physical count, currency cost, material
  counts, customization warning, and output readiness match server policy;
- reverse engineer once and confirm the exact physical count, currency, and materials
  are consumed, exactly one protected physical blueprint appears in the
  extract-only output, and discovery occurs without learning the recipe;
- repeat with an occupied output, stale inventory, insufficient ammo batch,
  loaded gun, and attached gun and confirm every state consumes nothing;
- close the Analyzer with unused input and unclaimed output and confirm both
  return exactly once;
- keep a bench open across `/reload` and confirm its preview refreshes while the
  next action uses the new policy; confirm the research tree publication also
  refreshes without briefly showing a partial graph.

Complete and retain the environment details and results from
`docs/research-tree-manual-qa.md`. This includes GUI scales 1 through Auto,
minimum window sizes, long translations, mouse/keyboard/narration, two players,
content-pack removal and restoration, protocol mismatch, model orientation, and
the required release screenshots.

Record the actual Weapons count for the installed packs. With Attachments and
Ammo disabled, verify that each category explains why it is empty and offers
no purchasable nodes.
Learn one attachment and one ammunition blueprint physically to confirm their
non-tree route still works. Then use a disposable format-2 profile with those
domains enabled, record all three authored domain counts and entry nodes, and
exercise fullscreen switching and one research transaction in each re-enabled
domain. Automated certification does not mark these runtime boxes complete.

For automatic-placement sign-off, use one representative add-on weapon pack and
complete the `independent`, `distributed`, `connected`, reload, rollback, and
status/inspect/export agreement cases in the manual matrix. Maximum-fixture and
packaged-resource tests do not prove a real pack's TaCZ recipes or in-game
interaction behavior.

For economy sign-off, confirm the candidate report's `researchEconomy` section
records physical Scrap plus Data analysis defaults, shared reconstruction,
independent supply controls, and the current packaged policy resources. The
older `researchPointEconomy` section is explicitly a historical pinned-policy
reference. Its 1/3/6 Data values describe legacy redemption, and its catalog
costs must not be treated as current automatic-tree prices.

Complete the [economy handoff checklist](research-economy-release-handoff.md)
against the intended pack and final candidate. Exercise both currencies with
analysis and legacy redemption, disabled Data, independent loot/award switches,
full inventory, stale requests, finite-claim retry, and previewed withdrawals.
Banked near-cap checks remain relevant only in banked mode. Confirm Note,
Report, and Dossier loot modifiers coexist with blueprint and Scrap supply
without duplicate global-index entries. Preserve native evidence and the final
artifact hash separately from automated reports marked `requires_manual_qa`.

## Research Designer acceptance

Use disposable integrated and dedicated worlds with the packaged mod. Capture
as an operator, create a small custom tree through the editor, change a cost,
and simulate both a funded and an unfunded player. Include a split with an OR
prerequisite group and a hidden or disabled domain. Export through the UI, follow
the installation instructions, select the required profile, and reload.

Compare the installed Research Bench with the draft and simulation: blueprint
IDs, visibility, requirements, total currency/material costs, and actual unlocks.
Exercise a mouse action and keyboard navigation. Preserve a player's existing
learned blueprint, ordinary fragment archive, analysis fragment archive, and
unused banked RP across installation, reload, disconnect and reconnect. Account
for independent advancement rewards when measuring inventory changes.

Check capture denial as a nonoperator and after permission loss. Disconnect
with a capture pending, then reconnect; no incomplete or previous connection's
capture may become available. A deliberately saved local authoring project is
separate from this transient network state.

Open missing-content and missing-art drafts, long labels, minimum-size layouts,
and recovery copies. Replaced previews must not replace current results or fill
the work queue. Leaving a property or simulation page cancels its obsolete work.
A cancelled preview leaves the draft intact and offers Retry.

Run the full build from a source-only copy without local notes or existing build
outputs. The release checks reject acceptance probes in the JAR. Graph timing
comparisons are development measurements, not portable performance guarantees;
record hardware and separate CPU scene preparation from native rendering.

## Villager trading acceptance

For changes to the Gunsmith, Ballistics Researcher, or purchased-item analysis,
complete the [villager release matrix](villager-release-validation.md). Retain
the native acceptance record with the exact candidate SHA-256 alongside the
normal release-candidate report.
