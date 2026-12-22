package com.gamergaming.taczweaponblueprints.network;

import com.gamergaming.taczweaponblueprints.research.designer.ResearchDesignerCapture;
import java.util.*;
import com.gamergaming.taczweaponblueprints.network.ProjectPage.*;
import com.gamergaming.taczweaponblueprints.research.catalog.*;
import com.gamergaming.taczweaponblueprints.progression.project.ProjectProgress;
import com.gamergaming.taczweaponblueprints.research.tree.ResearchTechTreeContract.Domain;
import static org.junit.jupiter.api.Assertions.*;
import org.junit.jupiter.api.*;
import com.gamergaming.taczweaponblueprints.resource.research.ResearchCatalogTest;
import com.gamergaming.taczweaponblueprints.research.catalog.ResolvedResearchCatalog;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import io.netty.buffer.Unpooled;

class ProjectExchangeTest {
    static ResolvedResearchCatalog graph;
    @BeforeAll static void load() throws Exception {
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
        graph = ResearchCatalogTest.fixture(files -> {},true).active().orElseThrow();
    }

    @Test void privateMemberSuppressesGroupIncludingItsTitleAndTotal() {
        var group = graph.nodes().values().stream().filter(n -> n.grants().size()==3).findFirst().orElseThrow();
        var publicIds = new HashSet<ResourceLocation>();
        for (var reward : group.grants()) {
            assertFalse(ProjectExchange.visible(group,publicIds));
            publicIds.add(reward.id());
        }
        assertTrue(ProjectExchange.visible(group,publicIds));
    }

    @Test void selectionAndConfirmationCarryNoGrantListsOrPrices() {
        for (var action : ProjectQuery.Action.values()) {
            var q = new ProjectQuery(UUID.randomUUID(),5,17,1,action,
                    action==ProjectQuery.Action.LIST ? "" : "example:member",
                    action==ProjectQuery.Action.CONFIRM ? UUID.randomUUID() : ProjectQuery.NONE);
            var buffer = new FriendlyByteBuf(Unpooled.buffer());
            try {
                q.toBytes(buffer);
                assertEquals(q,new ProjectQuery(buffer));
                assertEquals(0,buffer.readableBytes());
            } finally { buffer.release(); }
        }
    }

    @Test void rejectBadSelectionOrUnauthorizedConfirmationShape() {
        for (var invalid : List.of("","a:", "Bad", "a:"+"a".repeat(256)))
            assertThrows(IllegalArgumentException.class,() -> new ProjectQuery(UUID.randomUUID(),1,1,1,
                    ProjectQuery.Action.INSPECT,invalid,ProjectQuery.NONE));
        assertThrows(IllegalArgumentException.class,() -> new ProjectQuery(UUID.randomUUID(),1,1,1,
                ProjectQuery.Action.CONFIRM,"example:member",ProjectQuery.NONE));
    }

    private static Tile largeTile(int index) {
        var rewards = new ArrayList<Reward>();
        var links = new ArrayList<Link>();
        for (int i=0; i<64; i++) {
            String name = "test:" + "x".repeat(245) + String.format(Locale.ROOT,"%03d%03d",index,i);
            var id = ResourceLocation.tryParse(name);
            rewards.add(new Reward(UnlockKey.permission(id),false,false,Optional.of(id)));
            links.add(new Link(i,NodeRequirement.Type.PERMISSION,name,i,true,false));
        }
        String id = "test:" + "x".repeat(248) + String.format(Locale.ROOT,"%03d",index);
        return new Tile(id,"界".repeat(128),id,Domain.WEAPONS,id,1_000_000,Kind.PROJECT,
                ProjectProgress.Status.AVAILABLE,3,rewards,links);
    }

