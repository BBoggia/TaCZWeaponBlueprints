package com.gamergaming.taczweaponblueprints.progression.project;

import java.util.*;
import com.gamergaming.taczweaponblueprints.TaCZWeaponBlueprints;
import com.gamergaming.taczweaponblueprints.capabilities.IPlayerRecipeData;
import com.gamergaming.taczweaponblueprints.init.ModConfigs;
import com.gamergaming.taczweaponblueprints.item.BlueprintItem;
import com.gamergaming.taczweaponblueprints.progression.*;
import com.gamergaming.taczweaponblueprints.progression.currency.ResearchCurrencyPolicy;
import com.gamergaming.taczweaponblueprints.progression.currency.ResearchCurrencyPayments;
import com.gamergaming.taczweaponblueprints.progression.gate.ProgressionGateEvaluator;
import com.gamergaming.taczweaponblueprints.progression.project.ProjectPlanner.*;
import com.gamergaming.taczweaponblueprints.progression.workbench.*;
import com.gamergaming.taczweaponblueprints.research.catalog.*;
import com.gamergaming.taczweaponblueprints.research.catalog.ResearchNodeDefinition.*;
import com.gamergaming.taczweaponblueprints.research.catalog.ResolvedResearchCatalog.Node;
import com.gamergaming.taczweaponblueprints.resource.research.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;

/** Server-only menu offers. Only the server resolves the path, costs, bindings and document contents. */
public final class ProjectService {
    private ProjectService() {}

    public static Optional<IPlayerRecipeData> data(ServerPlayer player) {
        return player.getCapability(com.gamergaming.taczweaponblueprints.init.ModCapabilities.PLAYER_RECIPE_DATA).resolve();
    }

    public record Result(ResearchNodeId target, Action action, int nodes, List<UnlockKey> learned,
            int paid, int balance) {}

    public static final class Offer {
        private final UUID token = UUID.randomUUID();
        private final ServerPlayer owner;
        private final java.util.function.Predicate<ResearchNodeId> visible;
        private final ResearchWorkbenchContext context;
        private final ResearchCatalogPublication catalog;
        private final ResearchCurrencyPolicy currency;
        private final Plan plan;
        private final List<ItemStack> slots;
        private final ProjectOfferResources resources;
        private final net.minecraft.nbt.CompoundTag knowledge;
        private final boolean creative;
        private final ResearchRouteFingerprint fingerprint;
        private final Optional<Failure> refusal;
        private boolean consumed;

        private Offer(ServerPlayer player, IPlayerRecipeData data, ResearchWorkbenchContext context,
                ResearchCatalogPublication catalog, Plan plan, java.util.function.Predicate<ResearchNodeId> visible) {
            this.visible = visible;
            this.owner = player;
            this.context = context;
            this.catalog = catalog;
            this.currency = ModConfigs.BLUEPRINT.currencyPolicy();
            this.plan = plan;
            slots = ProjectTransaction.snapshot(player.getInventory().items);
            knowledge = data.serializeNBT().copy();
            var materials = plan.materials();
            var assessment = ProjectTransaction.assess(plan, catalog, currency, data, slots, materials);
            resources = new ProjectOfferResources(slots, currency, materials, assessment.needsFreeSlot());
            refusal = assessment.refusal();
            creative = player.isCreative();
            fingerprint = ResearchRouteFingerprint.createProjectQuote(plan, catalog,
                    ModConfigs.BLUEPRINT.progressionSnapshot(), creative);
        }

        public boolean affordable() {
            return refusal.isEmpty();
        }

        public Optional<Failure> refusal() { return refusal; }
        public boolean resourcesMatch() {
            return owner.isCreative() == creative && resources.matches(owner.getInventory().items);
        }

        public int balance() {
            return ResearchCurrencyPayments.balance(currency, slots, data(owner).orElse(null));
        }

