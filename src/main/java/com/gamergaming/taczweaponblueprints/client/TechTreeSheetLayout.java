package com.gamergaming.taczweaponblueprints.client;

import java.util.ArrayList;
import java.util.NavigableMap;
import java.util.TreeMap;
import com.gamergaming.taczweaponblueprints.research.catalog.NodeRequirement;
import com.gamergaming.taczweaponblueprints.network.ProjectPage;
import com.gamergaming.taczweaponblueprints.progression.project.ProjectProgress;
import com.gamergaming.taczweaponblueprints.research.tree.ResearchTechTreeContract.Domain;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import com.gamergaming.taczweaponblueprints.research.tree.ResearchTechTreeContract;
import com.gamergaming.taczweaponblueprints.research.tree.ResearchTechTreeBranch;
import com.gamergaming.taczweaponblueprints.research.tree.ResearchTechTreePresentation;
import com.gamergaming.taczweaponblueprints.research.tree.ResearchTreeGraph;

import net.minecraft.resources.ResourceLocation;

/**
 * Places one Tech Tree domain on the drafting sheet: a column per family lane, a row per tier,
 * a gate bar above each tier, and a typed connector for each disclosed requirement.
 * Positions are whole GUI pixels on an unscaled canvas so weapon art stays crisp.
 */
final class TechTreeSheetLayout {
    static final int TILE_WIDTH = 54;
    static final int TILE_HEIGHT = 40;
    static final int GAP_X = 10;
    static final int GAP_Y = 14;
    static final int LANE_GAP = 22;
    static final int GATE_HEIGHT = 13;
    static final int GATE_SPACING = 8;
    static final int HEADER_HEIGHT = 16;
    static final int MARGIN = 10;
    static final int MAX_PER_ROW = 3;
    private static final int WIRE_OFFSET = 7;

    static final TechTreeSheetLayout EMPTY = new TechTreeSheetLayout(List.of(), List.of(), List.of(), List.of(), 0, 0);

    /** How weapons are grouped into lanes. */
    enum Arrangement {
        /** The branches the server's tree generator built. Most links stay inside a branch. */
        BRANCHES,
        /** One lane per weapon type. */
        FAMILIES
    }

    /**
     * A column of the sheet. {@code nameKeys} is used when a lane is named after the weapon
     * types it mostly holds; the screen joins their translated names.
     */
    record Lane(ResourceLocation id, String title, Optional<String> translationKey, List<String> nameKeys, int x,
            int width, int learned, int total) { }

    /**
     * One row of the sheet. {@code benchTier} is the Research Bench tier the row needs (1 to 3),
     * {@link #BAND_ROW} when rows follow the tree's own bands, or {@link #UNKNOWN_ROW} for
     * blueprints whose tier is not disclosed.
     */
    record Tier(int index, int benchTier, String title, Optional<String> translationKey, int gateY, int y, int height,
            int learned, int total) { }

    static final int BAND_ROW = 0;
    static final int UNKNOWN_ROW = -1;

    record Tile(ResourceLocation nodeId, int lane, int tier, int x, int y) {
        int centerX() {
            return x + TILE_WIDTH / 2;
        }

        boolean contains(double px, double py) {
            return px >= x && px < x + TILE_WIDTH && py >= y && py < y + TILE_HEIGHT;
        }
    }

    record Segment(int x1, int y1, int x2, int y2) {
        boolean intersects(int left, int top, int right, int bottom) {
            return Math.min(x1,x2) < right && Math.max(x1,x2) >= left
                    && Math.min(y1,y2) < bottom && Math.max(y1,y2) >= top;
        }
    }

    // A long wire is replaced by a destination marker and the named link in the inspector.
    private static final int REACH_X = 4 * (TILE_WIDTH + GAP_X);
    private static final int REACH_Y = 5 * (TILE_HEIGHT + GAP_Y);

    record Wire(ResourceLocation from, ResourceLocation to, List<Segment> segments, boolean alternative,
            boolean crossLane, NodeRequirement.Type type, int linkIndex, int port) {
        boolean remote() { return segments.isEmpty(); }
        boolean member() { return type == NodeRequirement.Type.BLUEPRINT || type == NodeRequirement.Type.PERMISSION; }
        boolean gate() { return type == NodeRequirement.Type.GATE; }
    }

    record View(List<Tile> tiles, List<Wire> wires) {}

    // Integer row and column origins serve both drawing and exact half-open hit boxes.
    private final NavigableMap<Integer,NavigableMap<Integer,Tile>> rows = new TreeMap<>();
    private final Map<ResourceLocation,List<Wire>> incoming = new HashMap<>();
    private final List<Lane> lanes;
    private final List<Tier> tiers;
    private final List<Tile> tiles;
    private final List<Wire> wires;
    private final Map<ResourceLocation, Tile> tilesById;
    private final int width;
    private final int height;

