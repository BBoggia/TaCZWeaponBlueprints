package com.gamergaming.taczweaponblueprints.client;

import static org.junit.jupiter.api.Assertions.*;
import java.util.List;
import com.gamergaming.taczweaponblueprints.client.ResearchSheetReview.Offer;
import com.gamergaming.taczweaponblueprints.network.ProjectPage.Detail;
import com.gamergaming.taczweaponblueprints.network.ProjectPage.Line;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;

class ResearchSheetReviewTest {
    private static final ResourceLocation TARGET = ResourceLocation.tryParse("test:target");

    @Test void oneStepCanProceedButAnUnreviewedPathCannot() {
        var state = new ResearchSheetReview();
        assertFalse(state.canConfirm(null));
        assertTrue(state.canConfirm(new Offer(TARGET,1,"single",1)));
        var path = new Offer(TARGET,1,"path",3);
        assertFalse(state.canConfirm(path));
        state.inspect(path);
        state.toggle(1);
        state.toggle(3);
        assertTrue(state.expanded(1));
        assertFalse(state.expanded(3));
        assertTrue(state.canConfirm(new Offer(TARGET,1,"path",3)));
        assertFalse(state.invalidateIfChanged(path));
        state.reset();
        assertFalse(state.expanded(1));
        assertFalse(state.canConfirm(path));
    }

    @Test void changedOffersEvenWhenShortenedToOneStepNeedAnotherDeliberateReview() {
        var path = new Offer(TARGET,1,"before",3);
        for (var changed : List.of(new Offer(TARGET,2,"before",3),new Offer(TARGET,1,"after",3),
                new Offer(TARGET,1,"before",1),new Offer(ResourceLocation.tryParse("test:else"),1,"before",3))) {
            var state = new ResearchSheetReview();
            state.inspect(path);
            assertFalse(state.canConfirm(changed));
            assertTrue(state.invalidateIfChanged(changed));
            assertTrue(state.changed());
            assertFalse(state.canConfirm(changed));
            state.inspect(changed);
            assertTrue(state.canConfirm(changed));
            assertTrue(state.invalidateIfChanged(null));
            assertFalse(state.canConfirm(new Offer(TARGET,1,"single",1)));
        }
    }

    @Test void mergeOnlyIdenticalPredicatesAndCountEachServerAllocationOnce() {
        var quote = ResearchSheetQuote.read(List.of(
                new Detail(Line.PRICE,"LEARN",7,3,false),
                new Detail(Line.STEP,"test:first",3,-1,true),
                new Detail(Line.MATERIAL,"test:iron",4,3,false),new Detail(Line.OPTION,"test:tin",4),
                new Detail(Line.MATERIAL,"#test:iron",3,0,false),
                new Detail(Line.FRAGMENTS,"test:first",1),new Detail(Line.SAVING,"",2),
                new Detail(Line.STEP,"test:second",4),
                new Detail(Line.MATERIAL,"test:tin",1,1,false),new Detail(Line.OPTION,"test:iron",1),
                new Detail(Line.MATERIAL,"test:iron",3,2,false),
                new Detail(Line.CHOICE,"test:second",0)));
        assertTrue(quote.shortOnResources());
        assertEquals(3,quote.price().available());
        assertEquals(List.of("test:first","test:second"),quote.steps().stream().map(s -> s.owner().text()).toList());
        assertTrue(quote.steps().get(0).owner().partialCredit());
        assertEquals(2,quote.steps().get(0).discounts().size());
        assertTrue(quote.steps().get(1).discounts().isEmpty());
        assertEquals(3,quote.totals().size());
        assertEquals(new ResearchSheetQuote.Material(List.of("test:iron","test:tin"),5,4),quote.totals().get(0));
        assertEquals("#test:iron",quote.totals().get(1).alternatives().get(0));
        assertEquals(3,quote.totals().get(2).need());
    }

    @Test void unknownAllocationRemainsUnknownEvenWithAnotherCoveredStep() {
        var quote = ResearchSheetQuote.read(List.of(new Detail(Line.PRICE,"LEARN",0,0,false),
                new Detail(Line.STEP,"test:first",0),new Detail(Line.MATERIAL,"test:a",4),
                new Detail(Line.STEP,"test:second",0),new Detail(Line.MATERIAL,"test:a",2,2,false)));
        assertFalse(quote.shortOnResources());
        assertEquals(-1,quote.totals().get(0).have());
        assertEquals(6,quote.totals().get(0).need());
    }

    @Test void shortAndNarrowWindowsUseAnOverlayAndDockingLeavesRoomToBrowse() {
        for (int width : List.of(320,370,427,439,440,494,570,780,1024))
            for (int height : List.of(240,259,260,320,480)) {
                var panel = TechTreeToolbar.panel(width,height);
                assertEquals(width<440 || height<260,panel.modal());
                assertEquals(width,panel.sheetWidth(width)+(panel.modal()?0:panel.width()));
                assertTrue(panel.x()>=0 && panel.x()+panel.width()<=width);
                assertTrue(panel.bottom()<=height && panel.bottom()-panel.y()>=220);
                assertTrue(panel.sheetWidth(width)>=250 && panel.width()>=190);
            }
    }
}
