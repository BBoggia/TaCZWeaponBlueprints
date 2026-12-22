package com.gamergaming.taczweaponblueprints.client;

import java.util.*;
import java.util.function.Consumer;
import com.gamergaming.taczweaponblueprints.network.ProjectQuery;
import com.gamergaming.taczweaponblueprints.network.ProjectPage;
import com.gamergaming.taczweaponblueprints.network.ProjectPage.*;
import com.gamergaming.taczweaponblueprints.progression.project.ProjectProgress;
import com.gamergaming.taczweaponblueprints.research.catalog.NodeRequirement;
import com.gamergaming.taczweaponblueprints.research.catalog.UnlockKey;
import net.minecraft.resources.ResourceLocation;

/** One menu, one current publication and one sequence of reads. Only the final page carries consent. */
final class ResearchMapSession {
    private final UUID view = UUID.randomUUID();
    private final int container;
    private final Consumer<ProjectQuery> send;
    private final List<Tile> pending = new ArrayList<>();
    private final List<Detail> lines = new ArrayList<>();
    private Map<String,Tile> catalog = Map.of();
    private Map<UnlockKey,Tile> owners = Map.of();
    private List<Detail> details = List.of();
    private static final int IDLE_TICKS = 100;
    private static final int MAX_READ_TICKS = 20 * 60;
    private int sequence, next, pages, ticks, remaining, retries;
    private long generation = Long.MIN_VALUE;
    private ProjectQuery request;
    private Status incoming;
    private String status = "loading";
    private String selected = "";
    private UUID token = ProjectQuery.NONE;
    private boolean loaded;
    private int revision, baseSequence;
    record Receipt(Status status, ResourceLocation target, long selectionRevision, boolean refresh, int paid) {
        boolean belongsTo(ResearchSheetSelection selection) {
            return selection.revision() == selectionRevision && selection.selected().filter(target::equals).isPresent();
        }
    }

    private Receipt receipt;
    private long purchaseRevision;
    private Status expectedReceipt;
    private boolean suspended;
    private int expectedPaid;

    ResearchMapSession(int container, Consumer<ProjectQuery> send) {
        this.container = container;
        this.send = send;
    }

    Map<String,Tile> catalog() { return catalog; }
    Optional<Tile> owner(UnlockKey key) { return Optional.ofNullable(owners.get(key)); }
    Tile tile(ResourceLocation id) { return catalog.get(id.toString()); }
    String status() { return status; }
    List<Detail> details() { return details; }
    private List<Detail> pricedDetails;
    private ResearchSheetQuote currentQuote;
    ResearchSheetQuote quote() {
        if (details != pricedDetails) {
            currentQuote = ResearchSheetQuote.read(details);
            pricedDetails = details;
        }
        return currentQuote;
    }
    long generation() { return generation; }
    int revision() { return revision; }
    boolean loaded() { return loaded; }
    boolean waiting() { return request != null; }
    boolean paying() { return request != null && request.action() == ProjectQuery.Action.CONFIRM; }
    UUID token() { return token; }
    Receipt takeReceipt() { var result = receipt; receipt = null; return result; }
    boolean selected(ResourceLocation id) { return id.toString().equals(selected); }
    boolean canPay(ResourceLocation id) { return selected(id) && !token.equals(ProjectQuery.NONE) && request == null; }

    private UUID disclosure = ProjectQuery.NONE;

    boolean listFailed() { return "list_failed".equals(status); }
    boolean readingList() { return request != null && request.action() == ProjectQuery.Action.LIST; }

    void reset(long current) { reset(current, ProjectQuery.NONE); }

    boolean compatible(UUID scope) {
        return !scope.equals(ProjectQuery.NONE) && scope.equals(disclosure);
    }

    // Preserve only the private drawing and a pending payment while the next publication is incomplete.
    void suspend() {
        suspended = true;
        deselect();
        if (!paying()) {
            request = null;
            pending.clear();
            lines.clear();
            status = "loading";
        }
    }

