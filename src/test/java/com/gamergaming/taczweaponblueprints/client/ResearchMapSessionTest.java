package com.gamergaming.taczweaponblueprints.client;

import static org.junit.jupiter.api.Assertions.*;
import java.util.*;
import org.junit.jupiter.api.Test;
import com.gamergaming.taczweaponblueprints.network.ProjectPage;
import com.gamergaming.taczweaponblueprints.network.ProjectPage.*;
import com.gamergaming.taczweaponblueprints.network.ProjectQuery;
import com.gamergaming.taczweaponblueprints.progression.project.ProjectProgress;
import com.gamergaming.taczweaponblueprints.research.catalog.NodeRequirement;
import com.gamergaming.taczweaponblueprints.research.catalog.UnlockKey;
import com.gamergaming.taczweaponblueprints.research.tree.ResearchTechTreeContract.Domain;
import com.gamergaming.taczweaponblueprints.research.tree.ResearchTreeGraph;
import net.minecraft.resources.ResourceLocation;

class ResearchMapSessionTest {
    final List<ProjectQuery> sent = new ArrayList<>();
    final ResearchMapSession map = new ResearchMapSession(5,sent::add);
    static final ResourceLocation TARGET = id(0);

    private static ResourceLocation id(int i) { return ResourceLocation.tryParse("example:n"+i); }
    private static Tile tile(int i) {
        var rewards = List.of(new Reward(UnlockKey.blueprint(id(i)),false,false,Optional.empty()),
                new Reward(UnlockKey.permission(id(i)),false,false,Optional.empty()));
        var links = i==0 ? List.<Link>of() : List.of(new Link(0,NodeRequirement.Type.BLUEPRINT,
                TARGET.toString(),0,true,false));
        return new Tile(id(i).toString(),"Starter "+i,"minecraft:paper",Domain.WEAPONS,"example:branch_"+(i%3),
                i,Kind.PROJECT,ProjectProgress.Status.AVAILABLE,1,rewards,links);
    }

    private ProjectQuery last() { return sent.get(sent.size()-1); }
    private ProjectPage list(int page,int total) {
        var q = last();
        return new ProjectPage(q.view(),5,q.generation(),q.sequence(),page,total,
                java.util.stream.IntStream.range(page*8,page*8+8).mapToObj(ResearchMapSessionTest::tile).toList(),
                Status.LIST,List.of(),ProjectQuery.NONE);
    }

    private void reply(Status status, List<Detail> rows, UUID token) {
        var q = last();
        map.accept(new ProjectPage(q.view(),5,q.generation(),q.sequence(),0,1,List.of(),status,rows,token));
    }

    @Test void projectOnlyLoadsEvenWithNoIndividualGraphAndTracksTypedOwners() {
        map.reset(7);
        for (int i=0; i<512; i++) {
            assertFalse(map.loaded());
            assertTrue(map.catalog().isEmpty());
            map.accept(list(i,512));
        }
        assertEquals(4096,map.catalog().size());
        assertEquals(tile(0),map.owner(UnlockKey.blueprint(TARGET)).orElseThrow());
        assertEquals(tile(0),map.owner(UnlockKey.permission(TARGET)).orElseThrow());
        var layout = TechTreeSheetLayout.mixed(Domain.WEAPONS,Optional.empty(),ResearchTreeGraph.EMPTY,
                TechTreeSheetLayout.Arrangement.BRANCHES,map.catalog());
        assertEquals(4096,layout.tiles().size());
        assertEquals(4095,layout.wires().size());
        assertEquals(3,layout.lanes().size());
        assertTrue(layout.wires().stream().allMatch(w -> w.from().equals(TARGET)));
        map.reset(8);
        assertTrue(map.catalog().isEmpty());
        assertTrue(map.owner(UnlockKey.blueprint(TARGET)).isEmpty());
        reply(Status.EMPTY,List.of(),ProjectQuery.NONE);
        assertTrue(map.loaded());
        assertTrue(map.catalog().isEmpty());
    }

