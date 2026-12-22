# Research Path Purchases

By default, players can select a blueprint in the Tech Tree and learn it
along with the earlier blueprints it requires (`DIRECT_LEARN`). The server
calculates the preview. When a player confirms, the server repairs legacy
knowledge, calculates the route again and checks that it matches the quote
before charging the player.

Numeric costs use physical Scrap by default or optional banked RP. The
[currency guide](research-currency-configuration.md) defines cost channels and
inventory scope. This guide covers how the server selects and checks a route.

## Require earlier research

**Server Settings → Research Progression → Require earlier research**
(`requireEarlierResearch`) is a shared server setting. It defaults to on,
including for existing worlds. The route rules below describe that default.

Turn it off to let players research a visible, eligible blueprint on its own
at the Research Bench or through Portable Research. The server checks that
blueprint's discovery, tier, milestones, exclusions, price and materials.
Players pay only its cost. With direct learning they learn only that recipe.
No skipped blueprint grants an unlock or a reward. Crafting rules still apply.

**Pack authors** should put a mandatory milestone on every blueprint it must
protect. A milestone on an earlier blueprint alone will be skipped. The server
still validates the original Tech Tree and uses it to assign tiers and prices.
Players see the same branches and tiers without requirement lines or path
totals. The Research Designer keeps the links for editing and uses the
captured setting for simulation. Older captures assume the setting is on.

Changing the setting invalidates pending quotes. Review the new price before
confirming again. Turning the setting back on restores the original routes.
Players keep what they learned, but a later purchase can require missing
earlier blueprints to complete a path. It never charges twice for a learned
blueprint.

## Route semantics

- Requirement groups remain ANDed.
- A learned alternative satisfies its group only when its own effective
  prerequisites contain a complete learned route to a root. Missing ancestry
  can be included in the purchase without charging the learned support again.
  A progression-exempt alternative satisfies its group without adding cost;
  a progression-exempt selected target remains ineligible.
- Every nondominated alternative closure is retained while mandatory groups
  are combined. Shared prerequisites are deduplicated before the globally
  shortest closure size is selected.
- Among globally shortest closures, remaining ties use payable currency units, total
  material units, and canonical blueprint IDs. Live currency and inventory affect
  readiness without changing the selected route.
- The winning closure is ordered prerequisite-first and the selected target is
  appended last.
- Missing content, blocked or disabled research, progression exemptions,
  undisclosed server-selection policy, discovery requirements, stale policy,
  cycles, and collection limits fail closed. Another valid any-of alternative
  may still be selected.

This produces one deterministic prerequisite-first closure for the current
player state. Affordability never causes a longer structural route to replace
a globally shortest one.

Exact planning is deliberately bounded. One purchase may unlock at most 1,024
blueprints, one prerequisite path may be at most 64 nodes deep, one node may
retain at most 4,096 nondominated closures, and one request may explore at most
262,144 route states. Policy lookups, route merges, dominance comparisons,
copied closure references, and canonical-key work also have deterministic
ceilings. An emergency time fuse is a final safety net rather than a route
selection input. Oversized paths and route frontiers fail closed with distinct
action results instead of silently falling back to a locally greedy route.

## Economic and transaction authority

The payable currency and material predicates of every distinct planned node are
combined. Equivalent item-list or tag predicates are aggregated, then a sparse
maximum-flow allocation resolves overlapping inventory choices exactly.
Physical currency joins those material demands in the same allocation, so an
item cannot pay both requirements with the same unit. Only main inventory and
hotbar slots pay. A Creative bypass is evaluated per node; partially bypassed
routes charge only the remaining nodes.

Before mutation, the server verifies the full active-currency amount, exact material
allocation, canonical learning targets, and learned/discovered/legacy-recipe
collection capacity. It snapshots inventory, saved RP, learned blueprints,
discoveries, and recipe aliases. Payment and learning then occur on the server
thread in prerequisite-first order. If consumption or any learning commit
fails, every snapshot is restored and the transaction reports failure rather
than exposing a partial route.

Gameplay currency awards are published as one ordered batch only after the full
transaction commits. The batch reconstructs intermediate learned/discovered
counts for milestone thresholds and synchronizes presentation help once. The
synchronized result balance therefore describes the balance immediately after
paying the path and before any award callbacks.

## Preview and compatibility

Protocol 62 retains the planned unlock count, complete material-type count,
explicit oversized/complex/unavailable planning states, append-only matching
action results, and an opaque server-authored route-and-quote fingerprint.
The numeric currency field is always the aggregate payable cost. At most
six material rows are transferred and rendered; when more exist, compact and
fullscreen presentation report how many additional types belong to the full
cost while readiness still reflects the exact complete allocation.

If a safety bound prevents planning, the preview carries the explicit failure
state without presenting the selected node's individual cost as though it were
the full path economy.

An automatic tree must also have a current, complete generated publication.
The route planner accepts only prerequisite groups and roots authorized by that
same publication revision. A stale or failed rebuild and a published graph with
no complete authorized route fail separately, without consuming currency or materials.

The client returns the preview fingerprint when Research is pressed. The server
repairs legacy knowledge and prepares a fresh route from one current catalog,
research, automatic-publication, configuration, access-policy, and
player-knowledge context. If that route, quote, or result mode differs, the
server rejects the stale action, publishes a replacement preview, and consumes
nothing. Currency identity and policy revision are part of that quote. Otherwise
the same prepared plan enters the atomic transaction; planning is not repeated
between approval and commit. Current currency and inventory
are checked during that transaction rather than included in route identity, so
ordinary affordability changes do not select a different path.

The client permits only one outstanding selection or Research request of each
kind per open Bench. The server reuses an unchanged selection, limits rapidly
changing selections and repeated Research actions per Bench, caps admitted
planning work across each server tick, and briefly remembers an exact complex
general-route failure. These controls are bounded and do not substitute an
approximate route or weaken any prerequisite.

Select a target to see the numbered path and combined cost. Choose
**Research full path** and expand a row with **+** to see its cost.
Some servers can show only the total and step count. Selecting a tile,
opening the review and expanding steps are free. Confirm to buy the entire
route.
A cancelled hold requires a fresh press. The client never retries a payment
automatically.

`CREATE_BLUEPRINT` produces one physical blueprint. With **Require earlier
research** on, players must meet its prerequisites before printing. With it
off, a player can print the selected blueprint alone when the resulting item
allows learning without earlier research. The recipe stays locked until the
player learns the item. Separate learning restrictions on traded, analyzed,
reconstructed or looted blueprints still apply.