    private TechTreeSheetLayout(List<Lane> lanes, List<Tier> tiers, List<Tile> tiles, List<Wire> wires, int width,
            int height) {
        this.lanes = List.copyOf(lanes);
        this.tiers = List.copyOf(tiers);
        this.tiles = List.copyOf(tiles);
        this.wires = List.copyOf(wires);
        Map<ResourceLocation, Tile> index = new HashMap<>();
        for (Tile tile : tiles) {
            index.put(tile.nodeId(), tile);
            rows.computeIfAbsent(tile.y(), ignored -> new TreeMap<>()).put(tile.x(),tile);
        }
        this.tilesById = Map.copyOf(index);
        for (Wire wire : wires) incoming.computeIfAbsent(wire.to(), ignored -> new ArrayList<>()).add(wire);
        incoming.replaceAll((key, value) -> List.copyOf(value));
        this.width = width;
        this.height = height;
    }

    List<Lane> lanes() {
        return lanes;
    }

    List<Tier> tiers() {
        return tiers;
    }

    List<Tile> tiles() {
        return tiles;
    }

    List<Wire> wires() {
        return wires;
    }

    int width() {
        return width;
    }

    int height() {
        return height;
    }

    Optional<Tile> tile(ResourceLocation nodeId) {
        return Optional.ofNullable(tilesById.get(nodeId));
    }

    Optional<Tile> tileAt(double x, double y) {
        var row = rows.floorEntry((int)Math.floor(y));
        if (row == null) return Optional.empty();
        var column = row.getValue().floorEntry((int)Math.floor(x));
        return column != null && column.getValue().contains(x,y) ? Optional.of(column.getValue()) : Optional.empty();
    }

    View visible(int left, int top, int right, int bottom) {
        if (right <= left || bottom <= top) return new View(List.of(), List.of());
        var visible = new ArrayList<Tile>();
        var connectors = new ArrayList<Wire>();
        // Endpoints can both be off screen. Bound the search by the largest routed span.
        int padX = REACH_X + TILE_WIDTH, padY = REACH_Y + TILE_HEIGHT;
        for (var row : rows.subMap(top-padY, bottom+padY).values()) {
            for (Tile tile : row.subMap(left-padX, right+padX).values()) {
                if (tile.x() < right && tile.y() < bottom && tile.x()+TILE_WIDTH > left && tile.y()+TILE_HEIGHT > top)
                    visible.add(tile);
                for (var wire : wiresInto(tile.nodeId())) {
                    for (var segment : wire.segments()) {
                        if (segment.intersects(left,top,right,bottom)) {
                            connectors.add(wire);
                            break;
                        }
                    }
                }
            }
        }
        return new View(List.copyOf(visible), List.copyOf(connectors));
    }

    /**
     * The tile an arrow key moves to from {@code fromId}: the nearest one in that direction, preferring
     * tiles in line with the current one. With nothing selected it starts at the first tile.
     */
    Optional<Tile> neighbor(ResourceLocation fromId, int dx, int dy) {
        Tile from = fromId == null ? null : tilesById.get(fromId);
        if (from == null) {
            return tiles.stream().findFirst();
        }
        Tile best = null;
        long bestScore = Long.MAX_VALUE;
        for (Tile tile : tiles) {
            int ahead = dx != 0 ? (tile.x() - from.x()) * dx : (tile.y() - from.y()) * dy;
            if (ahead <= 0) {
                continue;
            }
            long score = ahead + 3L * Math.abs(dx != 0 ? tile.y() - from.y() : tile.x() - from.x());
            if (score < bestScore || score == bestScore && best != null
                    && tile.nodeId().toString().compareTo(best.nodeId().toString()) < 0) {
                best = tile;
                bestScore = score;
            }
        }
        return Optional.ofNullable(best);
    }

    /** The wires that end at one blueprint, for highlighting a selection's requirements. */
    List<Wire> wiresInto(ResourceLocation nodeId) {
        return incoming.getOrDefault(nodeId, List.of());
    }

    List<Wire> chosenWires(com.gamergaming.taczweaponblueprints.progression.ResearchGuidanceSnapshot review) {
        var selected = new ArrayList<Wire>();
        for (var choice : review.selectedRequirements()) {
            for (var wire : wiresInto(choice.dependentId())) {
                if (!wire.from().equals(choice.prerequisiteId())) continue;
                var source = tilesById.get(wire.from());
                if (!wire.remote() || source == null) selected.add(wire);
                else selected.add(new Wire(wire.from(), wire.to(), List.copyOf(route(source, tilesById.get(wire.to()),
                        wire.port())), wire.alternative(), wire.crossLane(), wire.type(), wire.linkIndex(), wire.port()));
            }
        }
        return List.copyOf(selected);
    }