    void reset(long current, UUID nextDisclosure) {
        suspended = false;
        boolean changed = !disclosure.equals(nextDisclosure) || generation != current && !compatible(nextDisclosure);
        disclosure = nextDisclosure;
        if (changed) {
            baseSequence = 0;
            catalog = Map.of();
            owners = Map.of();
            loaded = false;
            revision++;
        }
        generation = current;
        retries = 0;
        selected = "";
        // The progression publication can arrive before the receipt. Forget all previous
        // display data now, but keep the exact outstanding request until it resolves.
        if (!paying()) readList();
    }

    private void readList() {
        start(ProjectQuery.Action.LIST, "", ProjectQuery.NONE);
    }

    private void start(ProjectQuery.Action action, String id, UUID consent) {
        pending.clear();
        lines.clear();
        next = 0;
        ticks = IDLE_TICKS;
        remaining = MAX_READ_TICKS;
        incoming = null;
        status = "loading";
        token = ProjectQuery.NONE;
        details = List.of();
        request = new ProjectQuery(view,container,generation,++sequence,action,id,consent,
                action == ProjectQuery.Action.LIST && container >= 0 ? baseSequence : 0);
        send.accept(request);
    }

    void deselect() {
        token = ProjectQuery.NONE;
        details = List.of();
        selected = "";
        if (request != null && request.action() == ProjectQuery.Action.INSPECT) request = null;
    }

    void inspect(ResourceLocation id) {
        if (suspended || container < 0 || paying() || listFailed() || !loaded || !catalog.containsKey(id.toString())
                || request != null && request.action() == ProjectQuery.Action.LIST) return;
        selected = id.toString();
        retries = 0;
        start(ProjectQuery.Action.INSPECT, selected, ProjectQuery.NONE);
    }

    void confirm(ResourceLocation id, long selectionRevision) {
        if (!canPay(id)) return;
        purchaseRevision = selectionRevision;
        expectedReceipt = switch (status) {
            case "print" -> Status.PRINT_DONE;
            case "copy" -> Status.COPY_DONE;
            default -> Status.LEARN_DONE;
        };
        expectedPaid = details.stream().filter(line -> line.type() == Line.PRICE)
                .findFirst().orElseThrow().number();
        start(ProjectQuery.Action.CONFIRM, selected, token);
    }

    void tick() {
        if (request == null || (--ticks > 0 && --remaining > 0)) return;
        if (paying()) {
            // A receipt may have been lost after the server committed. Never repeat the purchase.
            finishPayment(Status.CHANGED, true);
        } else if (retries++ < 2) {
            start(request.action(),request.node(),ProjectQuery.NONE);
        } else fail();
    }

    private void finishPayment(Status result, boolean resync) {
        boolean replaced = generation != request.generation();
        boolean refresh = result.receipt() || replaced || resync || suspended;
        receipt = new Receipt(result, ResourceLocation.tryParse(request.node()), purchaseRevision, refresh, result.receipt() ? expectedPaid : 0);
        request = null;
        if (refresh) {
            selected = "";
            retries = 0;
            if (!suspended) readList();
        } else status = result.key();
    }

    private void fail() {
        if (paying()) { finishPayment(Status.CHANGED, true); return; }
        if (readingList()) baseSequence = 0;
        status = request.action() == ProjectQuery.Action.LIST ? "list_failed" : "changed";
        request = null;
        token = ProjectQuery.NONE;
        lines.clear();
        pending.clear();
        details = List.of();
    }

