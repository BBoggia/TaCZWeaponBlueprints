package com.gamergaming.taczweaponblueprints.network;

import java.util.*;
import com.gamergaming.taczweaponblueprints.menu.ResearchBenchMenu;
import com.gamergaming.taczweaponblueprints.progression.project.*;
import com.gamergaming.taczweaponblueprints.research.catalog.*;
import com.gamergaming.taczweaponblueprints.research.catalog.ResolvedResearchCatalog.Node;
import com.gamergaming.taczweaponblueprints.resource.research.*;
import com.gamergaming.taczweaponblueprints.network.ProjectPage.*;
import com.gamergaming.taczweaponblueprints.research.tree.ResearchTreePublication;
import com.gamergaming.taczweaponblueprints.menu.ResearchPlanningAdmission;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.resources.ResourceLocation;

/** Only a selection and an opaque consent token ever come back from the client. */
final class ProjectExchange {
    private static final Map<ServerPlayer, Session> sessions = new WeakHashMap<>();

    private static final class Session {
        UUID view, token;
        UUID disclosure = UUID.randomUUID();
        java.lang.ref.WeakReference<ResolvedResearchCatalog> disclosureCatalog = new java.lang.ref.WeakReference<>(null);
        String target;
        long generation, revision, disclosedGeneration;
        int sequence, tick, requests, container;
        java.lang.ref.WeakReference<ResearchBenchMenu> menu;
        ResearchMapProjection map;
        int listSequence;
        List<Tile> previous = List.of();
        Set<ResourceLocation> disclosed = Set.of();
        Map<com.gamergaming.taczweaponblueprints.research.tree.ResearchTechTreeContract.Domain,
                com.gamergaming.taczweaponblueprints.research.tree.ResearchDomainAvailability> domains = Map.of();

        void invalidate() {
            var previous = menu == null ? null : menu.get();
            if (previous != null) previous.cancelProjectOffer();
            token = null;
            target = null;
            map = null;
        }
    }

    static void close(ServerPlayer player, ResearchBenchMenu menu) {
        var session = sessions.get(player);
        if (session == null || session.menu == null || session.menu.get() != menu) return;
        session.invalidate();
        session.previous = List.of();
        session.view = null;
        session.menu = null;
    }

    static void disconnect(ServerPlayer player) {
        var session = sessions.remove(player);
        if (session != null) session.invalidate();
    }

    static void stop() {
        sessions.values().forEach(Session::invalidate);
        sessions.clear();
    }

    static void handle(ServerPlayer player, ProjectQuery q) {
        handle(player, q, page -> send(player, page));
    }