    /** Only the quoted link index identifies a choice. Two members can belong to the same source. */
    List<Wire> quotedWires(List<ProjectPage.Detail> details) {
        var selected = new ArrayList<Wire>();
        for (var line : details) {
            if (line.type()!=ProjectPage.Line.CHOICE) continue;
            var id = ResourceLocation.tryParse(line.text());
            if (id == null) continue;
            for (var wire : wiresInto(id)) {
                if (wire.linkIndex()!=line.number()) continue;
                var source = tilesById.get(wire.from());
                if (source == null) selected.add(wire); // Another category. Keep its named destination.
                else if (wire.remote()) selected.add(new Wire(wire.from(),id,
                        List.copyOf(route(source,tilesById.get(id),wire.port())),wire.alternative(),wire.crossLane(),
                        wire.type(),wire.linkIndex(),wire.port()));
                else selected.add(wire);
                break;
            }
        }
        return List.copyOf(selected);
    }

    static TechTreeSheetLayout build(ResearchTechTreePresentation.DomainView domain,
            List<ResearchTechTreePresentation.BandLabel> bands, ResearchTreeGraph graph) {
        return build(domain, bands, graph, Arrangement.BRANCHES);
    }

    static TechTreeSheetLayout build(ResearchTechTreePresentation.DomainView domain,
            List<ResearchTechTreePresentation.BandLabel> bands, ResearchTreeGraph graph, Arrangement arrangement) {
        return build(domain, bands, graph, arrangement, false);
    }

    static TechTreeSheetLayout build(ResearchTechTreePresentation.DomainView domain,
            List<ResearchTechTreePresentation.BandLabel> bands, ResearchTreeGraph graph, Arrangement arrangement,
            boolean roomy) {
        if (domain == null || graph == null) {
            return EMPTY;
        }
        return place(bands, graph, arrangement == Arrangement.BRANCHES ? branches(domain, graph)
                : families(domain, graph), Map.of(), roomy);
    }

    /** Retain the published automatic lanes, including silhouettes. Merge authored entries by branch ID. */
    static TechTreeSheetLayout mixed(Domain category, Optional<ResearchTechTreePresentation.DomainView> domain,
            ResearchTreeGraph graph, Arrangement arrangement, Map<String,ProjectPage.Tile> disclosed) {
        return mixed(category, domain, graph, arrangement, disclosed, false);
    }

    static TechTreeSheetLayout mixed(Domain category, Optional<ResearchTechTreePresentation.DomainView> domain,
            ResearchTreeGraph graph, Arrangement arrangement, Map<String,ProjectPage.Tile> disclosed, boolean roomy) {
        var lanes = new LinkedHashMap<ResourceLocation,Family>();
        var occupied = new java.util.HashSet<ResourceLocation>();
        domain.ifPresent(view -> {
            var existing = arrangement == Arrangement.BRANCHES ? branches(view,graph) : families(view,graph);
            for (var family : existing) {
                var members = new ArrayList<ResearchTechTreePresentation.Member>();
                for (var member : family.members()) {
                    var entry = disclosed.get(member.nodeId().toString());
                    if (entry != null && (entry.kind() != ProjectPage.Kind.CLASSIC || entry.domain() != category)) continue;
                    if (graph.node(member.nodeId()).isPresent() && occupied.add(member.nodeId())) members.add(member);
                }
                if (!members.isEmpty()) lanes.computeIfAbsent(family.id(), id -> new Family(id,family.title(),
                        family.translationKey(),family.nameKeys(),new ArrayList<>())).members().addAll(members);
            }
        });
        var published = List.copyOf(lanes.values());
        // Authored entries without a server sibling position use identity to break rank ties.
        for (var entry : disclosed.values().stream().sorted(Comparator.comparing(ProjectPage.Tile::id)).toList()) {
            if (entry.domain() != category) continue;
            var id = ResourceLocation.tryParse(entry.id());
            if (!occupied.add(id)) continue;
            boolean individual = entry.kind() == ProjectPage.Kind.CLASSIC;
            var branch = ResourceLocation.tryParse(individual ? "taczweaponblueprints:individual" : entry.branch());
            var lane = lanes.computeIfAbsent(branch, key -> {
                String path = key.getPath().isEmpty() ? key.getNamespace() : key.getPath().replace('_',' ');
                return new Family(key, Character.toUpperCase(path.charAt(0)) + path.substring(1),
                        Optional.empty(), List.of(), new ArrayList<>());
            });
            lane.members().add(new ResearchTechTreePresentation.Member(id, entry.rank(), 0L, Optional.empty(),
                    ResearchTechTreeContract.PlacementOrigin.EXACT, Optional.empty()));
        }
        for (var lane : lanes.values()) {
            // Stable sort retains server sibling order within ranks.
            lane.members().sort(Comparator.comparingInt(ResearchTechTreePresentation.Member::rank));
            orderPeers(lane.members(),disclosed);
        }
        // Match authored branch IDs first. Weave independent branches into the published
        // order by their first rank. Neither display order nor proximity creates an edge.
        var added = lanes.values().stream().skip(published.size())
                .sorted(Comparator.comparingInt((Family lane) -> lane.members().get(0).rank())
                        .thenComparing(Family::id)).toList();
        var ordered = new ArrayList<Family>(lanes.size());
        for (int i = 0; i < Math.max(added.size(), published.size()); i++) {
            if (i < added.size()) ordered.add(added.get(i));
            if (i < published.size()) ordered.add(published.get(i));
        }
        // A shared starting project in a lane of its own belongs between its branches.
        // Only move the new lane, preserving the relative order of all published families.
        if (!added.isEmpty() && added.get(0).members().size() == 1) {
            var start = added.get(0);
            var root = disclosed.get(start.members().get(0).nodeId().toString());
            if (root != null && root.kind() != ProjectPage.Kind.CLASSIC && root.links().isEmpty()) {
                var branches = new ArrayList<Family>();
                for (var lane : ordered) {
                    boolean child = lane.members().stream().map(m -> disclosed.get(m.nodeId().toString()))
                            .filter(java.util.Objects::nonNull)
                            .anyMatch(t -> t.links().stream().anyMatch(link -> link.parent().equals(root.id())));
                    if (child) branches.add(lane);
                }
                if (branches.size() >= 2) {
                    ordered.remove(start);
                    ordered.add(ordered.indexOf(branches.get(branches.size()/2)), start);
                }
            }
        }
        return place(List.of(), graph, ordered, disclosed, roomy);
    }

