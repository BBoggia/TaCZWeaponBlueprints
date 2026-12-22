package com.gamergaming.taczweaponblueprints.research.designer;

import static org.junit.jupiter.api.Assertions.*;
import static com.gamergaming.taczweaponblueprints.research.designer.ResearchDesignerContractTest.named;
import com.gamergaming.taczweaponblueprints.research.designer.io.DesignerWorldHistory;
import com.gamergaming.taczweaponblueprints.research.designer.server.DesignerWorldTree;
import com.gamergaming.taczweaponblueprints.research.designer.DesignerApply.*;
import java.nio.file.*;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import io.netty.buffer.Unpooled;
import net.minecraft.network.FriendlyByteBuf;

class DesignerWorldTreeTest {
    @TempDir Path root;

    @Test void compareOnlyAuthoredChanges() {
        var capture=ResearchDesignerCaptureTest.fixture(named("single"));
        var first=ResearchDesignerConversion.createCustom(capture,"sample","One").project();
        var second=ResearchDesignerConversion.createCustom(capture,"sample","Two").project();
        assertEquals("",DesignerChanges.describe(first,second));
        var node=second.draft().nodes().get(0);
        var cost=new com.google.gson.JsonObject();
        cost.addProperty("points",123);
        var edited=DesignerResearchProperties.change(second,node.id(),DesignerResearchProperties.Field.COST,Optional.of(cost)).result();
        assertEquals("\nBlueprint costs changed • 1",DesignerChanges.describe(first,edited));
        assertEquals("",DesignerChanges.describe(first,second));
    }

    @Test void ignoreRevisionCountersButKeepSettings() {
        var before=com.google.gson.JsonParser.parseString("{'effective':{'a':[{'revision':2,'cost':5}]}}").getAsJsonObject();
        var after=before.deepCopy();
        var entry=after.getAsJsonObject("effective").getAsJsonArray("a").get(0).getAsJsonObject();
        entry.addProperty("revision",10);
        assertEquals(ResearchDesignerCapture.comparableSettings(before),ResearchDesignerCapture.comparableSettings(after));
        entry.addProperty("cost",6);
        assertNotEquals(ResearchDesignerCapture.comparableSettings(before),ResearchDesignerCapture.comparableSettings(after));
        assertTrue(entry.has("revision"));
    }

    @Test void brokenPointerCanOnlyBeResetAgainstReviewedValue() throws Exception {
        var store=new DesignerWorldHistory(root);
        var file=root.resolve("taczweaponblueprints/designer/active");
        Files.writeString(file,"broken");
        var previous=store.head();
        assertThrows(java.io.IOException.class,()->store.read(previous));
        Files.writeString(file,"other");
        assertThrows(java.io.IOException.class,()->store.activate(previous,DesignerWorldHistory.BASE));
        store.activate(store.head(),DesignerWorldHistory.BASE);
        assertEquals(DesignerWorldHistory.BASE,store.head());
    }

    @Test void sourceHintStaysOutsideTheSharedProject() throws Exception {
        var capture=ResearchDesignerCaptureTest.fixture(named("single"));
        var project=ResearchDesignerConversion.createCustom(capture,"sample","One").project();
        var store=new com.gamergaming.taczweaponblueprints.research.designer.io.ResearchDesignerCaptureStore(root);
        var origin=project.json().getAsJsonObject("origin");
        assertEquals("",store.source(origin));
        store.save(capture,"a".repeat(64));
        assertEquals("a".repeat(64),store.source(origin));
        assertFalse(project.json().toString().contains("a".repeat(64)));
    }

    @Test void uploadRequiresSequentialChunksAndRoundTrips() {
        var id=UUID.randomUUID();
        byte[] value=new byte[DesignerApply.CHUNK+7];
        new Random(34).nextBytes(value);
        var first=new Request(id,Action.UPLOAD,0,value.length,Arrays.copyOf(value,DesignerApply.CHUNK));
        var last=new Request(id,Action.UPLOAD,DesignerApply.CHUNK,value.length,Arrays.copyOfRange(value,DesignerApply.CHUNK,value.length));
        var upload=new Upload(first);
        assertThrows(IllegalArgumentException.class,()->upload.accept(last));
        var b=new FriendlyByteBuf(Unpooled.buffer());
        try {
            first.write(b);
            assertNull(upload.accept(new Request(b)));
            assertThrows(IllegalArgumentException.class,()->upload.accept(first));
            assertArrayEquals(value,upload.accept(last));
            var reply=new Reply(id,Status.REVIEW,UUID.randomUUID(),"Review");
            reply.write(b);
            assertEquals(reply,new Reply(b));
        } finally {b.release();}
        assertThrows(IllegalArgumentException.class,()->new Request(id,Action.UPLOAD,0,DesignerJson.PROJECT_BYTES+1,first.data()));
    }

    @Test void reviewLeavesOriginalIntactAndHistorySurvivesRestart() throws Exception {
        var capture=ResearchDesignerCaptureTest.fixture(named("single"));
        var context=new DesignerCapturedContext(capture);
        var project=ResearchDesignerConversion.createCustom(capture,"custom_research","World tree").project();
        var result=ResearchDesignerCompiler.compile(project,context.catalog(),Optional.of(capture));
        assertTrue(result.candidate().isPresent(),result.diagnostics().toString());
        var original=context.source();
        var resources=DesignerWorldTree.prepare(result.candidate().orElseThrow(),context.profile());
        var applied=DesignerWorldTree.merge(original,resources);
        assertEquals(Optional.of(DesignerWorldTree.TREE),applied.profiles().get(context.profile()).techTree());
        assertFalse(original.techTrees().containsKey(DesignerWorldTree.TREE));
        assertFalse(applied.profiles().containsKey(result.candidate().get().profile()));
        assertTrue(applied.rules().values().stream().allMatch(rule->rule.profile().equals(context.profile())));
        var store=new DesignerWorldHistory(root);
        var initial=store.head();
        var first=store.stage(new DesignerWorldHistory.Version(initial,"One",resources));
        assertEquals(initial,store.head());
        store.activate(initial,first);
        var second=store.stage(new DesignerWorldHistory.Version(first,"Two",resources,"Projects removed • 1"));
        assertThrows(java.io.IOException.class,()->store.activate(initial,second));
        store.activate(first,second);
        var reopened=new DesignerWorldHistory(root);
        assertEquals(second,reopened.head());
        assertEquals("Projects removed • 1",reopened.read(second).restoreChanges());
        reopened.activate(second,reopened.read(second).previous());
        assertEquals(first,reopened.head());
        assertEquals(resources,reopened.read(first).resources());
        reopened.activate(first,reopened.read(first).previous());
        assertEquals(DesignerWorldHistory.BASE,reopened.head());
        Files.writeString(root.resolve("taczweaponblueprints/designer/"+first+".json"),"broken");
        assertThrows(java.io.IOException.class,()->store.activate(initial,first));
        assertEquals(initial,store.head());
    }
}
