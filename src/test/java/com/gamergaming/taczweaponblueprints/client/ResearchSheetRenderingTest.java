package com.gamergaming.taczweaponblueprints.client;

import static org.junit.jupiter.api.Assertions.*;

import java.util.*;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;
import com.gamergaming.taczweaponblueprints.client.ui.UiSheet.TileState;
import com.gamergaming.taczweaponblueprints.network.ProjectPage.*;
import com.gamergaming.taczweaponblueprints.progression.project.ProjectProgress.Status;
import com.gamergaming.taczweaponblueprints.research.catalog.NodeRequirement.Type;
import com.gamergaming.taczweaponblueprints.research.catalog.UnlockKey;
import com.gamergaming.taczweaponblueprints.research.tree.ResearchTechTreeContract.Domain;
import com.gamergaming.taczweaponblueprints.research.tree.ResearchTreeGraph;
import net.minecraft.resources.ResourceLocation;

class ResearchSheetRenderingTest {
    private static ResourceLocation id(String name) { return ResourceLocation.tryParse("test:"+name); }
    private static final Domain WEAPONS = Domain.WEAPONS;

    private static Tile project(String name, String lane, int rank, int tier, Link... links) {
        return new Tile("test:"+name,name,"minecraft:paper",WEAPONS,"test:"+lane,rank,Kind.PROJECT,
                Status.AVAILABLE,tier,rewards(name,2,0),List.of(links));
    }

    private static List<Reward> rewards(String name, int size, int known) {
        return IntStream.range(0,size).mapToObj(i -> new Reward(UnlockKey.blueprint(id(name+i)),i<known,false,
                Optional.empty())).toList();
    }

    private static Tile with(Tile t, Status state, List<Reward> rewards) {
        return new Tile(t.id(),t.title(),t.icon(),t.domain(),t.branch(),t.rank(),t.kind(),state,t.tier(),rewards,t.links());
    }

    @Test void onlyUnmetMandatoryGatesCountAsSeparateSteps() {
        var child = project("end", "main", 1, 1, needs("a"), needs("b"),
                new Link(1, Type.GATE, "test:start", -1, true, true),
                new Link(2, Type.GATE, "test:middle", -1, true, false),
                new Link(3, Type.GATE, "test:last", -1, true, false));
        assertEquals(2, ResearchSheetHover.missingGates(child));
    }

    @Test void hoverNeverPresentsHiddenOrAlternativeParentsAsMandatory() {
        var end = id("end");
        var start = new ResearchTreeGraph.RequirementGroup(end, 0, List.of(id("a")), 0, false);
        var second = new ResearchTreeGraph.RequirementGroup(end, 1, List.of(id("b")), 0, false);
        var choice = new ResearchTreeGraph.RequirementGroup(end, 1, List.of(id("b"), id("c")), 0, false);
        var hidden = new ResearchTreeGraph.RequirementGroup(end, 1, List.of(id("b")), 1, false, false);
        java.util.function.Function<ResourceLocation, Optional<String>> names = key -> Optional.of(key.getPath());
        var text = ResearchSheetHover.prerequisites(List.of(start, second), names).orElseThrow();
        var label = (net.minecraft.network.chat.contents.TranslatableContents) text.getContents();
        assertArrayEquals(new Object[]{"a", 1}, label.getArgs());
        assertTrue(ResearchSheetHover.prerequisites(List.of(start, choice), names).isEmpty());
        assertTrue(ResearchSheetHover.prerequisites(List.of(start, hidden), names).isEmpty());
        assertTrue(ResearchSheetHover.prerequisites(List.of(start), key -> Optional.empty()).isEmpty());
    }

    private static Link needs(String name) { return new Link(0,Type.NODE,"test:"+name,-1,true,false); }

    private static TechTreeSheetLayout place(Collection<Tile> nodes) {
        var entries = new LinkedHashMap<String,Tile>();
        for (var t : nodes) entries.put(t.id(),t);
        return TechTreeSheetLayout.mixed(WEAPONS,Optional.empty(),ResearchTreeGraph.EMPTY,
                TechTreeSheetLayout.Arrangement.BRANCHES,entries);
    }