    /** Within an equal authored rank, place disclosed dependencies before their children.
     * Published sibling positions keep their order. Never follow a cross-rank or cross-lane edge. */
    private static void orderPeers(List<ResearchTechTreePresentation.Member> members, Map<String,ProjectPage.Tile> catalog) {
        for (int start=0; start<members.size();) {
            int end = start+1;
            while (end<members.size() && members.get(start).rank()==members.get(end).rank()) end++;
            if (end-start>1) {
                var peers = members.subList(start,end);
                var byId = new LinkedHashMap<String,ResearchTechTreePresentation.Member>();
                for (var m : peers) byId.put(m.nodeId().toString(),m);
                var degree = new HashMap<String,Integer>();
                var children = new HashMap<String,List<String>>();
                for (String id : byId.keySet()) {
                    var owner = catalog.get(id);
                    if (owner == null || owner.kind()==ProjectPage.Kind.CLASSIC) continue;
                    for (var link : owner.links()) {
                        // Purchase rules affect the wires, not the authored placement.
                        if (!byId.containsKey(link.parent())) continue;
                        degree.merge(id,1,Integer::sum);
                        children.computeIfAbsent(link.parent(), k -> new ArrayList<>()).add(id);
                    }
                }
                if (!degree.isEmpty()) {
                    var queue = new ArrayList<String>();
                    for (var id : byId.keySet()) if (!degree.containsKey(id)) queue.add(id);
                    for (int i=0; i<queue.size(); i++) {
                        for (var child : children.getOrDefault(queue.get(i),List.of()))
                            if (degree.merge(child,-1,Integer::sum)==0) queue.add(child);
                    }
                    if (queue.size()==peers.size())
                        for (int i=0; i<queue.size(); i++) peers.set(i,byId.get(queue.get(i)));
                }
            }
            start = end;
        }
    }