        /** The transaction already proved full coverage on a payable offer. Only a
         * shortage needs another allocation, on the very same inventory snapshot. */
        public java.util.function.IntUnaryOperator materialCoverage() {
            var requirements = plan.materials();
            if (affordable()) return i -> requirements.get(i).count();
            var allocation = ResearchCurrencyPayments.previewMaterials(currency, slots, plan.points(), requirements);
            return i -> allocation.map(a -> a.allocatedForIngredient(i)).orElse(-1);
        }

        public UUID token() { return token; }
        public ResearchRouteFingerprint fingerprint() { return fingerprint; }
        public void cancel() { consumed = true; }
        public Plan plan() { return plan; }

        public Optional<Result> confirm(ServerPlayer player, UUID confirmation) {
            if (consumed || !affordable() || player != owner || !token.equals(confirmation)
                    || !ResearchWorkbenchAuthority.validForResearch(player, context)) return Optional.empty();
            consumed = true;
            var current = evaluate(player, context, plan.target().id(), visible).value().filter(Offer::affordable).orElse(null);
            if (current == null || current.catalog != catalog || !plan.equals(current.plan)
                    || !fingerprint.equals(current.fingerprint) || !currency.equals(current.currency) || creative != current.creative
                    || !knowledge.equals(current.knowledge) || !resources.matches(current.slots))
                return Optional.empty();
            var data = data(player).orElseThrow();
            var transfer = plan.prints() ? print(player, catalog, plan) : null;
            return ProjectTransaction.execute(plan, catalog, currency, data, player.getInventory().items, transfer)
                    .map(receipt -> finish(player, data, plan, receipt));
        }
    }

    public static Optional<Offer> prepare(ServerPlayer player, ResearchWorkbenchContext context, ResourceLocation target) {
        return quote(player, context, target).filter(Offer::affordable);
    }

    public static Optional<Offer> quote(ServerPlayer player, ResearchWorkbenchContext context, ResourceLocation target) {
        return evaluate(player, context, target, ignored -> true).value();
    }

    public static Evaluation<Offer> evaluate(ServerPlayer player, ResearchWorkbenchContext context,
            ResourceLocation target, java.util.function.Predicate<ResearchNodeId> visible) {
        if (!live(player) || target == null || !ResearchWorkbenchAuthority.validForResearch(player, context))
            return Evaluation.refused(Failure.CHANGED);
        var catalog = ProgressionPolicyAccessService.currentResearchCatalog().orElse(null);
        var data = data(player).orElse(null);
        if (catalog == null || data == null || catalog.active().isEmpty()) return Evaluation.refused(Failure.CHANGED);
        var graph = catalog.active().orElseThrow();
        if (!graph.typed()) return Evaluation.refused(Failure.UNSUPPORTED);
        var id = new ResearchNodeId(graph.profile(), target);
        var node = graph.nodes().get(id);
        if (node == null || !visible.test(id)) return Evaluation.refused(Failure.INVISIBLE);
        try {
            var planning = BlueprintResearchDataManager.INSTANCE.planningAccessFor(data);
            java.util.function.Predicate<ResourceLocation> disclosed = key -> {
                var policy = planning.policyResolver().apply(key);
                return policy != null && policy.journalEnabled() && !policy.blocked()
                        && !planning.progressionExempt().test(key) && policy.visibility().revealsExactPolicy();
            };
            if (!node.visibleTo(disclosed)) return Evaluation.refused(Failure.INVISIBLE);
            var base = rules(player, data, Optional.of(context), catalog, planning).disclosedTo(disclosed);
            var config = ModConfigs.BLUEPRINT.progressionSnapshot();
            var features = ModConfigs.BLUEPRINT.researchFeatureSnapshot();
            if (features.enforceResearchTiers() && !(player.isCreative() && features.creativeBypassesWorkbenchTiers())
                    && context.tier().level() < node.tier()) return Evaluation.refused(Failure.TIER);
            var filtered = new Rules((candidate, grants) -> visible.test(candidate.identity())
                    && base.eligible().test(candidate, grants), base.creativeBypass(), base.fragments());
            var evaluation = ProjectPlanner.evaluate(catalog, data, id, config.treeResearchResultMode(), filtered);
            if (evaluation.value().isEmpty()) return Evaluation.refused(evaluation.failure().orElseThrow());
            var plan = evaluation.value().orElseThrow();
            if (plan.prints() && !ordinaryBlueprint(plan) && !ResearchDocuments.of(player).canIssue())
                return Evaluation.refused(Failure.CAPACITY);
            return Evaluation.accepted(new Offer(player, data, context, catalog, plan, visible));
        } catch (IllegalArgumentException | ArithmeticException failure) {
            return Evaluation.refused(Failure.UNAVAILABLE);
        }
    }