    @Test void fullPageRoundTripsAndRejectsExcessCounts() {
        var b = new FriendlyByteBuf(Unpooled.buffer());
        try {
            b.writeVarInt(ProjectPage.VERSION).writeUUID(UUID.randomUUID()).writeVarInt(4).writeLong(1);
            b.writeVarInt(1).writeVarInt(0).writeVarInt(1).writeVarInt(9);
            assertThrows(IllegalArgumentException.class,()->new ProjectPage(b));
            b.clear();
            b.writeVarInt(ProjectPage.VERSION+1);
            assertThrows(IllegalArgumentException.class,()->new ProjectPage(b));
            b.clear();
            b.writeZero(BlueprintSyncLimits.MAX_CHUNK_BYTES+1);
            assertThrows(IllegalArgumentException.class,()->new ProjectPage(b));
        } finally { b.release(); }
    }

    @Test void largestProjectListAndInspectorFitTheWireBudget() {
        var view = UUID.randomUUID();
        var tiles = java.util.stream.IntStream.range(0,8).mapToObj(ProjectExchangeTest::largeTile).toList();
        var list = new ProjectPage(view, 4, 1, 1, 511, 512,tiles,Status.LIST,List.of(),ProjectQuery.NONE);
        var longText = new Detail(Line.DESCRIPTION,"界".repeat(320),0);
        var inspector = new ProjectPage(view,4,1,2,0,1,List.of(),Status.LEARN,
                Collections.nCopies(256,longText),UUID.randomUUID());
        for (var page : List.of(list, inspector)) {
            var buf = new FriendlyByteBuf(Unpooled.buffer());
            try {
                page.toBytes(buf);
                System.out.println("Research page bytes " + page.status() + " " + buf.readableBytes());
                assertTrue(buf.readableBytes() < BlueprintSyncLimits.MAX_CHUNK_BYTES);
                assertEquals(page, new ProjectPage(buf));
                assertFalse(buf.isReadable());
            } finally { buf.release(); }
        }
        assertThrows(IllegalArgumentException.class, () -> new ProjectPage(view,4,1,1,0,513,
                tiles,Status.LIST,List.of(),ProjectQuery.NONE));
        assertThrows(IllegalArgumentException.class, () -> new ProjectPage(view,4,1,1,0,1,
                List.of(),Status.LEARN,Collections.nCopies(257,longText),UUID.randomUUID()));
        assertThrows(IllegalArgumentException.class, () -> new ProjectPage(view,4,1,1,0,2,
                List.of(),Status.LEARN,Collections.nCopies(256,longText),UUID.randomUUID()));
        assertThrows(IllegalArgumentException.class, () -> new ProjectQuery(view,-1,1,1,
                ProjectQuery.Action.CONFIRM,"example:tools",UUID.randomUUID()));
    }

    @Test void projectCompatibilityAndCaptureCeilings() {
        assertEquals("neoforge-12", NetworkHandler.PROTOCOL_VERSION);
        assertEquals(6, com.gamergaming.taczweaponblueprints.capabilities.PlayerProgressionLimits.DATA_VERSION);
        assertEquals(900_000, BlueprintSyncLimits.MAX_CHUNK_BYTES);
        assertEquals(16, BlueprintSyncLimits.MAX_CHUNKS_PER_SNAPSHOT);
        assertEquals(32 * 1024 * 1024, ResearchDesignerCapture.MAX_BYTES);
        var oversized = new byte[ResearchDesignerCapture.MAX_BYTES + 1];
        var error = assertThrows(IllegalArgumentException.class, () -> ResearchDesignerCapture.open(oversized));
        assertTrue(error.getMessage().contains("byte limit"));
    }

    @Test void deltaRequestsAreBoundToAnEarlierListInTheSameMenu() {
        var view = UUID.randomUUID();
        var query = new ProjectQuery(view,3,21,6,ProjectQuery.Action.LIST,"",ProjectQuery.NONE,4);
        var buffer = new FriendlyByteBuf(Unpooled.buffer());
        try {
            query.toBytes(buffer);
            assertEquals(query,new ProjectQuery(buffer));
            assertEquals(0,buffer.readableBytes());
        } finally { buffer.release(); }
        for (int bad : List.of(-1,6,7)) assertThrows(IllegalArgumentException.class,() ->
                new ProjectQuery(view,3,21,6,ProjectQuery.Action.LIST,"",ProjectQuery.NONE,bad));
        assertThrows(IllegalArgumentException.class,() ->
                new ProjectQuery(view,-1,21,6,ProjectQuery.Action.LIST,"",ProjectQuery.NONE,1));
        assertThrows(IllegalArgumentException.class,() ->
                new ProjectQuery(view,3,21,6,ProjectQuery.Action.INSPECT,"example:a",ProjectQuery.NONE,1));
    }