    private static TechTreeSheetLayout place(List<ResearchTechTreePresentation.BandLabel> bands,
            ResearchTreeGraph graph, List<Family> families, Map<String,ProjectPage.Tile> disclosed, boolean roomy) {
        int extra = roomy ? 10 : 0;
        Map<ResourceLocation, Integer> bandIndex = new HashMap<>();
        for (int index = 0; index < bands.size(); index++) {
            bandIndex.put(bands.get(index).id(), index);
        }
        // A row names the node's own server-disclosed bench requirement. Prerequisites can
        // occupy a higher row; the selected route quote explains any remaining higher-tier work.
        boolean byBench = !disclosed.isEmpty() || families.stream().flatMap(lane -> lane.members().stream())
                .anyMatch(member -> graph.node(member.nodeId()).filter(n -> n.benchTier() > 0).isPresent());
        int bandCount = byBench ? ResearchTreeGraph.MAX_BENCH_TIER + 1 : Math.max(1, bands.size());
        int maxRank = 0;
        for (var lane : families) {
            for (var member : lane.members()) {
                maxRank = Math.max(maxRank, member.rank());
            }
        }

        // cells[lane][band] keeps the server's order: rank first, then sibling order.
        List<List<List<ResourceLocation>>> cells = new ArrayList<>();
        boolean[] bandUsed = new boolean[bandCount];
        List<Family> placedLanes = new ArrayList<>();
        for (var lane : families) {
            List<List<ResourceLocation>> laneCells = new ArrayList<>();
            for (int band = 0; band < bandCount; band++) {
                laneCells.add(new ArrayList<>());
            }
            boolean any = false;
            for (var member : lane.members()) {
                var placed = graph.node(member.nodeId());
                var typed = disclosed.get(member.nodeId().toString());
                if (placed.isEmpty() && typed == null) {
                    continue;
                }
                if (byBench) {
                    int tier = typed != null ? typed.tier() : placed.orElseThrow().benchTier();
                    int row = tier > 0 ? tier - 1 : ResearchTreeGraph.MAX_BENCH_TIER;
                    laneCells.get(row).add(member.nodeId());
                    bandUsed[row] = true;
                    any = true;
                    continue;
                }
                int fallback = (int) Math.min(bandCount - 1, (long) member.rank() * bandCount / (maxRank + 1L));
                int band = member.bandId().map(bandIndex::get).orElse(fallback);
                laneCells.get(band).add(member.nodeId());
                bandUsed[band] = true;
                any = true;
            }
            if (any) {
                cells.add(laneCells);
                placedLanes.add(lane);
            }
        }
        if (placedLanes.isEmpty()) {
            return EMPTY;
        }

        var slots = new HashMap<ResourceLocation,Slot>();
        int[] rowCounts = new int[bandCount];
        int[] perRow = new int[placedLanes.size()];
        int[] laneX = new int[placedLanes.size()];
        var ranks = new HashMap<ResourceLocation,Integer>();
        for (var family : placedLanes) {
            for (var member : family.members()) ranks.put(member.nodeId(), member.rank());
        }
        for (int band = 0; band < bandCount; band++) {
            rowCounts[band] = packBand(band, cells, ranks, graph, disclosed, slots, perRow);
        }
        int x = MARGIN;
        for (int lane = 0; lane < placedLanes.size(); lane++) {
            laneX[lane] = x;
            x += laneWidth(perRow[lane], extra) + LANE_GAP + extra;
        }
        int sheetWidth = x - LANE_GAP - extra + MARGIN;

        List<Tile> tiles = new ArrayList<>();
        List<Tier> tiers = new ArrayList<>();
        int[] laneLearned = new int[placedLanes.size()];
        int[] laneTotal = new int[placedLanes.size()];
        // The first tier caption is full-size under the pinned header even at 30% overview.
        int y = HEADER_HEIGHT + 12;
        int tierIndex = 0;
        for (int band = 0; band < bandCount; band++) {
            if (!bandUsed[band]) {
                continue;
            }
            int rows = rowCounts[band];
            int gateY = y;
            int top = gateY + GATE_HEIGHT + GATE_SPACING;
            int tierLearned = 0;
            int tierTotal = 0;
            for (int lane = 0; lane < placedLanes.size(); lane++) {
                List<ResourceLocation> cell = cells.get(lane).get(band);
                for (ResourceLocation nodeId : cell) {
                    var slot = slots.get(nodeId);
                    tiles.add(new Tile(nodeId, lane, tierIndex,
                            laneX[lane] + slot.column() * (TILE_WIDTH + GAP_X + extra),
                            top + slot.row() * (TILE_HEIGHT + GAP_Y + extra)));
                    var entry = disclosed.get(nodeId.toString());
                    boolean learned = entry != null ? entry.state() == ProjectProgress.Status.COMPLETE
                            : graph.node(nodeId).map(ResearchTreeGraph.Node::learned).orElse(false);
                    tierTotal++;
                    laneTotal[lane]++;
                    if (learned) {
                        tierLearned++;
                        laneLearned[lane]++;
                    }
                }
            }
            int height = rows * (TILE_HEIGHT + GAP_Y + extra);
            boolean named = !byBench && band < bands.size();
            String title = named ? bands.get(band).title() : "";
            Optional<String> key = named ? bands.get(band).translationKey() : Optional.empty();
            int benchTier = !byBench ? BAND_ROW : band < ResearchTreeGraph.MAX_BENCH_TIER ? band + 1 : UNKNOWN_ROW;
            tiers.add(new Tier(tierIndex, benchTier, title, key, gateY, top, height, tierLearned, tierTotal));
            y = top + height;
            tierIndex++;
        }
        int sheetHeight = y + MARGIN;

        List<Lane> lanes = new ArrayList<>();
        for (int lane = 0; lane < placedLanes.size(); lane++) {
            var view = placedLanes.get(lane);
            lanes.add(new Lane(view.id(), view.title(), view.translationKey(), view.nameKeys(), laneX[lane],
                    laneWidth(perRow[lane], extra),
                    laneLearned[lane], laneTotal[lane]));
        }

        Map<ResourceLocation, Tile> byId = new LinkedHashMap<>();
        var columns = new HashMap<Integer,java.util.NavigableSet<Integer>>();
        for (Tile tile : tiles) {
            byId.put(tile.nodeId(), tile);
            columns.computeIfAbsent(tile.x(), ignored -> new java.util.TreeSet<>()).add(tile.y());
        }
        List<Wire> wires = new ArrayList<>();
        for (Tile tile : tiles) {
            Integer above = columns.get(tile.x()).lower(tile.y());
            var entry = disclosed.get(tile.nodeId().toString());
            if (entry != null) {
                int[] alternatives = new int[64];
                int groups = 0;
                int[] port = new int[64];
                for (var link : entry.links()) {
                    if (link.required() && alternatives[link.group()]++ == 0) port[link.group()] = groups++;
                }
                // Ordinary AND requirements join under the parent row. Alternatives,
                // individual grants and separate gates keep distinct landing points.
                boolean join = groups > 1 && entry.links().stream().filter(ProjectPage.Link::required)
                        .allMatch(link -> link.type() == NodeRequirement.Type.NODE && alternatives[link.group()] == 1);
                for (int index = 0; index < entry.links().size(); index++) {
                    var link = entry.links().get(index);
                    if (!link.required()) continue;
                    var id = ResourceLocation.tryParse(link.parent());
                    int offset = join ? 0 : portOffset(port[link.group()],groups);
                    wires.add(connect(id,byId.get(id),tile,alternatives[link.group()]>1,link.type(),index,offset,above));
                }
                continue;
            }
            if (graph.node(tile.nodeId()).isEmpty()) continue;
            var groups = graph.requirementGroupsOf(tile.nodeId());
            boolean join = groups.size() > 1 && groups.stream().allMatch(g -> g.visibleAlternativeIds().size() == 1
                    && g.hiddenAlternativeCount() == 0 && g.externalAlternativeCount() == 0);
            int groupIndex = 0;
            for (var group : groups) {
                int offset = join ? 0 : portOffset(groupIndex++,groups.size());
                boolean alternative = group.visibleAlternativeIds().size() + group.hiddenAlternativeCount()
                        + group.externalAlternativeCount() > 1;
                for (ResourceLocation prerequisite : group.visibleAlternativeIds()) {
                    wires.add(connect(prerequisite,byId.get(prerequisite),tile,alternative,NodeRequirement.Type.NODE,-1,offset,above));
                }
            }
        }
        return new TechTreeSheetLayout(lanes, tiers, tiles, wires, sheetWidth, sheetHeight);
    }