    @Test void pagesAreAtomicAndBoundToViewMenuGenerationAndSequence() {
        map.reset(7);
        var old = list(0,1);
        map.reset(8);
        map.accept(old);
        var q = last();
        var page = list(0,1);
        map.accept(new ProjectPage(q.view(),6,8,q.sequence(),0,1,page.tiles(),Status.LIST,List.of(),ProjectQuery.NONE));
        map.accept(new ProjectPage(UUID.randomUUID(),5,8,q.sequence(),0,1,page.tiles(),Status.LIST,List.of(),ProjectQuery.NONE));
        map.accept(new ProjectPage(q.view(),5,7,q.sequence(),0,1,page.tiles(),Status.LIST,List.of(),ProjectQuery.NONE));
        map.accept(new ProjectPage(q.view(),5,8,1,0,1,page.tiles(),Status.LIST,List.of(),ProjectQuery.NONE));
        assertFalse(map.loaded());
        map.accept(page);
        assertEquals(8,map.catalog().size());
        map.reset(8);
        map.accept(list(0,2));
        assertEquals(8,map.catalog().size());
        map.accept(list(0,2));
        map.accept(list(1,2));
        assertEquals("list_failed",map.status());
        assertEquals(8,map.catalog().size());
        map.reset(9);
        map.accept(list(1,2));
        assertFalse(map.loaded());
        map.reset(10);
        map.accept(list(0,2));
        map.accept(list(1,3));
        assertFalse(map.loaded());
    }

    @Test void duplicateOwnersAndDanglingLinksNeverBecomeVisible() {
        map.reset(7);
        replyList(List.of(tile(0),tile(0)));
        assertFalse(map.loaded());
        map.reset(8);
        replyList(List.of(tile(1)));
        assertFalse(map.loaded());
        var other = new Tile("example:other","Another","minecraft:paper",Domain.WEAPONS,
                "example:tools",1,Kind.PROJECT,ProjectProgress.Status.AVAILABLE,1,tile(0).rewards(),List.of());
        map.reset(9);
        replyList(List.of(tile(0),other));
        assertFalse(map.loaded());
    }

    private void replyList(List<Tile> rows) {
        map.accept(new ProjectPage(last().view(),5,last().generation(),last().sequence(),0,1,rows,
                Status.LIST,List.of(),ProjectQuery.NONE));
    }

    private void quote() {
        map.inspect(TARGET);
        reply(Status.LEARN,List.of(new Detail(Line.PRICE,"",5),new Detail(Line.STEP,TARGET.toString(),5)),UUID.randomUUID());
        assertTrue(map.canPay(TARGET));
    }

    @Test void staleQuoteWrongSumAndFailureCannotAuthorizePayment() {
        map.reset(7);
        map.accept(list(0,1));
        quote();
        map.inspect(id(1));
        assertFalse(map.canPay(TARGET));
        reply(Status.LEARN,List.of(new Detail(Line.PRICE,"",5),new Detail(Line.STEP,id(1).toString(),6)),UUID.randomUUID());
        assertFalse(map.canPay(id(1)));
        quote();
        map.confirm(TARGET,0);
        reply(Status.CHANGED,List.of(),ProjectQuery.NONE);
        assertFalse(map.canPay(TARGET));
        assertTrue(map.details().isEmpty());
        assertEquals(Status.CHANGED,map.takeReceipt().status());
    }

    @Test void cappedReadRetriesAndUnknownPaymentOutcomeNeverRetryACharge() {
        map.reset(7);
        for (int i=0; i<500; i++) map.tick();
        assertEquals(3,sent.size());
        assertEquals("list_failed",map.status());
        map.reset(8);
        map.accept(list(0,1));
        quote();
        map.confirm(TARGET,0);
        map.confirm(TARGET,0);
        assertTrue(map.paying());
        for (int i=0; i<101; i++) map.tick();
        assertEquals(ProjectQuery.Action.LIST,last().action());
        assertEquals(1,sent.stream().filter(q -> q.action()==ProjectQuery.Action.CONFIRM).count());
        assertFalse(map.canPay(TARGET));
    }