    @Test void busyInspectionDoesNotSendTheDescriptionOrAnOffer() {
        var query = new ProjectQuery(UUID.randomUUID(), 5, 17, 2,
                ProjectQuery.Action.INSPECT, "example:member", ProjectQuery.NONE);
        var sent = new ArrayList<ProjectPage>();
        var description = List.of(new Detail(Line.DESCRIPTION, "Two sidearms", 0));
        ProjectExchange.details(sent::add, query, Status.BUSY, description, ProjectQuery.NONE);
        assertEquals(1, sent.size());
        assertEquals(Status.BUSY, sent.get(0).status());
        assertTrue(sent.get(0).details().isEmpty());
        assertEquals(ProjectQuery.NONE, sent.get(0).token());
        ProjectExchange.details(sent::add, query, Status.TIER, description, ProjectQuery.NONE);
        assertEquals(description, sent.get(1).details());
    }

    @Test void quoteCarriesDocumentActionBalanceCoverageAndCreditOnlyWhereAllowed() {
        var lines = List.of(new Detail(Line.PRICE,"LEARN",6,9,false),
                new Detail(Line.STEP,"test:project",6,-1,true),
                new Detail(Line.MATERIAL,"minecraft:iron_ingot",2,1,false),
                new Detail(Line.OPTION,"minecraft:gold_ingot",2));
        var page = new ProjectPage(UUID.randomUUID(),4,1,2,0,1,List.of(),Status.PAYMENT,lines,ProjectQuery.NONE);
        var b = new FriendlyByteBuf(Unpooled.buffer());
        try {
            page.toBytes(b);
            assertEquals(page,new ProjectPage(b));
            assertEquals(0,b.readableBytes());
        } finally { b.release(); }
        assertThrows(IllegalArgumentException.class,() -> new Detail(Line.MATERIAL,"test:item",1,2,false));
        assertThrows(IllegalArgumentException.class,() -> new Detail(Line.OPTION,"test:item",1,1,false));
        assertThrows(IllegalArgumentException.class,() -> new Detail(Line.PRICE,"COPY",1,3,true));
        assertThrows(IllegalArgumentException.class,() -> new Detail(Line.PRICE,"INVALID",1,3,false));
    }

    @Test void journalCanOnlyReadTheList() {
        for (var action : List.of(ProjectQuery.Action.INSPECT,ProjectQuery.Action.CONFIRM))
            assertThrows(IllegalArgumentException.class,() -> new ProjectQuery(UUID.randomUUID(),-1,3,1,
                    action,"example:item",action==ProjectQuery.Action.CONFIRM ? UUID.randomUUID() : ProjectQuery.NONE));
    }

    @Test void disclosedOutputKeepsItsPermissionAndCannotMasqueradeAsMelee() {
        var id = ResourceLocation.tryParse("example:license");
        var item = Optional.of(ResourceLocation.tryParse("minecraft:compass"));
        var reward = new Reward(UnlockKey.permission(id),false,false,new Display(OutputKind.ITEM,item));
        var buffer = new FriendlyByteBuf(Unpooled.buffer());
        try {
            reward.write(buffer);
            assertEquals(reward,new Reward(buffer));
            assertEquals(0,buffer.readableBytes());
            buffer.clear();
            buffer.writeEnum(UnlockKey.Type.PERMISSION).writeUtf(id.toString())
                    .writeBoolean(false).writeBoolean(false).writeByte(255);
            assertThrows(IllegalArgumentException.class,() -> new Reward(buffer));
        } finally { buffer.release(); }
        assertThrows(IllegalArgumentException.class,() -> new Display(OutputKind.NONE,item));
        assertThrows(IllegalArgumentException.class,() -> new Reward(UnlockKey.blueprint(id),false,false,new Display(OutputKind.ITEM,item)));
    }
}