    private record Slot(int lane, int band, int row, int column) {}

    /** Lay out a whole tier together. A dependency in another family must also
     * finish above its child. Keep the server order whenever dependencies allow. */
    private static int packBand(int band, List<List<List<ResourceLocation>>> cells,
            Map<ResourceLocation,Integer> ranks, ResearchTreeGraph graph, Map<String,ProjectPage.Tile> disclosed,
            Map<ResourceLocation,Slot> slots, int[] perRow) {
        var lanes = new LinkedHashMap<ResourceLocation,Integer>();
        var order = new HashMap<ResourceLocation,Integer>();
        for (int lane = 0; lane < cells.size(); lane++) {
            for (var id : cells.get(lane).get(band)) {
                order.put(id, lanes.size());
                lanes.put(id, lane);
            }
        }
        var children = new HashMap<ResourceLocation,List<ResourceLocation>>();
        var pending = new HashMap<ResourceLocation,Integer>();
        var minimum = new HashMap<ResourceLocation,Integer>();
        var ready = new java.util.PriorityQueue<ResourceLocation>(Comparator.comparingInt(order::get));
        for (var id : lanes.keySet()) {
            var owner = disclosed.get(id.toString());
            // Target-only mode hides the wires but preserves authored placement.
            var parents = owner != null
                    ? owner.links().stream().map(l -> ResourceLocation.tryParse(l.parent()))
                    : graph.requirementGroupsOf(id).stream().flatMap(g -> g.visibleAlternativeIds().stream());
            parents.filter(lanes::containsKey).distinct().forEach(parent -> {
                children.computeIfAbsent(parent, ignored -> new ArrayList<>()).add(id);
                pending.merge(id, 1, Integer::sum);
            });
            if (!pending.containsKey(id)) ready.add(id);
        }
        int[] row = new int[cells.size()], column = new int[cells.size()], previous = new int[cells.size()];
        int height = 0;
        var fallback = lanes.keySet().iterator();
        for (int placed = 0; placed < lanes.size(); placed++) {
            // Alternative groups can contain cycles. Break a tie in publication order.
            if (ready.isEmpty()) {
                ResourceLocation next;
                do { next = fallback.next(); } while (slots.containsKey(next));
                ready.add(next);
            }
            var id = ready.remove();
            int lane = lanes.get(id), rank = ranks.get(id);
            int first = minimum.getOrDefault(id, 0);
            if (row[lane] < first || column[lane] == MAX_PER_ROW || column[lane] > 0 && previous[lane] != rank) {
                row[lane] = Math.max(first, row[lane] + 1);
                column[lane] = 0;
            }
            slots.put(id, new Slot(lane, band, row[lane], column[lane]++));
            previous[lane] = rank;
            perRow[lane] = Math.max(perRow[lane], column[lane]);
            height = Math.max(height, row[lane] + 1);
            for (var child : children.getOrDefault(id, List.of())) {
                if (slots.containsKey(child)) continue;
                minimum.merge(child, row[lane] + 1, Math::max);
                if (pending.merge(child, -1, Integer::sum) == 0) ready.add(child);
            }
        }
        return height;
    }

    private static int portOffset(int index, int count) {
        // Bound fan-in to the tile width. The inspector retains every group for large requirement sets.
        if (count <= 1) return 0;
        return (int)Math.round((index - (count-1)/2.0) * Math.min(16.0,40.0/(count-1)));
    }