    private static boolean live(ServerPlayer player) {
        return player != null && player.server != null && player.server.isSameThread() && player.isAlive()
                && !player.isRemoved() && !player.isSpectator() && player.server.getPlayerList().getPlayer(player.getUUID()) == player;
    }

    private static Rules rules(ServerPlayer player, IPlayerRecipeData data, Optional<ResearchWorkbenchContext> bench,
            ResearchCatalogPublication catalog, BlueprintResearchDataManager.ResearchPlanningAccess planning) {
        var context = ProgressionPolicyAccessService.acquire(ProgressionPolicyAccessService.Mode.CURRENT_ONLY).orElseThrow();
        var config = context.config();
        var profile = context.research().snapshot().profiles().get(context.profileId());
        boolean bypassTier = !config.enforceResearchTiers() || player.isCreative() && config.creativeBypassesWorkbenchTiers();
        boolean bypassGates = player.isCreative() && config.creativeBypassesProgressionGates();
        var settings = ModConfigs.BLUEPRINT.progressionSnapshot();
        return new Rules((node, members) -> {
            if (context.policy().revision() != catalog.revision() || !node.available()
                    || bench.isPresent() && !bypassTier && bench.get().tier().level() < node.tier()) return false;
            if (!node.visibility().allowsServerSelection() && (members.isEmpty() || members.stream().anyMatch(k ->
                    k.type() != UnlockKey.Type.BLUEPRINT || !data.hasDiscoveredBlueprint(k.id().toString())))) return false;
            for (var member : members) {
                if (member.type() == UnlockKey.Type.PERMISSION) {
                    if (catalog.permissionOutput(member).isEmpty()) return false;
                    continue;
                }
                var id = member.id();
                var policy = planning.policyResolver().apply(id);
                var progression = context.policyFor(id).orElse(null);
                if (catalog.canonical(member).isEmpty() || policy == null || !policy.available() || policy.blocked()
                        || !policy.researchEnabled() && !data.hasBlueprint(id.toString())
                        || planning.progressionExempt().test(id) || progression == null
                        || policy.requiresDiscovery() && !policy.discovered()
                        || !policy.visibility().allowsServerSelection()) return false;
                if (!bypassGates && !ProgressionGateEvaluator.evaluateRequirements(player, id, progression.gates(),
                        ResearchInteractionMode.RESEARCH, bench).satisfied()) return false;
            }
            return true;
        }, ProjectPlanner.costBypass(player.isCreative(), settings.creativeBypassesResearchCost(),
                        profile.creativeBypassesCost(), planning.policyResolver()),
                id -> context.policyFor(id).map(ResolvedBlueprintProgressionPolicy::fragments).orElse(null));
    }

    private static boolean ordinaryBlueprint(Plan plan) {
        var node = plan.steps().get(0).node();
        var member = plan.grants().get(0);
        return node.definition().map(d -> d.kind() == Kind.INDIVIDUAL && d.options().transferable()).orElse(true)
                && member.type() == UnlockKey.Type.BLUEPRINT
                && ProjectProgress.acquisition(node, member) == Acquisition.STANDARD;
    }