    @Test void receiptAndPublicationMayArriveInEitherOrder() {
        for (boolean early : List.of(true,false)) {
            map.reset(7);
            map.accept(list(0,1));
            quote();
            map.confirm(TARGET,0);
            var payment = last();
            if (early) {
                map.reset(8);
                assertTrue(map.catalog().isEmpty());
                assertTrue(map.paying());
                assertSame(payment,last());
            }
            reply(Status.LEARN_DONE,List.of(new Detail(Line.PAID,TARGET.toString(),5),
                    new Detail(Line.GRANTS,"",2)),ProjectQuery.NONE);
            if (!early) map.reset(8);
            assertEquals(Status.LEARN_DONE,map.takeReceipt().status());
            assertFalse(map.paying());
            assertEquals(ProjectQuery.Action.LIST,last().action());
            assertEquals(8,last().generation());
            assertFalse(map.canPay(TARGET));
            assertTrue(map.catalog().isEmpty());
        }
    }

    @Test void invalidReceiptForcesAReadAndNeverReportsSuccess() {
        map.reset(7);
        map.accept(list(0,1));
        quote();
        map.confirm(TARGET,0);
        assertThrows(IllegalArgumentException.class,() -> reply(Status.LEARN_DONE,List.of(),ProjectQuery.NONE));
        reply(Status.LEARN_DONE,List.of(new Detail(Line.PAID,id(1).toString(),2),
                new Detail(Line.GRANTS,"",2)),ProjectQuery.NONE);
        assertEquals(Status.CHANGED,map.takeReceipt().status());
        assertEquals(ProjectQuery.Action.LIST,last().action());
        assertEquals(1,sent.stream().filter(q -> q.action()==ProjectQuery.Action.CONFIRM).count());
    }

    @Test void consentComesOnlyFromFinalPageOfOneInspection() {
        map.reset(7);
        map.accept(list(0,1));
        map.inspect(TARGET);
        var q = last();
        var header = Collections.nCopies(ProjectPage.DETAIL_SIZE, new Detail(Line.DESCRIPTION,"details",0));
        var tail = List.of(new Detail(Line.PRICE,"",5),new Detail(Line.STEP,TARGET.toString(),5));
        var token = UUID.randomUUID();
        assertThrows(IllegalArgumentException.class, () ->
                new ProjectPage(q.view(),5,7,q.sequence(),0,2,List.of(),Status.LEARN,header,token));
        map.accept(new ProjectPage(q.view(),5,7,q.sequence(),0,2,List.of(),Status.LEARN,header,ProjectQuery.NONE));
        assertFalse(map.canPay(TARGET));
        assertTrue(map.details().isEmpty());
        map.accept(new ProjectPage(q.view(),5,7,q.sequence(),1,2,List.of(),Status.PRINT,tail,token));
        assertFalse(map.canPay(TARGET));
        map.inspect(TARGET);
        var query = last();
        map.accept(new ProjectPage(query.view(),5,7,query.sequence(),0,2,List.of(),Status.LEARN,header,ProjectQuery.NONE));
        map.accept(new ProjectPage(query.view(),5,7,query.sequence(),1,2,List.of(),Status.LEARN,tail,token));
        assertTrue(map.canPay(TARGET));
        assertEquals(header.size()+tail.size(),map.details().size());
    }