    @Test void siblingsAndSharedSuccessorsRetainTheirRanksRegardlessOfRewardCountOrArrivalOrder() {
        var root = project("z","one",1,1);
        var left = project("a","one",1,1,needs("z"));
        var right = project("b","one",1,1,needs("z"));
        var end = project("end","one",2,1,needs("a"),new Link(1,Type.NODE,"test:b",-1,true,false));
        var layout = place(List.of(left,right,root,end));
        assertEquals(4,layout.tiles().size());
        assertEquals(4,layout.wires().size());
        assertTrue(layout.wiresInto(id("end")).stream().allMatch(w -> !w.alternative() && w.port() == 0));
        assertTrue(layout.tile(id("z")).orElseThrow().y()<layout.tile(id("a")).orElseThrow().y());
        assertEquals(layout.tile(id("a")).orElseThrow().y(),layout.tile(id("b")).orElseThrow().y());
        assertTrue(layout.tile(id("end")).orElseThrow().y()>layout.tile(id("b")).orElseThrow().y());
        var changed = with(root,Status.PARTIAL,rewards("z",64,35));
        var other = place(List.of(end,right,changed,left));
        assertEquals(layout.tiles(),other.tiles());
        assertEquals(layout.wires(),other.wires());
        assertEquals("35/64",ResearchMapPresentation.count(changed));
    }

    @Test void onlyTheQuotedMemberIsHighlightedAndOptionalEdgesAreNeverDrawn() {
        var root = project("source","one",0,3);
        var target = project("target","two",1,1,
                new Link(0,Type.NODE,"test:source",-1,false,false),
                new Link(1,Type.BLUEPRINT,"test:source",0,true,false),
                new Link(1,Type.BLUEPRINT,"test:source",1,true,false));
        var layout = place(List.of(root,target));
        assertEquals(2,layout.wiresInto(id("target")).size());
        assertTrue(layout.wires().stream().allMatch(w -> w.member() && w.alternative() && w.crossLane()));
        assertEquals(1,layout.tiers().get(layout.tile(id("target")).orElseThrow().tier()).benchTier());
        assertEquals(List.of(layout.wires().get(1)),layout.quotedWires(List.of(new Detail(Line.CHOICE,target.id(),2))));
        assertTrue(layout.quotedWires(List.of(new Detail(Line.CHOICE,target.id(),0))).isEmpty());
        assertTrue(layout.quotedWires(List.of()).isEmpty());
        checkBounds(layout);
    }

    @Test void aSharedFirstProjectSitsAboveTheBranchesItUnlocksWithinTheSameTier() {
        var basics = project("basics","training",0,1);
        var frames = project("frames","compact",1,1,needs("basics"));
        var service = project("service","pistols",1,1,needs("basics"));
        var actions = project("actions","compact",2,2,needs("frames"));
        var layout = place(List.of(actions, frames, basics, service));
        var first = layout.tile(id("basics")).orElseThrow();
        var second = layout.tile(id("frames")).orElseThrow();
        assertEquals(first.tier(), second.tier());
        assertEquals(1, first.lane(), "the shared start belongs between its branches");
        assertEquals(1, layout.wiresInto(id("actions")).get(0).segments().size(),
                "a clear column needs no detour");
        assertTrue(first.y() + TechTreeSheetLayout.TILE_HEIGHT < second.y());
        assertEquals(second.y(), layout.tile(id("service")).orElseThrow().y());
        assertTrue(second.y() < layout.tile(id("actions")).orElseThrow().y());
        var path = layout.quotedWires(List.of(new Detail(Line.CHOICE,frames.id(),0),
                new Detail(Line.CHOICE,actions.id(),0)));
        assertEquals(2, path.size());
        for (var wire : path) {
            assertEquals(layout.tile(wire.from()).orElseThrow().y() + TechTreeSheetLayout.TILE_HEIGHT,
                    wire.segments().get(0).y1());
            assertEquals(layout.tile(wire.to()).orElseThrow().y() - 1,
                    wire.segments().get(wire.segments().size()-1).y2());
        }
        checkBounds(layout);
    }