    /** Ignore foreign traffic. Invalidate the entire requested sequence on a malformed matching page. */
    void accept(ProjectPage page) {
        if (request == null || !view.equals(page.view()) || container != page.container()
                || request.generation() != page.generation() || sequence != page.sequence()) return;
        var result = page.status();
        if (page.page() != next || next > 0 && (incoming != result || pages != page.pages())) {
            fail();
            return;
        }
        if (paying()) {
            if (result == Status.BUSY || result == Status.CHANGED
                    || result == expectedReceipt && page.details().get(0).text().equals(request.node())
                    && page.details().get(0).number() == expectedPaid) finishPayment(result, false);
            else finishPayment(Status.CHANGED, true);
            return;
        }
        if (result == Status.BUSY) {
            ticks = Math.min(ticks, 12);
            status = "busy";
            return;
        }
        incoming = result;
        pages = page.pages();
        boolean listing = request.action() == ProjectQuery.Action.LIST;
        if (listing != result.listing() || result.receipt()) {
            fail();
            return;
        }
        pending.addAll(page.tiles());
        lines.addAll(page.details());
        if (++next != pages) {
            // Only an in-order page for this exact read buys more idle time.
            ticks = IDLE_TICKS;
            return;
        }
        if (listing) {
            if ((result == Status.PATCH || result == Status.CURRENT) && request.baseSequence() == 0) {
                fail();
                return;
            }
            if (result == Status.PATCH) {
                var merged = new LinkedHashMap<>(catalog);
                var touched = new HashSet<String>();
                for (var tile : pending) {
                    var original = catalog.get(tile.id());
                    if (original == null || !original.sameStructure(tile) || !touched.add(tile.id())) {
                        fail();
                        return;
                    }
                    merged.put(tile.id(), tile);
                }
                pending.clear();
                pending.addAll(merged.values());
            }
            if (result != Status.CURRENT && !replace()) { fail(); return; }
            baseSequence = catalog.isEmpty() ? 0 : request.sequence();
            status = catalog.isEmpty() ? result.key() : "select";
            loaded = true;
            revision++;
        } else {
            if (!validDetails(result)) { fail(); return; }
            status = result.key();
            details = List.copyOf(lines);
            token = page.token();
        }
        request = null;
        pending.clear();
        lines.clear();
    }

    private boolean validDetails(Status result) {
        long total = 0, quoted = -1, units = 0;
        var steps = new HashSet<String>();
        var choices = new HashMap<String, Map<Integer, Link>>();
        var discounts = new HashSet<String>();
        Tile step = null;
        Detail previous = null;
        boolean physical = result == Status.PRINT || result == Status.COPY;
        for (var line : lines) {
            if (previous != null && previous.type() == Line.FRAGMENTS && line.type() != Line.SAVING) return false;
            if (!choices.isEmpty() && line.type() != Line.CHOICE) return false;
            switch (line.type()) {
                case PRICE -> {
                    if (quoted >= 0) return false;
                    if (!line.text().isEmpty()) {
                        boolean document = line.text().equals("PRINT") || line.text().equals("COPY");
                        if (result.payable() && (physical != document || document && !result.name().equals(line.text())
                                || line.available() < line.number())) return false;
                        physical = document;
                    }
                    quoted = line.number();
                }
                case DESCRIPTION -> { if (quoted >= 0) return false; }
                case MATERIAL -> {
                    units += line.number();
                    if (units > Integer.MAX_VALUE || step == null || line.number() == 0 || result.payable()
                            && line.available() >= 0 && line.available() != line.number()) return false;
                }
                case OPTION -> {
                    if (previous == null || (previous.type() != Line.MATERIAL && previous.type() != Line.OPTION)
                            || previous.number() != line.number()) return false;
                }
                case SAVING -> {
                    if (previous == null || previous.type() != Line.FRAGMENTS || line.number() == 0) return false;
                }
                case STEP -> {
                    step = catalog.get(line.text());
                    if (quoted < 0 || step == null || physical && line.partialCredit() || !steps.add(line.text())) return false;
                    total += line.number();
                }
                case CHOICE -> {
                    var tile = catalog.get(line.text());
                    if (physical || step == null || tile == null || line.number() >= tile.links().size()) return false;
                    var link = tile.links().get(line.number());
                    if (!link.required() || choices.computeIfAbsent(tile.id(), k -> new HashMap<>())
                            .putIfAbsent(link.group(), link) != null) return false;
                }
                case FRAGMENTS -> {
                    if (physical || step == null || line.number() == 0 || !discounts.add(line.text())) return false;
                    var key = UnlockKey.blueprint(ResourceLocation.tryParse(line.text()));
                    if (owners.get(key) != step || step.rewards().stream().noneMatch(r ->
                            r.key().equals(key) && !r.known() && !r.external())) return false;
                }
                case PAID, GRANTS -> { return false; }
            }
            previous = line;
        }
        if (quoted < 0) return !result.payable();
        if (total != quoted || !steps.contains(selected) || previous.type() == Line.FRAGMENTS) return false;
        if (physical) return steps.size() == 1;

        // A learned prerequisite can still carry proof of its own ancestry without a paid step.
        var reached = new HashSet<String>();
        var work = new ArrayDeque<String>();
        work.add(selected);
        while (!work.isEmpty()) {
            var id = work.remove();
            if (!reached.add(id)) continue;
            for (var link : choices.getOrDefault(id, Map.of()).values()) {
                if (!link.met() && !steps.contains(link.parent())) return false;
                work.add(link.parent());
            }
        }
        return reached.containsAll(steps) && reached.containsAll(choices.keySet());
    }