    @Test void contradictoryProgressLinksAndMaterialsCannotBeUsed() {
        map.reset(7);
        var t = tile(0);
        var fake = new Tile(t.id(),t.title(),t.icon(),t.domain(),t.branch(),t.rank(),t.kind(),
                ProjectProgress.Status.COMPLETE,1,t.rewards(),List.of());
        replyList(List.of(fake));
        assertFalse(map.loaded());
        map.reset(8);
        var child = tile(1);
        var invalid = new Tile(child.id(),child.title(),child.icon(),child.domain(),child.branch(),
                child.rank(),child.kind(),child.state(),1,child.rewards(),
                List.of(new Link(0,NodeRequirement.Type.NODE,t.id(),-1,true,true)));
        replyList(List.of(t,invalid));
        assertFalse(map.loaded());
        map.reset(9);
        replyList(List.of(t));
        map.inspect(TARGET);
        reply(Status.LEARN,List.of(new Detail(Line.PRICE,"",5),new Detail(Line.STEP,t.id(),5),
                new Detail(Line.OPTION,"minecraft:paper",1)),UUID.randomUUID());
        assertFalse(map.canPay(TARGET));
        assertTrue(map.details().isEmpty());
    }

    @Test void compatiblePublicationKeepsOnlyGeometryAndPatchesAtomically() {
        var scope = UUID.randomUUID();
        map.reset(1,scope);
        var first = last();
        map.accept(list(0,1));
        quote();
        map.reset(2,scope);
        assertEquals(first.sequence(),last().baseSequence());
        assertTrue(map.loaded());
        assertTrue(map.details().isEmpty());
        assertFalse(map.canPay(TARGET));
        var original = map.tile(TARGET);
        var changed = new Tile(original.id(), original.title(), original.icon(), original.domain(),
                original.branch(), original.rank(), original.kind(), ProjectProgress.Status.PARTIAL,1,
                List.of(original.rewards().get(0),new Reward(UnlockKey.permission(TARGET),true,false,Optional.empty())),List.of());
        var q = last();
        map.accept(new ProjectPage(q.view(),5,2,q.sequence(),0,1,List.of(changed),Status.PATCH,List.of(),ProjectQuery.NONE));
        assertEquals(8,map.catalog().size());
        assertEquals(changed,map.owner(UnlockKey.permission(TARGET)).orElseThrow());
        map.reset(3,scope);
        assertEquals(q.sequence(),last().baseSequence());
        reply(Status.CURRENT,List.of(),ProjectQuery.NONE);
        assertEquals(changed,map.tile(TARGET));
        map.reset(4,UUID.randomUUID());
        assertTrue(map.catalog().isEmpty());
        assertEquals(0,last().baseSequence());
        reply(Status.CURRENT,List.of(),ProjectQuery.NONE);
        assertFalse(map.loaded());
        assertEquals("list_failed",map.status());
    }

    @Test void malformedPatchForcesFullReadAndDoesNotOverwritePriorTiles() {
        var scope = UUID.randomUUID();
        map.reset(1,scope);
        map.accept(list(0,1));
        var before = map.catalog();
        map.reset(2,scope);
        var q = last();
        map.accept(new ProjectPage(q.view(),5,2,q.sequence(),0,1,List.of(tile(2),tile(2)),Status.PATCH,List.of(),ProjectQuery.NONE));
        assertSame(before,map.catalog());
        assertEquals("list_failed",map.status());
        map.reset(2,scope);
        assertEquals(0,last().baseSequence());
    }