    @Test void gatesAndCrossCategoryDestinationsSurviveWithoutInventingLocalTiles() {
        var gate = new Tile("test:gate","Workshop","minecraft:paper",Domain.AMMO,"test:training",0,
                Kind.MILESTONE,Status.CONFIRM,1,List.of(),List.of());
        var child = project("child","one",0,1,new Link(0,Type.GATE,gate.id(),-1,true,false));
        var layout = place(List.of(gate,child));
        assertEquals(1,layout.tiles().size());
        var wire = layout.quotedWires(List.of(new Detail(Line.CHOICE,child.id(),0))).get(0);
        assertTrue(wire.gate());
        assertTrue(wire.remote());
        assertFalse(wire.alternative());
        assertEquals(id("gate"),wire.from());
        assertEquals("",ResearchMapPresentation.count(gate));
        assertFalse(ResearchSheetTiles.confirmation(gate));
    }

    @Test void partialKnownManualExternalAndBlockedHaveDistinctEvidence() {
        var tile = project("a","one",0,2);
        assertEquals(TileState.LOCKED,ResearchSheetTiles.state(tile,false,1,false));
        assertEquals(TileState.OPEN,ResearchSheetTiles.state(tile,false,2,false));
        assertEquals(TileState.LOCKED,ResearchSheetTiles.state(tile,false,2,true));
        assertEquals(TileState.READY,ResearchSheetTiles.state(tile,true,2,false));
        var all = rewards("a",2,2);
        var manual = with(tile,Status.CONFIRM,all);
        assertTrue(ResearchSheetTiles.confirmation(manual));
        assertEquals(TileState.OPEN,ResearchSheetTiles.state(manual,false,2,false));
        assertEquals(TileState.LEARNED,ResearchSheetTiles.state(with(tile,Status.COMPLETE,all),false,1,false));
        assertEquals(TileState.LOCKED,ResearchSheetTiles.state(with(tile,Status.EXTERNAL,List.of(
                new Reward(UnlockKey.blueprint(id("b")),false,true,Optional.empty()))),false,3,false));
        assertEquals("1/2",ResearchMapPresentation.count(with(tile,Status.PARTIAL,rewards("a",2,1))));
    }

    @Test void aGateAndAnAlternativeGroupHaveSeparatePortsEvenWhenTheyShareARow() {
        var gate = new Tile("test:gate","Workshop","minecraft:paper",WEAPONS,"test:training",0,
                Kind.MILESTONE,Status.CONFIRM,1,List.of(),List.of());
        var child = project("end","main",1,1,needs("a"),needs("b"),new Link(1,Type.GATE,"test:gate",-1,true,false));
        var layout = place(List.of(gate,project("a","main",0,1),project("b","main",0,1),child));
        assertEquals(TileState.LOCKED,ResearchSheetTiles.state(child,false,3,false));
        var wires = layout.wiresInto(id("end"));
        assertEquals(3,wires.size());
        assertEquals(wires.get(0).port(),wires.get(1).port());
        assertNotEquals(wires.get(0).port(),wires.get(2).port());
        checkBounds(layout);
    }

    @Test void theLastDisclosedOptionHasItsOwnIdentity() {
        var options = IntStream.range(0,64).mapToObj(i -> new Link(0,Type.BLUEPRINT,"test:source",i,true,false))
                .toArray(Link[]::new);
        var source = with(project("source","one",0,1),Status.AVAILABLE,rewards("source",64,0));
        var target = project("end","one",1,1,options);
        var layout = place(List.of(target,source));
        assertEquals(64,layout.wires().size());
        assertEquals(List.of(layout.wires().get(63)),layout.quotedWires(List.of(new Detail(Line.CHOICE,target.id(),63))));
    }