    private static Wire connect(ResourceLocation id, Tile source, Tile target, boolean alternative,
            NodeRequirement.Type type, int linkIndex, int port, Integer above) {
        boolean remote = source == null || Math.abs(source.x()-target.x()) > REACH_X
                || Math.abs(source.y()-target.y()) > REACH_Y;
        boolean straight = !remote && port == 0 && source.x() == target.x() && above != null && source.y() == above;
        var segments = remote ? List.<Segment>of() : straight
                ? List.of(new Segment(source.centerX(),source.y()+TILE_HEIGHT,target.centerX(),target.y()-1))
                : List.copyOf(route(source,target,port));
        return new Wire(id,target.nodeId(),segments,alternative,
                source == null || source.lane()!=target.lane(),type,linkIndex,port);
    }

    private record Family(ResourceLocation id, String title, Optional<String> translationKey, List<String> nameKeys,
            List<ResearchTechTreePresentation.Member> members) { }

    private static final String TYPE_NAME = "gui.taczweaponblueprints.journal.category.";

    private static int familyRank(String type) {
        int index = FAMILY_ORDER.indexOf(type);
        return index < 0 ? FAMILY_ORDER.size() : index;
    }

    private static String typePath(String type) {
        return type.toLowerCase(java.util.Locale.ROOT).replaceAll("[^a-z0-9_.-]", "_");
    }

    /**
     * Lanes that follow the branches the server generated. A lane whose members carry no branch,
     * or only one, is kept as the pack author built it. Each branch is named after the weapon
     * type it mostly holds, plus a second type when that makes up a quarter of it or more.
     */
    private static List<Family> branches(ResearchTechTreePresentation.DomainView domain, ResearchTreeGraph graph) {
        List<Family> result = new ArrayList<>();
        // Published branch containment takes priority over automatic placement. Preserve sibling order
        // inside each rank and keep nested branches adjacent. Unassigned members retain their lanes.
        var owned = new java.util.HashSet<ResourceLocation>();
        if (!domain.branches().isEmpty()) {
            var placements = new HashMap<ResourceLocation,ResearchTechTreePresentation.Member>();
            domain.lanes().forEach(l -> l.members().forEach(m -> placements.put(m.nodeId(),m)));
            var children = new HashMap<Optional<ResourceLocation>,List<ResearchTechTreeBranch>>();
            for (var branch : domain.branches())
                children.computeIfAbsent(branch.parent(), ignored -> new ArrayList<>()).add(branch);
            var order = new ArrayList<ResearchTechTreeBranch>();
            appendBranches(children,Optional.empty(),order);
            for (var branch : order) {
                var members = branch.members().stream().filter(id -> graph.node(id).isPresent()).map(placements::get)
                        .sorted(Comparator.comparingInt(ResearchTechTreePresentation.Member::rank)
                                .thenComparingLong(ResearchTechTreePresentation.Member::siblingOrder)
                                .thenComparing(m -> m.nodeId().toString())).toList();
                if (members.isEmpty()) continue;
                owned.addAll(branch.members());
                result.add(new Family(branch.id(), branch.title().isEmpty() ? branch.id().getPath().replace('_',' ')
                        : branch.title(),branch.translationKey(),List.of(),members));
            }
        }
        for (var lane : domain.lanes()) {
            Map<Integer, List<ResearchTechTreePresentation.Member>> byBranch = new java.util.TreeMap<>();
            for (var member : lane.members()) {
                if (!owned.contains(member.nodeId()) && graph.node(member.nodeId()).isPresent()) {
                    byBranch.computeIfAbsent(member.automaticBranch().map(
                            ResearchTechTreePresentation.AutomaticBranchPlacement::branchIndex).orElse(-1),
                            ignored -> new ArrayList<>()).add(member);
                }
            }
            if (byBranch.isEmpty()) continue;
            if (byBranch.size() == 1) {
                result.add(new Family(lane.id(), lane.title(), lane.translationKey(), List.of(),
                        byBranch.values().iterator().next()));
                continue;
            }
            List<Family> split = new ArrayList<>();
            Map<Family, String> leading = new HashMap<>();
            for (var entry : byBranch.entrySet()) {
                Map<String, Integer> counts = new HashMap<>();
                for (var member : entry.getValue()) {
                    counts.merge(graph.node(member.nodeId()).orElseThrow().itemType(), 1, Integer::sum);
                }
                List<String> types = new ArrayList<>(counts.keySet());
                types.sort(Comparator.<String>comparingInt(type -> -counts.get(type))
                        .thenComparingInt(TechTreeSheetLayout::familyRank).thenComparing(Comparator.naturalOrder()));
                List<String> names = new ArrayList<>();
                names.add(TYPE_NAME + typePath(types.get(0)));
                if (types.size() > 1 && counts.get(types.get(1)) * 4 >= entry.getValue().size()) {
                    names.add(TYPE_NAME + typePath(types.get(1)));
                }
                Family family = new Family(ResourceLocation.fromNamespaceAndPath(lane.id().getNamespace(),
                        lane.id().getPath() + "/branch_" + (entry.getKey() < 0 ? "none" : entry.getKey())),
                        lane.title(), lane.translationKey(), names, entry.getValue());
                leading.put(family, types.get(0));
                split.add(family);
            }
            split.sort(Comparator.<Family>comparingInt(family -> familyRank(leading.get(family)))
                    .thenComparing(family -> family.id().toString()));
            result.addAll(split);
        }
        return result;
    }