    @Test void progressDoesNotRebuildPlacementButMovingAnOwnerDoes() {
        ResearchSheetGeometry.clear();
        var t = tile(0);
        var entries = new LinkedHashMap<String,Tile>();
        entries.put(t.id(),t);
        var category = Domain.WEAPONS;
        var mode = TechTreeSheetLayout.Arrangement.BRANCHES;
        java.util.function.Supplier<TechTreeSheetLayout> render = () -> ResearchSheetGeometry.resolve(category, mode,
                Optional.empty(), List.of(), ResearchTreeGraph.EMPTY,true,entries.values(),
                () -> TechTreeSheetLayout.mixed(category,Optional.empty(),ResearchTreeGraph.EMPTY,mode,entries));
        var layout = render.get();
        entries.put(t.id(),new Tile(t.id(),t.title(),t.icon(),category,t.branch(),0,t.kind(),
                ProjectProgress.Status.UNAVAILABLE,1,t.rewards(),List.of()));
        assertSame(layout,render.get());
        entries.put(t.id(),new Tile(t.id(),t.title(),t.icon(),category,"example:moved",0,t.kind(),
                t.state(),1,t.rewards(),List.of()));
        assertNotSame(layout,render.get());
        ResearchSheetGeometry.clear();
    }

    @Test void progressExtendsOnlyTheIdleDeadlineAndNeverRetriesAPayment() {
        map.reset(7);
        for (int i=0;i<90;i++) map.tick();
        map.accept(list(0,2));
        for (int i=0;i<15;i++) map.tick();
        map.accept(list(1,2));
        assertEquals(1,sent.size());
        assertEquals(16,map.catalog().size());

        map.inspect(TARGET);
        var q = last();
        var descriptions = Collections.nCopies(ProjectPage.DETAIL_SIZE, new Detail(Line.DESCRIPTION,"abc",0));
        for (int i=0;i<95;i++) map.tick();
        map.accept(new ProjectPage(q.view(),5,7,q.sequence(),0,2,List.of(),Status.LEARN,descriptions,ProjectQuery.NONE));
        for (int i=0;i<90;i++) map.tick();
        var steps = List.of(new Detail(Line.PRICE,"",1),new Detail(Line.STEP,TARGET.toString(),1));
        map.accept(new ProjectPage(q.view(),5,7,q.sequence(),1,2,List.of(),Status.LEARN,steps,UUID.randomUUID()));
        assertTrue(map.canPay(TARGET));
        assertEquals(2,sent.size());
    }

    @Test void readDeadlineStillBoundsTricklingPagesAndForeignTraffic() {
        map.reset(7);
        for (int page=0;page<14;page++) {
            map.accept(list(page,20));
            for (int i=0;i<90;i++) map.tick();
        }
        assertEquals(2,sent.size());
        assertFalse(map.loaded());
        var stale = list(0,2);
        map.reset(8);
        for (int i=0;i<101;i++) { map.accept(stale); map.tick(); }
        assertEquals(4,sent.size());
    }

    @Test void aBusyReadWaitsThenRetriesTheSameTargetWithANewSequence() {
        map.reset(7);
        map.accept(list(0,1));
        map.inspect(TARGET);
        var original = last();
        reply(Status.BUSY,List.of(),ProjectQuery.NONE);
        for(int i=0;i<12;i++) map.tick();
        assertEquals(ProjectQuery.Action.INSPECT,last().action());
        assertEquals(original.node(),last().node());
        assertTrue(last().sequence()>original.sequence());
        assertFalse(map.canPay(TARGET));
    }

    @Test void pausedScreenCannotUseTheOfferButCanCorrelateAnOutstandingPurchase() {
        UUID scope = UUID.randomUUID();
        var selection = new ResearchSheetSelection();
        selection.choose(TARGET);
        map.reset(7,scope);
        map.accept(list(0,1));
        quote();
        map.suspend();
        assertFalse(map.canPay(TARGET));
        assertTrue(map.details().isEmpty());
        var reads=sent.size();
        map.inspect(TARGET);
        map.confirm(TARGET,selection.revision());
        assertEquals(reads,sent.size());
        map.reset(8,scope);
        reply(Status.CURRENT,List.of(),ProjectQuery.NONE);
        quote();
        map.confirm(TARGET,selection.revision());
        var purchase = last();
        map.suspend();
        selection.choose(id(1));
        reply(Status.LEARN_DONE,List.of(new Detail(Line.PAID,TARGET.toString(),5),
                new Detail(Line.GRANTS,"",2)),ProjectQuery.NONE);
        assertSame(purchase,last());
        var receipt=map.takeReceipt();
        assertEquals(TARGET,receipt.target());
        assertFalse(receipt.belongsTo(selection));
        selection.choose(TARGET);
        assertFalse(receipt.belongsTo(selection));
        assertTrue(receipt.refresh());
        assertNull(map.takeReceipt());
        map.reset(9,UUID.randomUUID());
        assertTrue(map.catalog().isEmpty());
        assertEquals(0,last().baseSequence());
    }