    static void handle(ServerPlayer player, ProjectQuery q, java.util.function.Consumer<ProjectPage> output) {
        if (player == null || !player.isAlive() || player.isSpectator()) return;
        ResearchBenchMenu menu = player.containerMenu instanceof ResearchBenchMenu bench ? bench : null;
        if (q.container() == -1 ? player.containerMenu != player.inventoryMenu :
                menu == null || menu.containerId != q.container() || !menu.stillValid(player)) return;
        var s = sessions.computeIfAbsent(player, ignored -> new Session());
        int now = player.server.getTickCount();
        if (now - s.tick >= 20) { s.requests = 0; s.tick = now; }
        if ((s.requests += q.action() == ProjectQuery.Action.LIST ? 4 : 1) > 16) {
            // Dropping a superseding request must not leave an earlier price actionable.
            if (menu != null && q.view().equals(s.view) && q.sequence() > s.sequence
                    && s.menu.get() == menu && s.generation == q.generation()) {
                s.sequence = q.sequence();
                s.token = null;
                menu.cancelProjectOffer();
            }
            if (s.requests <= 20) reply(output,q,Status.BUSY);
            return;
        }
        if (!NetworkHandler.matchesResearchGeneration(player,q.generation()) || s.disclosedGeneration != q.generation()) {
            reply(output,q,Status.CHANGED);
            return;
        }
        var catalog = ProgressionPolicyAccessService.currentResearchCatalog().orElse(null);
        var data = ProjectService.data(player).orElse(null);
        if (catalog == null || data == null || catalog.active().isEmpty()) {
            reply(output,q,Status.BUSY);
            return;
        }
        var graph = catalog.active().orElseThrow();
        if (!graph.typed()) {
            reply(output,q,Status.CHANGED);
            return;
        }
        if (q.action() == ProjectQuery.Action.LIST) {
            if (q.view().equals(s.view) && q.sequence() <= s.sequence) return;
            var base = menu != null && q.baseSequence() > 0 && q.baseSequence() == s.listSequence
                    && q.view().equals(s.view) && s.menu != null && s.menu.get() == menu
                    && s.revision == catalog.revision() ? s.previous : List.<Tile>of();
            s.invalidate();
            s.menu = new java.lang.ref.WeakReference<>(menu);
            s.container = q.container();
            s.view = q.view();
            s.sequence = q.sequence();
            s.generation = q.generation();
            s.revision = catalog.revision();
            s.map = ResearchMapProjection.build(catalog, new ProjectProgress(catalog,data), s.disclosed, s.domains);
            var rows = s.map.tiles();
            s.previous = menu == null ? List.of() : rows;
            s.listSequence = q.sequence();
            if (rows.isEmpty()) {
                var config = BlueprintResearchDataManager.INSTANCE.progressionConfig();
                reply(output,q,config.discoveryTrackingEnabled() && !config.maximumUndiscoveredVisibility()
                        .revealsExactPolicy() ? Status.DISCOVER : Status.EMPTY);
                return;
            }
            Status status = Status.LIST;
            if (base.size() == rows.size()) {
                var changes = new ArrayList<Tile>();
                boolean compatible = true;
                for (int i = 0; i < rows.size(); i++) {
                    var tile = rows.get(i);
                    if (!tile.sameStructure(base.get(i))) { compatible = false; break; }
                    if (!tile.equals(base.get(i))) changes.add(tile);
                }
                if (compatible && changes.isEmpty()) { reply(output,q,Status.CURRENT); return; }
                if (compatible && changes.size() < rows.size()) {
                    rows = changes;
                    status = Status.PATCH;
                }
            }
            int pages = (rows.size()+ProjectPage.PAGE_SIZE-1)/ProjectPage.PAGE_SIZE;
            for (int i=0; i<pages; i++) {
                int start = i*ProjectPage.PAGE_SIZE;
                output.accept(new ProjectPage(q.view(),q.container(),q.generation(),q.sequence(),i,pages,
                        rows.subList(start,Math.min(rows.size(),start+ProjectPage.PAGE_SIZE)),
                        status,List.of(),ProjectQuery.NONE));
            }
            return;
        }
        if (menu == null || !q.view().equals(s.view) || s.generation != q.generation()
                || q.sequence() <= s.sequence || s.menu.get() != menu || s.container != q.container()) return;
        s.sequence = q.sequence();
        if (s.revision != catalog.revision() || s.map == null) {
            s.invalidate();
            reply(output,q,Status.CHANGED);
            return;
        }
        var target = ResourceLocation.tryParse(q.node());
        var id = new ResearchNodeId(graph.profile(),target);
        if (!s.map.visible().contains(id)) {
            s.token = null;
            menu.cancelProjectOffer();
            reply(output,q,Status.INVISIBLE);
            return;
        }
        if (q.action() == ProjectQuery.Action.CONFIRM) {
            if (!q.token().equals(s.token) || !q.node().equals(s.target)) {
                reply(output,q,Status.CHANGED);
                return;
            }
            s.token = null;
            if (!ResearchPlanningAdmission.admitInteractive(now)) {
                menu.cancelProjectOffer();
                reply(output,q,Status.BUSY);
                return;
            }
            var result = menu.confirmProject(player,q.token()).orElse(null);
            if (result == null) reply(output,q,Status.CHANGED);
            else details(output,q,Status.valueOf(result.action().name()+"_DONE"),List.of(
                    new Detail(Line.PAID,q.node(),result.paid()), new Detail(Line.GRANTS,"",result.learned().size())),
                    ProjectQuery.NONE);
            return;
        }

        s.token = null;
        var node = graph.nodes().get(id);
        var decision = menu.inspectProject(player,target,s.map.visible());
        var lines = new ArrayList<Detail>();
        var text = node.definition().map(d -> d.display().description()).orElse("");
        while (!text.isBlank()) {
            int end = Math.min(300,text.length());
            if (end < text.length() && Character.isHighSurrogate(text.charAt(end-1))) end--;
            lines.add(new Detail(Line.DESCRIPTION,text.substring(0,end),0));
            text = text.substring(end);
        }
        if (decision.value().isEmpty()) {
            details(output,q,Status.valueOf(decision.failure().orElseThrow().name()),lines,ProjectQuery.NONE);
            return;
        }
        var quote = decision.value().orElseThrow();
        var plan = quote.plan();
        lines.add(new Detail(Line.PRICE, plan.action().name(), plan.points(), quote.balance(), false));
        var coverage = quote.materialCoverage();
        int material = 0;
        for (var step : plan.steps()) {
            lines.add(new Detail(Line.STEP,step.node().identity().id().toString(), step.price().cost().points(),
                    -1, step.price().partialCredit()));
            for (var ingredient : step.price().cost().ingredients()) {
                var names = ingredient.tag().map(t -> List.of("#"+t))
                        .orElseGet(() -> ingredient.items().stream().map(Object::toString).toList());
                int allocated = coverage.applyAsInt(material++);
                for (int i=0; i<names.size(); i++)
                    lines.add(new Detail(i==0 ? Line.MATERIAL : Line.OPTION, names.get(i), ingredient.count(),
                            i == 0 ? allocated : -1, false));
            }
            step.price().discounts().forEach((key, discount) -> {
                lines.add(new Detail(Line.FRAGMENTS,key.toString(),discount.consumed()));
                lines.add(new Detail(Line.SAVING,"",discount.saved()));
            });
            if (lines.size() > ProjectPage.DETAIL_SIZE * ProjectPage.MAX_DETAIL_PAGES) break;
        }
        for (var choice : plan.choices()) {
            var index = s.map.edges().get(choice);
            if (index != null) lines.add(new Detail(Line.CHOICE,choice.dependent().id().toString(),index));
        }
        if (lines.size() > ProjectPage.DETAIL_SIZE * ProjectPage.MAX_DETAIL_PAGES) {
            menu.cancelProjectOffer();
            reply(output,q,Status.LARGE);
            return;
        }
        Status action = quote.refusal().map(f -> Status.valueOf(f.name())).orElseGet(() ->
                plan.action() == ProjectPlanner.Action.LEARN && node.grants().size() > 0
                        && plan.steps().stream().anyMatch(step -> step.node().identity().equals(id) && step.grants().isEmpty())
                        ? Status.CONFIRM : Status.valueOf(plan.action().name()));
        if (action.payable()) { s.target = q.node(); s.token = quote.token(); }
        details(output,q,action,lines,action.payable() ? s.token : ProjectQuery.NONE);
    }

