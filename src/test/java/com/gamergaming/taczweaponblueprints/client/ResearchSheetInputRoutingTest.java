package com.gamergaming.taczweaponblueprints.client;

import static org.junit.jupiter.api.Assertions.*;
import java.lang.reflect.Field;
import java.util.List;
import com.gamergaming.taczweaponblueprints.research.tree.ResearchTechTreeContract.Domain;
import com.gamergaming.taczweaponblueprints.research.tree.ResearchTreeGraph;
import com.gamergaming.taczweaponblueprints.resource.research.JournalVisibility;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.util.FormattedCharSequence;

class ResearchSheetInputRoutingTest {
    /** Exercise real screen dispatch without constructing a registry-backed menu or Minecraft window. */
    private TechTreeSheetScreen screen(ResearchTreeInspectorBody body) throws Exception {
        Field unsafeField=sun.misc.Unsafe.class.getDeclaredField("theUnsafe"); unsafeField.setAccessible(true);
        var unsafe=(sun.misc.Unsafe)unsafeField.get(null);
        var screen=(TechTreeSheetScreen)unsafe.allocateInstance(TechTreeSheetScreen.class);
        set(screen,"inspectorBody",body); set(screen,"confirmation",new ResearchPurchaseConfirmation());
        var camera = new ResearchSheetCamera();
        camera.configure(0,40,200,160,1400,910);
        set(screen,"camera",camera);
        set(screen,"gesture",new ResearchTreeGestureTracker());
        return screen;
    }
    private static ResearchSheetCamera camera(TechTreeSheetScreen screen) throws Exception {
        var field = TechTreeSheetScreen.class.getDeclaredField("camera");
        field.setAccessible(true);
        return (ResearchSheetCamera)field.get(screen);
    }
    private static void set(Object target,String name,Object value) throws Exception {
        var field=target.getClass().getDeclaredField(name); field.setAccessible(true); field.set(target,value);
    }
    private ResearchTreeInspectorBody body() {
        var body=new ResearchTreeInspectorBody(font(),ignored->{},ignored->{},ignored->{});
        return body;
    }
    private Font font() {
        return new Font(ignored->null,false) {
            @Override public int width(FormattedText text) { return 6; }
            @Override public List<FormattedCharSequence> split(FormattedText text,int width) { return List.of(FormattedCharSequence.EMPTY); }
        };
    }
    @Test void inspectorWheelKeyboardAndScrollbarStayInsideTheInspector() throws Exception {
        var body=body(); body.bounds(new ResearchTreeScreenLayout.Rect(200,34,132,26));
        body.content(java.util.Collections.nCopies(20,ResearchTreeInspectorRow.text(
                ResearchTreeInspectorRow.Kind.EXPLANATION,Component.literal("requirement"),1)),0);
        var screen=screen(body);
        var view = camera(screen).snapshot();
        assertTrue(screen.mouseScrolled(220,40,0,-1)); assertTrue(body.scroll()>0);
        assertEquals(view, camera(screen).snapshot(), "inspector wheel must not pan or zoom the tree");
        body.setFocused(true); assertTrue(screen.keyPressed(269,0,0));
        assertEquals(body.maximumScroll(),body.scroll());
        body.onClick(330,40); assertTrue(body.draggingScrollbar()); screen.setDragging(true);
        assertTrue(screen.mouseReleased(330,40,0));
        assertFalse(body.draggingScrollbar()); assertFalse(screen.isDragging());
    }

    @Test void replacingToolbarDuringClickPreservesFocusChosenByCallback() throws Exception {
        var screen = screen(body());
        var children = new java.util.ArrayList<GuiEventListener>();
        var field = net.minecraft.client.gui.screens.Screen.class.getDeclaredField("children");
        field.setAccessible(true);
        field.set(screen, children);
        var replacement = body();
        children.add(new GuiEventListener() {
            public void setFocused(boolean focused) {}
            public boolean isFocused() { return false; }
            public boolean mouseClicked(double x, double y, int button) {
                children.clear();
                children.add(replacement);
                screen.setFocused(replacement);
                return true;
            }
        });
        assertTrue(screen.mouseClicked(1,1,1));
        assertSame(replacement,screen.getFocused());
        assertTrue(replacement.isFocused());
    }

    private TechTreeSheetScreen sheet() throws Exception {
        var screen = screen(body());
        var field = net.minecraft.client.gui.screens.Screen.class.getDeclaredField("children");
        field.setAccessible(true);
        field.set(screen, new java.util.ArrayList<GuiEventListener>());
        var tree = ResearchSheetCameraTest.tree();
        set(screen, "layout", tree);
        camera(screen).configure(0, 40, 170, 180, tree.width(), tree.height());
        return screen;
    }