    @Test void receiptStillRequiresInspectionIfListFinishesBeforeScreenTicks() {
        var selection = new ResearchSheetSelection();
        selection.choose(TARGET);
        map.reset(7);
        map.accept(list(0,1));
        quote();
        map.confirm(TARGET,selection.revision());
        reply(Status.LEARN_DONE,List.of(new Detail(Line.PAID,TARGET.toString(),5),
                new Detail(Line.GRANTS,"",2)),ProjectQuery.NONE);
        reply(Status.CURRENT,List.of(),ProjectQuery.NONE);
        assertFalse(map.waiting());
        var receipt=map.takeReceipt();
        assertTrue(receipt.refresh());
        assertTrue(receipt.belongsTo(selection));
    }

    @Test void onlyUpcomingAnnouncementsWithMatchingDisclosurePermitTheDrawing() {
        var journal = com.gamergaming.taczweaponblueprints.journal.BlueprintJournalSnapshot.EMPTY;
        var scope=UUID.randomUUID();
        ClientResearchState.clear();
        try {
            ClientResearchState.acceptJournal(7,journal,true);
            map.reset(7,scope);
            map.accept(list(0,1));
            assertFalse(ResearchMapPublication.announced());
            ResearchMapPublication.receive(new ProjectPage(scope,-1,8,1,0,1,List.of(),Status.TYPED,List.of(),ProjectQuery.NONE));
            assertTrue(ResearchMapPublication.retainsDrawing(map));
            assertFalse(ResearchMapPublication.enabled());
            ClientResearchState.acceptJournal(8,journal,true);
            assertTrue(ResearchMapPublication.enabled());
            map.reset(8,scope);
            ResearchMapPublication.receive(new ProjectPage(UUID.randomUUID(),-1,9,1,0,1,List.of(),Status.TYPED,List.of(),ProjectQuery.NONE));
            assertFalse(ResearchMapPublication.retainsDrawing(map));
            ClientResearchState.acceptJournal(10,journal,true);
            assertFalse(ResearchMapPublication.announced());
            ResearchMapPublication.receive(new ProjectPage(ProjectQuery.NONE,-1,10,1,0,1,List.of(),Status.CLASSIC,List.of(),ProjectQuery.NONE));
            assertTrue(ResearchMapPublication.announced());
            assertFalse(ResearchMapPublication.enabled());
        } finally { ClientResearchState.clear(); }
    }

    private static Tile linked(int i, List<Link> links) {
        var source=tile(i);
        return new Tile(source.id(),source.title(),source.icon(),source.domain(),source.branch(),i,
                source.kind(),source.state(),1,source.rewards(),links);
    }

    @Test void indirectCycleEvenThroughAnOptionalLinkRejectsEntireList() {
        map.reset(7);
        var back=new Link(0,NodeRequirement.Type.NODE,id(1).toString(),-1,false,false);
        replyList(List.of(linked(0,List.of(back)),tile(1),tile(2)));
        assertEquals("list_failed",map.status());
        assertTrue(map.catalog().isEmpty());
    }