    static boolean visible(Node node, Set<ResourceLocation> disclosed) {
        return node.visibleTo(disclosed::contains);
    }

    private static void reply(java.util.function.Consumer<ProjectPage> output, ProjectQuery q, Status status) {
        details(output,q,status,List.of(),ProjectQuery.NONE);
    }

    static void details(java.util.function.Consumer<ProjectPage> output, ProjectQuery q,
            Status status, List<Detail> rows, UUID token) {
        // BUSY is a retry signal, including when a described node lost the shared planning slot.
        if (status == Status.BUSY) rows = List.of();
        int pages = Math.max(1,(rows.size()+ProjectPage.DETAIL_SIZE-1)/ProjectPage.DETAIL_SIZE);
        for (int page=0; page<pages; page++) {
            int start = page * ProjectPage.DETAIL_SIZE;
            output.accept(new ProjectPage(q.view(),q.container(),q.generation(),q.sequence(),page,pages,List.of(),
                    status,rows.subList(start,Math.min(rows.size(),start+ProjectPage.DETAIL_SIZE)),
                    page == pages-1 ? token : ProjectQuery.NONE));
        }
    }

    static void remember(ServerPlayer player, long generation,
            com.gamergaming.taczweaponblueprints.journal.BlueprintJournalSnapshot snapshot) {
        var s = sessions.computeIfAbsent(player,ignored -> new Session());
        s.invalidate();
        var ids = new HashSet<ResourceLocation>();
        snapshot.entries().forEach(e -> {
            if (e.visibility().revealsExactPolicy()) e.blueprintId().ifPresent(ids::add);
        });
        s.disclosed = ids;
        s.disclosedGeneration = generation;
    }

    static void announce(ServerPlayer player, long generation,
            com.gamergaming.taczweaponblueprints.journal.BlueprintJournalSnapshot snapshot, ResearchTreePublication tree) {
        boolean classic = ProjectAccess.classicBench();
        UUID disclosure = ProjectQuery.NONE;
        if (!classic) {
            var session = sessions.computeIfAbsent(player, ignored -> new Session());
            var previous = session.disclosed;
            remember(player,generation,snapshot);
            var catalog = ProgressionPolicyAccessService.catalogForAcquisition().orElse(null);
            // This identifies only permission to keep the old drawing while a read is in flight.
            // Never reuse a quote across publication generations.
            if (catalog == null || session.disclosureCatalog.get() != catalog
                    || !previous.equals(session.disclosed) || !session.domains.equals(tree.domainAvailability())) {
                session.disclosure = UUID.randomUUID();
            }
            session.disclosureCatalog = new java.lang.ref.WeakReference<>(catalog);
            if (session.menu == null || session.menu.get() != player.containerMenu
                    || !session.domains.equals(tree.domainAvailability()) || !previous.equals(session.disclosed))
                session.previous = List.of();
            session.domains = tree.domainAvailability();
            disclosure = session.disclosure;
        } else {
            var old = sessions.remove(player);
            if (old != null) old.invalidate();
        }
        send(player,new ProjectPage(disclosure,-1,generation,1,0,1,List.of(),
                classic ? Status.CLASSIC : Status.TYPED,List.of(),ProjectQuery.NONE));
    }

    private static void send(ServerPlayer player, ProjectPage page) {
        NetworkHandler.INSTANCE.send(net.minecraftforge.network.PacketDistributor.PLAYER.with(() -> player),page);
    }
}