    @Test void wheelAndKeyboardRespectInsetsAndFitKeyRepeat() throws Exception {
        var screen = sheet();
        var camera = camera(screen);
        var start = camera.snapshot();
        for (int[] point : new int[][]{{85,39}, {170,100}, {90,220}, {4,5}}) {
            assertTrue(screen.mouseScrolled(point[0], point[1], 0, -1));
        }
        assertEquals(start, camera.snapshot());
        set(screen, "legendOpen", true);
        set(screen, "legendWidth", 170);
        set(screen, "legendHeight", 175);
        screen.mouseScrolled(80, 80, 0, 1);
        assertEquals(start, camera.snapshot());
        set(screen, "legendOpen", false);
        screen.mouseScrolled(80, 80, 0, .25);
        assertEquals(Math.pow(1.12, .25), camera.scale(), 1e-9);
        assertTrue(screen.keyPressed(48, 0, 0));
        assertEquals(1, camera.scale());
        screen.keyPressed(70, 0, 0);
        screen.keyPressed(70, 0, 0);
        assertTrue(camera.fitted());
        screen.keyReleased(70, 0, 0);
        screen.keyPressed(70, 0, 0);
        assertFalse(camera.fitted());
        assertEquals(1, camera.scale());
    }

    @Test void dragFromTileCanEndOverActionAndOtherButtonCannotEndGesture() throws Exception {
        var screen = sheet();
        var camera = camera(screen);
        var tile = ResearchSheetCameraTest.tree().tiles().get(0);
        camera.reveal(tile);
        int x = camera.x(tile.centerX()), y = camera.y(tile.y() + 20);
        assertTrue(screen.mouseClicked(x, y, 0));
        assertTrue(screen.mouseReleased(x, y, 1));
        assertTrue(screen.mouseDragged(x-10, y-6, 0, -10, -6));
        var moved = camera.snapshot();
        assertTrue(screen.mouseScrolled(x, y, 0, -1));
        assertEquals(moved, camera.snapshot());
        assertTrue(screen.mouseReleased(276, 224, 0));
        assertNotEquals(moved, camera.snapshot());
        // Even a coalesced mouse movement escaping the threshold at release cannot select.
        camera.reveal(tile);
        assertTrue(screen.mouseClicked(x, y, 0));
        assertTrue(screen.mouseReleased(x + 4, y, 0));
    }

    @Test void tinyClickNavigatesWithoutResearchOrSelection() throws Exception {
        var screen = sheet();
        var camera = camera(screen);
        camera.toggleFit();
        assertTrue(camera.tiny());
        var tile = ResearchSheetCameraTest.tree().tiles().get(0);
        int x = camera.x(tile.centerX()), y = camera.y(tile.y() + 20);
        assertTrue(screen.mouseClicked(x, y, 0));
        assertTrue(screen.mouseReleased(x + .2, y + .5, 0));
        assertEquals(1, camera.scale());
        assertFalse(camera.fitted());
    }

    @Test void movingKeyboardFocusOffTheSheetCancelsPurchaseConsent() throws Exception {
        var screen = screen(body());
        var input = new ResearchPurchaseConfirmation();
        set(screen, "confirmation", input);
        var token = java.util.UUID.randomUUID();
        input.keyPressed(257);
        input.beginToken(net.minecraft.resources.ResourceLocation.tryParse("test:target"), token, true, 5, 500);
        screen.setFocused(body());
        screen.setFocused(null);
        assertFalse(input.advanceToken(token, 700));
        assertFalse(input.keyPressed(257));
    }

    @Test void aDiscoveryPreviewUsesOnlyTheDisclosedTitleAndNeverWaitsForAnImpossibleQuote() throws Exception {
        var screen = screen(body());
        var selection = new ResearchSheetSelection();
        set(screen,"selection",selection);
        set(screen,"mixed",true);
        set(screen,"map",new ResearchMapSession(5, request -> fail("unexpected request")));
        set(screen,"review",new ResearchSheetReview());
        set(screen,"route",new ResearchTreeRouteReviewState());
        set(screen,"feedback",Component.empty());
        set(screen,"domain",Domain.WEAPONS);
        var title = TechTreeSheetScreen.class.getDeclaredMethod("inspectorTitle");
        var status = TechTreeSheetScreen.class.getDeclaredMethod("inspectorStatus");
        title.setAccessible(true);
        status.setAccessible(true);
        for (var visibility : List.of(JournalVisibility.PREVIEW, JournalVisibility.NAME, JournalVisibility.SILHOUETTE)) {
            var known = visibility.revealsIdentity();
            var id = known ? ResourceLocation.tryParse("test:aug") : ResearchTreeGraph.redactedNodeId(0);
            var node = new ResearchTreeGraph.Node(0,id,visibility.revealsName() ? "AUG" : ResearchTreeGraph.REDACTED_NAME_KEY,
                    known ? "rifle" : ResearchTreeGraph.REDACTED_ITEM_TYPE,
                    known ? id : ResearchTreeGraph.REDACTED_DISPLAY_SLOT,visibility,false,false,false,0,0,0,0,
                    known ? ResearchTreeGraph.Availability.PREVIEW : ResearchTreeGraph.Availability.REDACTED);
            set(screen,"names", new java.util.HashMap<>());
            set(screen,"graph", new ResearchTreeGraph(List.of(node),List.of()));
            selection.choose(id);
            assertEquals(visibility.revealsName() ? "AUG" : Component.translatable(ResearchTreeGraph.REDACTED_NAME_KEY).getString(),
                    title.invoke(screen));
            var result = status.invoke(screen);
            var text = result.getClass().getDeclaredMethod("text");
            text.setAccessible(true);
            assertEquals(Component.translatable("gui.taczweaponblueprints.research_bench.tree.selection.discovery_required"),
                    text.invoke(result));
        }
    }
}