    private static void appendBranches(Map<Optional<ResourceLocation>,List<ResearchTechTreeBranch>> children,
            Optional<ResourceLocation> parent, List<ResearchTechTreeBranch> order) {
        var siblings = children.get(parent);
        if (siblings == null) return;
        siblings.sort(Comparator.comparingInt(ResearchTechTreeBranch::order).thenComparing(b -> b.id().toString()));
        for (var branch : siblings) {
            order.add(branch);
            appendBranches(children,Optional.of(branch.id()),order);
        }
    }

    /** Weapon types in the order players meet them, sidearms first. Anything else follows alphabetically. */
    private static final List<String> FAMILY_ORDER = List.of("pistol", "smg", "shotgun", "rifle", "dmr", "sniper", "mg", "rpg");

    /**
     * The lanes to draw. A lane the pack author built is kept as it is. A lane that mixes several
     * weapon types, such as the automatic catch-all lane, is split into one lane per type.
     */
    private static List<Family> families(ResearchTechTreePresentation.DomainView domain, ResearchTreeGraph graph) {
        List<Family> result = new ArrayList<>();
        for (var lane : domain.lanes()) {
            Map<String, List<ResearchTechTreePresentation.Member>> byType = new LinkedHashMap<>();
            for (var member : lane.members()) {
                graph.node(member.nodeId()).ifPresent(node ->
                        byType.computeIfAbsent(node.itemType(), ignored -> new ArrayList<>()).add(member));
            }
            if (domain.domain() != ResearchTechTreeContract.Domain.WEAPONS || byType.size() < 2) {
                result.add(new Family(lane.id(), lane.title(), lane.translationKey(), List.of(), lane.members()));
                continue;
            }
            List<String> types = new ArrayList<>(byType.keySet());
            types.sort(Comparator.comparingInt(TechTreeSheetLayout::familyRank).thenComparing(Comparator.naturalOrder()));
            for (String type : types) {
                String path = typePath(type);
                String fallback = type.isEmpty() ? type
                        : Character.toUpperCase(type.charAt(0)) + type.substring(1).replace('_', ' ');
                result.add(new Family(
                        ResourceLocation.fromNamespaceAndPath(lane.id().getNamespace(), lane.id().getPath() + "/" + path),
                        fallback, Optional.of(TYPE_NAME + path), List.of(), byType.get(type)));
            }
        }
        return result;
    }

    private static int laneWidth(int tilesPerRow, int extra) {
        return tilesPerRow * TILE_WIDTH + (tilesPerRow - 1) * (GAP_X + extra);
    }

    /** Right-angle path that leaves the bottom of the source, travels in the gaps, and enters the top of the target. */
    static List<Segment> route(Tile source, Tile target) {
        return route(source,target,0);
    }

    private static List<Segment> route(Tile source, Tile target, int port) {
        List<Segment> segments = new ArrayList<>();
        int startX = source.centerX();
        int endX = target.centerX() + port;
        boolean fromRight = startX > target.centerX() || startX == target.centerX() && port > 0;
        int channel = fromRight ? target.x()+TILE_WIDTH+GAP_X/2 : target.x()-GAP_X/2;
        if (source.y() >= target.y()) {
            // Same row or below: leave from the top and come in over the target through the row gaps.
            int overSource = source.y() - WIRE_OFFSET;
            int overTarget = target.y() - WIRE_OFFSET;
            add(segments, startX, source.y() - 1, startX, overSource);
            if (overSource != overTarget) {
                add(segments, startX, overSource, channel, overSource);
                add(segments, channel, overSource, channel, overTarget);
                add(segments, channel, overTarget, endX, overTarget);
            } else {
                add(segments, startX, overSource, endX, overTarget);
            }
            add(segments, endX, overTarget, endX, target.y() - 1);
            return segments;
        }
        int leave = source.y() + TILE_HEIGHT;
        int below = leave + WIRE_OFFSET;
        int above = target.y() - WIRE_OFFSET;
        if (below >= above) {
            add(segments, startX, leave, startX, above);
            add(segments, startX, above, endX, above);
            add(segments, endX, above, endX, target.y() - 1);
            return segments;
        }
        // Rows lie between the two tiles, so drop down the gap beside the target's column instead of through them.
        add(segments, startX, leave, startX, below);
        add(segments, startX, below, channel, below);
        add(segments, channel, below, channel, above);
        add(segments, channel, above, endX, above);
        add(segments, endX, above, endX, target.y() - 1);
        return segments;
    }

    private static void add(List<Segment> segments, int x1, int y1, int x2, int y2) {
        if (x1 != x2 || y1 != y2) {
            segments.add(new Segment(x1, y1, x2, y2));
        }
    }
}