    private static ProjectTransaction.Transfer print(ServerPlayer player, ResearchCatalogPublication publication, Plan plan) {
        if (ordinaryBlueprint(plan)) {
            var member = plan.grants().get(0);
            return new ProjectTransaction.Transfer() {
                public ItemStack output() { return BlueprintItem.createBlueprint(member.id().toString()); }
                public void commit() {}
                public void restore() {}
            };
        }
        var ledger = ResearchDocuments.of(player);
        var manifest = ResearchDocuments.Manifest.issue(publication, plan, player.getUUID());
        var ticket = UUID.randomUUID();
        return new ProjectTransaction.Transfer() {
            private boolean issued;
            public ItemStack output() { return ResearchDocumentItem.create(ticket); }
            public void commit() { ledger.issue(ticket, manifest); issued = true; }
            public void restore() { if (issued) ledger.remove(ticket, manifest); }
        };
    }

    static String study(ServerPlayer player, InteractionHand hand) {
        if (!live(player)) return "failed";
        var held = player.getItemInHand(hand).copy();
        var ticket = ResearchDocumentItem.ticket(held).orElse(null);
        if (ticket == null) return "missing";
        var ledger = ResearchDocuments.of(player);
        var manifest = ledger.find(ticket).orElse(null);
        if (manifest == null) return "missing";
        if (!manifest.transferable() && !manifest.issuer().equals(player.getUUID())) return "bound";
        var catalog = ProgressionPolicyAccessService.currentResearchCatalog().orElse(null);
        var data = data(player).orElse(null);
        if (catalog == null || catalog.active().isEmpty() || data == null) return "requirements";
        var progress = new ProjectProgress(catalog, data);
        if (manifest.members().stream().allMatch(m -> progress.knows(m.key()))) return "known";
        var plan = manifest.study(catalog, progress, player.getUUID(), rules(player, data, Optional.empty(), catalog,
                BlueprintResearchDataManager.INSTANCE.planningAccessFor(data))).orElse(null);
        if (plan == null) return "requirements";
        var consume = new ProjectTransaction.Transfer() {
            private boolean removed;
            public void commit() {
                if (!ItemStack.matches(held, player.getItemInHand(hand))) throw new IllegalStateException("Changed document");
                ledger.remove(ticket, manifest);
                removed = true;
                player.setItemInHand(hand, ItemStack.EMPTY);
                if (!player.getItemInHand(hand).isEmpty()) throw new IllegalStateException("Document was retained");
            }
            public void restore() {
                if (removed) ledger.issue(ticket, manifest);
                player.setItemInHand(hand, held.copy());
            }
        };
        var receipt = ProjectTransaction.execute(plan, catalog, ModConfigs.BLUEPRINT.currencyPolicy(),
                data, player.getInventory().items, consume);
        if (receipt.isEmpty()) return "failed";
        finish(player, data, plan, receipt.get());
        return "learned";
    }

    private static Result finish(ServerPlayer player, IPlayerRecipeData data, Plan plan, ProjectTransaction.Receipt receipt) {
        return afterCommit(plan, receipt, () -> {
            player.getInventory().setChanged();
            if (!receipt.transitions().isEmpty())
                ResearchPointAwardDispatcher.blueprintTransitionBatch(player, data, receipt.transitions());
            player.containerMenu.broadcastChanges();
        }, error -> {
            TaCZWeaponBlueprints.LOGGER.error("Could not present committed research for {}", receipt.target(), error);
            ResearchPointAwardReconciliationScheduler.schedule(player);
        }, () -> BlueprintProgressionSyncScheduler.markKnowledgeDirty(player));
    }

    /** A failed award callback cannot turn a committed purchase into a retryable failure. */
    static Result afterCommit(Plan plan, ProjectTransaction.Receipt receipt, Runnable notify,
            java.util.function.Consumer<RuntimeException> reconcile, Runnable sync) {
        try {
            notify.run();
        } catch (RuntimeException error) {
            reconcile.accept(error);
        } finally {
            sync.run();
        }
        return new Result(receipt.target(), receipt.action(), plan.steps().size(), receipt.grants(), receipt.paid(), receipt.balance());
    }
}