    @Test void aQuoteCannotIncludeADisconnectedBranchOrAnUnpairedOrForeignDiscount() {
        map.reset(7);
        map.accept(list(0,1));
        var fragments=new Detail(Line.FRAGMENTS,TARGET.toString(),3);
        var saving=new Detail(Line.SAVING,"",1);
        for (var extra : List.of(
                List.of(new Detail(Line.CHOICE,id(1).toString(),0)),
                List.of(new Detail(Line.STEP,id(1).toString(),0)),
                List.of(new Detail(Line.FRAGMENTS,id(2).toString(),1),saving),
                List.of(fragments),List.of(fragments,saving,fragments,saving),
                List.of(fragments,new Detail(Line.SAVING,"",0)))) {
            map.inspect(TARGET);
            var lines = new ArrayList<>(List.of(new Detail(Line.PRICE,"",2),new Detail(Line.STEP,TARGET.toString(),2)));
            lines.addAll(extra);
            reply(Status.LEARN,lines,UUID.randomUUID());
            assertFalse(map.canPay(TARGET),extra.toString());
            assertTrue(map.details().isEmpty());
        }
        map.inspect(TARGET);
        reply(Status.LEARN,List.of(new Detail(Line.PRICE,"",2),new Detail(Line.STEP,TARGET.toString(),2),
                fragments,saving),UUID.randomUUID());
        assertTrue(map.canPay(TARGET));
    }

    @Test void aKnownSupportCanCarryAChoiceWithoutBeingCharged() {
        map.reset(7);
        var mid=tile(1);
        var support=new Tile(mid.id(),mid.title(),mid.icon(),mid.domain(),mid.branch(),1,mid.kind(),
                ProjectProgress.Status.COMPLETE,1,mid.rewards().stream()
                        .map(r -> new Reward(r.key(),true,false,Optional.empty())).toList(),mid.links());
        var child=linked(2,List.of(new Link(0,NodeRequirement.Type.NODE,mid.id(),-1,true,true)));
        replyList(List.of(tile(0),support,child));
        map.inspect(id(2));
        reply(Status.LEARN,List.of(new Detail(Line.PRICE,"",5),new Detail(Line.STEP,TARGET.toString(),3),
                new Detail(Line.STEP,child.id(),2),new Detail(Line.CHOICE,mid.id(),0),
                new Detail(Line.CHOICE,child.id(),0)),UUID.randomUUID());
        assertTrue(map.canPay(id(2)));
    }

    @Test void journalResolvesTheOwnerWithoutInspectingOrPaying() {
        var journal = new ResearchMapSession(-1,sent::add);
        journal.reset(8);
        var query = last();
        journal.accept(new ProjectPage(query.view(),-1,8,query.sequence(),0,1,List.of(tile(0)),
                Status.LIST,List.of(),ProjectQuery.NONE));
        assertEquals(tile(0),journal.owner(UnlockKey.blueprint(TARGET)).orElseThrow());
        journal.inspect(TARGET);
        journal.confirm(TARGET,1);
        assertFalse(journal.canPay(TARGET));
        assertFalse(journal.selected(TARGET));
        assertEquals(List.of(query),sent);
    }

    @Test void terminalRefreshFailureKeepsOnlyTheDrawingUntilAFullListSucceeds() {
        var scope = UUID.randomUUID();
        map.reset(7,scope);
        map.accept(list(0,1));
        quote();
        map.reset(7,scope);
        for (int i = 0; i < 310; i++) map.tick();
        assertTrue(map.listFailed());
        assertTrue(map.loaded());
        assertFalse(map.waiting());
        int attempts = sent.size();
        map.inspect(TARGET);
        map.confirm(TARGET,0);
        assertEquals(attempts,sent.size());
        assertFalse(map.canPay(TARGET));
        map.reset(7,scope);
        assertEquals(ProjectQuery.Action.LIST,last().action());
        assertEquals(0,last().baseSequence());
        map.accept(list(0,1));
        assertFalse(map.listFailed());
        quote();
        assertTrue(sent.stream().noneMatch(q -> q.action() == ProjectQuery.Action.CONFIRM));
    }
}