    @Test void denseTallAndWideBranchesHaveExactHitsAndNoWireThroughAnyTile() {
        var nodes = new ArrayList<Tile>();
        for (int i=0; i<150; i++) {
            String lane = i<60 ? "deep" : "side"+(i%10);
            nodes.add(project("n"+i,lane,i<60 ? i : 0,i<60 ? 1 : i%3+1,
                    i==0 ? new Link[0] : new Link[]{needs("n"+(i-1))}));
        }
        var layout = place(nodes);
        assertEquals(150,layout.tiles().size());
        assertEquals(11,layout.lanes().size());
        assertTrue(layout.wires().stream().anyMatch(TechTreeSheetLayout.Wire::remote));
        for (var tile : layout.tiles()) {
            assertEquals(tile,layout.tileAt(tile.x(),tile.y()).orElseThrow());
            assertEquals(tile,layout.tileAt(tile.x()+53.99,tile.y()+39.99).orElseThrow());
            assertTrue(layout.tileAt(tile.x()+54,tile.y()).isEmpty());
            assertTrue(layout.tileAt(tile.x(),tile.y()+40).isEmpty());
        }
        var route = layout.quotedWires(List.of(new Detail(Line.CHOICE,"test:n60",0)));
        assertFalse(route.get(0).remote());
        checkBounds(layout);
    }

    @Test void cullingMatchesFullScanIncludingLinesWithBothEndsOffscreen() {
        var nodes = new ArrayList<Tile>();
        for (int i=0; i<12; i++) nodes.add(project("n"+i,"a",i,1,
                i<4 ? new Link[0] : new Link[]{needs("n"+(i-4))}));
        var layout = place(nodes);
        for (int y=-10; y<layout.height(); y+=7) {
            int top = y, bottom = y+9;
            var view = layout.visible(0,top,100,bottom);
            assertEquals(layout.tiles().stream().filter(t -> t.y()<bottom && t.y()+40>top).toList(),view.tiles());
            assertEquals(layout.wires().stream().filter(w -> w.segments().stream()
                    .anyMatch(s -> s.intersects(0,top,100,bottom))).toList(),view.wires());
        }
        var gap = layout.tiles().get(1).y()+41;
        var clipped = layout.visible(0,gap,100,gap+2);
        assertTrue(clipped.tiles().isEmpty());
        assertFalse(clipped.wires().isEmpty());
        assertTrue(layout.visible(-900,-900,-850,-850).wires().isEmpty());
    }

    private static void checkBounds(TechTreeSheetLayout layout) {
        var choices = layout.wires().stream().map(w -> new Detail(Line.CHOICE,w.to().toString(),w.linkIndex())).toList();
        for (var wire : layout.quotedWires(choices)) for (var s : wire.segments()) {
            for (var t : layout.tiles()) assertFalse(s.intersects(t.x(),t.y(),t.x()+54,t.y()+40));
        }
    }

    @Test void targetOnlyKeepsEqualRankDependenciesInTheirRowsWithoutDrawingThem() {
        var root = project("z","one",1,1);
        var child = project("a","one",1,1,needs("z"));
        var optional = project("a","one",1,1,new Link(0,Type.NODE,"test:z",-1,false,false));
        var normal = place(List.of(root,child));
        var targetOnly = place(List.of(optional,root));
        assertEquals(normal.tiles(),targetOnly.tiles());
        assertEquals(1,normal.wires().size());
        assertTrue(targetOnly.wires().isEmpty());
    }

    @Test void tierLocksUseEffectiveAccessWithoutMovingTheTile() {
        var tile = project("a","one",1,2);
        for (boolean enforce : List.of(true,false)) {
            for (boolean creative : List.of(true,false)) {
                for (boolean bypass : List.of(true,false)) {
                    int access = ResearchSheetTiles.accessLevel(1,enforce,creative,bypass);
                    boolean locked = enforce && !(creative && bypass);
                    assertEquals(locked ? TileState.LOCKED : TileState.OPEN,
                            ResearchSheetTiles.state(tile,false,access,false));
                    assertEquals(TileState.LOCKED,ResearchSheetTiles.state(tile,false,access,true));
                    assertEquals(3,ResearchSheetTiles.accessLevel(3,enforce,creative,bypass));
                }
            }
        }
        assertEquals(2,tile.tier());
    }
}
