package com.gamergaming.taczweaponblueprints.client;

import com.gamergaming.taczweaponblueprints.client.ResearchSheetSearch.*;
import com.gamergaming.taczweaponblueprints.research.catalog.UnlockKey;
import java.util.List;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class ResearchSheetSearchTest {
    private static ResourceLocation id(String path) { return ResourceLocation.tryParse("test:"+path); }
    private static final UnlockKey GUN = UnlockKey.blueprint(id("p320"));
    private static final Entry PROJECT = new Entry(id("service"),
            new Term("Service Pistols",null,"test:service","Weapons"),
            List.of(new Term("P320",GUN,"test:p320"),new Term("P320 Compact",UnlockKey.blueprint(id("compact")))),
            true,false);
    private static Entry named(String path, String name) {
        return new Entry(id(path),new Term(name,null),List.of(),false,false);
    }

    @Test void ranksAcrossOwnersAndKeepsOnlyTheBestReward() {
        var index = new ResearchSheetSearch(List.of(named("partial","Old P320"),PROJECT,named("prefix","P320 kit")));
        var hits = index.find("  p320 ",Filter.ALL);
        assertEquals(List.of(id("service"),id("prefix"),id("partial")),hits.stream().map(Hit::id).toList());
        assertEquals("P320 — Service Pistols",hits.get(0).label());
        assertEquals(GUN,hits.get(0).reward());
        assertEquals(GUN,index.find("TEST:p320",Filter.ALL).get(0).reward());
        assertNull(index.find("Weapons",Filter.ALL).get(0).reward());
        assertEquals(id("service"),index.find("test:service",Filter.ALL).get(0).id());
        assertTrue(index.find("",Filter.ALL).isEmpty());
        assertTrue(index.find("test:concealed",Filter.ALL).isEmpty());
    }

    @Test void filtersAreScopedToTheCurrentDisclosure() {
        var key = UnlockKey.permission(id("cut"));
        var blade = new Entry(id("tools"),new Term("Tools",null),
                List.of(new Term("Épée",key,"test:cut","pack:blade")),false,true);
        var index = new ResearchSheetSearch(List.of(PROJECT,blade));
        for (String query : List.of("épée","pack:blade","TEST:CUT")) {
            assertEquals(key,index.find(query,Filter.MELEE).get(0).reward());
            assertTrue(index.find(query,Filter.PARTIAL).isEmpty());
        }
        assertEquals(1,index.find("",Filter.PARTIAL).size());
        var replacement = new ResearchSheetSearch(List.of(named("basic","Basic")));
        assertTrue(index.losesDisclosure(replacement));
        assertFalse(index.losesDisclosure(index));
        assertEquals(List.of(Filter.ALL),replacement.filters);
        assertTrue(replacement.find("épée",Filter.ALL).isEmpty());
    }
}