    // Count incoming references, then peel off dependents. This also covers optional edges
    // and repeated members of one owner, without recursion on an untrusted graph.
    private static boolean acyclic(Map<String,Tile> tiles) {
        var incoming = new HashMap<String,Integer>();
        for (var tile : tiles.values()) {
            for (var link : tile.links()) incoming.merge(link.parent(), 1, Integer::sum);
        }
        var queue = new ArrayDeque<Tile>();
        for (var tile : tiles.values()) if (!incoming.containsKey(tile.id())) queue.add(tile);
        int visited = 0;
        while (!queue.isEmpty()) {
            visited++;
            for (var link : queue.remove().links()) {
                if (incoming.merge(link.parent(), -1, Integer::sum) == 0) queue.add(tiles.get(link.parent()));
            }
        }
        return visited == tiles.size();
    }

    private boolean replace() {
        var byId = new LinkedHashMap<String,Tile>();
        var byReward = new HashMap<UnlockKey,Tile>();
        for (var t : pending) {
            int known = 0;
            boolean external = false;
            for (var reward : t.rewards()) {
                if (reward.known()) known++;
                external |= reward.external();
            }
            boolean consistent = switch (t.state()) {
                case CONFIRM, COMPLETE -> known == t.rewards().size();
                case PARTIAL -> !external && known > 0 && known < t.rewards().size();
                case EXTERNAL -> external;
                case AVAILABLE -> !external && known == 0 && !t.rewards().isEmpty();
                case UNAVAILABLE -> true;
            };
            if (!consistent) return false;
            if (byId.putIfAbsent(t.id(),t) != null) return false;
            for (var r : t.rewards()) if (byReward.putIfAbsent(r.key(),t) != null) return false;
        }
        for (var t : pending) {
            int last = -1;
            Link previous = null;
            for (var link : t.links()) {
                var parent = byId.get(link.parent());
                if (parent == null || t == parent || link.group() < last || link.group() > last+1
                        || link.member() >= parent.rewards().size()) return false;
                if (link.group() == last && (link.type() == NodeRequirement.Type.GATE
                        || previous.type() == NodeRequirement.Type.GATE || previous.required() != link.required())) return false;
                if (link.member() >= 0) {
                    var reward = parent.rewards().get(link.member());
                    if (!link.type().name().equals(reward.key().type().name()) || link.met() != reward.known()) return false;
                } else if (link.met() != (parent.state() == ProjectProgress.Status.COMPLETE)) return false;
                previous = link;
                last = link.group();
            }
        }
        if (!acyclic(byId)) return false;
        catalog = Collections.unmodifiableMap(byId);
        owners = Map.copyOf(byReward);
        return true;
    }
}
