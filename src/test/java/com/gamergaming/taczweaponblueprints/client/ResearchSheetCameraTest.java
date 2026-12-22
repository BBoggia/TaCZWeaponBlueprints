package com.gamergaming.taczweaponblueprints.client;

import static org.junit.jupiter.api.Assertions.*;
import static com.gamergaming.taczweaponblueprints.client.TechTreeSheetLayout.Arrangement.BRANCHES;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import com.gamergaming.taczweaponblueprints.client.ResearchSheetCamera.Pose;
import com.gamergaming.taczweaponblueprints.client.ResearchSheetNavigation.Bounds;
import com.gamergaming.taczweaponblueprints.client.ResearchSheetNavigation.Key;
import com.gamergaming.taczweaponblueprints.network.ProjectPage;
import com.gamergaming.taczweaponblueprints.progression.project.ProjectProgress;
import com.gamergaming.taczweaponblueprints.research.tree.ResearchTechTreeContract.Domain;
import com.gamergaming.taczweaponblueprints.research.tree.ResearchTreeGraph;
import net.minecraft.resources.ResourceLocation;

class ResearchSheetCameraTest {
    private static ResearchSheetCamera camera() {
        var camera = new ResearchSheetCamera();
        camera.configure(7, 40, 201, 180, 1800, 1400);
        return camera;
    }

    static TechTreeSheetLayout tree() {
        var catalog = new LinkedHashMap<String, ProjectPage.Tile>();
        for (int lane = 0; lane < 12; lane++) for (int rank = 1; rank <= 12; rank++) {
            String id = "test:node_" + lane + "_" + rank;
            catalog.put(id, new ProjectPage.Tile(id, id, "minecraft:paper", Domain.WEAPONS, "test:lane_" + lane,
                    rank, ProjectPage.Kind.MILESTONE, ProjectProgress.Status.AVAILABLE, 1, List.of(), List.of()));
        }
        return TechTreeSheetLayout.mixed(Domain.WEAPONS, Optional.empty(), ResearchTreeGraph.EMPTY, BRANCHES, catalog);
    }

    @Test void fractionalZoomAnchorsBothAxesAcrossFramesAndCanReverse() {
        for (boolean animated : List.of(false, true)) {
            for (int px : List.of(7, 105, 207)) {
                var camera = camera();
                camera.animated(animated);
                double x = camera.worldX(px), y = camera.worldY(181.5);
                for (int i = 0; i < 8; i++) camera.wheel(0, .125, px, 181.5, false, false, false);
                if (!animated) assertEquals(1.12, camera.scale(), 1e-8);
                for (int i = 0; i < 50; i++) {
                    if (i == 2) camera.wheel(0, -2, px, 181.5, false, false, false);
                    camera.advance(.012);
                    assertEquals(px, camera.x(x), 1);
                    assertEquals(181.5, camera.y(y), 1);
                }
                assertEquals(1 / 1.12, camera.scale(), 1e-8);
            }
        }
    }

    @Test void noReanchoringAtLimitsAndNoGlidingAfterDrag() {
        var camera = camera();
        camera.animated(true);
        camera.wheel(0, 12, 125, 130, false, false, false);
        camera.advance(.016);
        camera.pan(4.25, 5.5);
        var paused = camera.snapshot();
        camera.advance(.1);
        assertEquals(paused, camera.snapshot());
        camera.zoom(30);
        for (int i = 0; i < 20; i++) camera.advance(.05);
        assertEquals(2, camera.scale());
        camera.pan(.125, -13.5);
        var maximum = camera.snapshot();
        camera.wheel(0, 1, 27, 47, false, false, false);
        assertEquals(maximum, camera.snapshot());
        assertFalse(camera.canZoom(1));
        camera.animated(false);
        camera.actualSize();
        assertEquals(1, camera.scale());
        var other = new ResearchTreeViewport();
        other.configure(100, 100, 800, 900);
        other.zoomProportional(20, 50, 50);
        assertEquals(1.5, other.scale());
    }

    @Test void fitIncludesBottomAndPinnedHeadingAndReturnsEvenAfterScrollingAtFloor() {
        var camera = camera();
        camera.configure(0, 68, 170, 152, 1800, 5000);
        camera.pan(-11.25, 40.125);
        var old = camera.snapshot();
        camera.toggleFit();
        assertTrue(camera.scale() < .15 && camera.tiny());
        assertTrue(camera.x(0) >= 0 && camera.x(1800) <= 170);
        assertTrue(camera.y(16) >= 68 && camera.y(5000) <= 220);
        assertFalse(camera.contains(50, 67.999));
        assertFalse(camera.contains(170, 80));
        assertFalse(camera.contains(50, 220));
        camera.zoom(-1);
        camera.pan(10, 10);
        assertTrue(camera.fitted());
        camera.toggleFit();
        assertEquals(old, camera.snapshot());
        camera.configure(0, 40, 500, 400, 110, 110);
        camera.toggleFit();
        assertEquals(1, camera.scale());
        assertFalse(camera.tiny());
    }

    @Test void horizontalShiftPanAndControlZoomRetainFractionalMotion() {
        var camera = camera();
        var point = camera.snapshot().center();
        for (int i = 0; i < 100; i++) {
            camera.wheel(.01, 0, 50, 50, false, false, false);
            camera.wheel(0, .01, 50, 50, true, false, false);
            camera.wheel(0, .01, 50, 50, false, false, true);
        }
        assertEquals(point.x() - 56, camera.snapshot().center().x(), 1e-8);
        assertEquals(point.y() - 28, camera.snapshot().center().y(), 1e-8);
        assertEquals(1, camera.scale());
        camera.wheel(0, 1, 50, 50, true, true, false);
        assertEquals(1.12, camera.scale(), 1e-9);
    }

    @Test void resizePreservesSelectionAndRefreshDoesNotOverrideUserMovement() {
        var nav = new ResearchSheetNavigation();
        var camera = camera();
        var tree = tree();
        var key = new Key(ResourceLocation.tryParse("test:resize"), Domain.WEAPONS, BRANCHES, true);
        var bounds = new Bounds(0, 40, 300, 240);
        var tile = tree.tile(ResourceLocation.tryParse("test:node_4_4")).orElseThrow();
        var selected = Optional.of(tile.nodeId());
        nav.bind(camera, key, tree, bounds, selected, () -> fail("selection expected"));
        camera.zoom(1);
        camera.pan(-43.25, -25);
        var old = camera.snapshot();
        nav.bind(camera, key, tree, bounds, selected, () -> fail("visual update"));
        assertEquals(old, camera.snapshot());
        var x = camera.x(tile.centerX());
        var y = camera.y(tile.y() + 20);
        nav.bind(camera, key, tree, new Bounds(0, 68, 180, 184), selected, () -> fail("resize"));
        assertEquals(x, camera.x(tile.centerX()), 1);
        assertEquals(y, camera.y(tile.y() + 20), 1);
        camera.toggleFit();
        nav.bind(camera, key, tree, bounds, selected, () -> fail("resize"));
        assertTrue(camera.fitted());
        assertTrue(camera.y(tree.height()) <= 280);
    }

    @Test void sessionBookmarksAreBoundedIsolatedAndSurviveTemporaryEmptyPublication() {
        var nav = new ResearchSheetNavigation();
        var camera = camera();
        var tree = tree();
        var key = new Key(ResourceLocation.tryParse("test:views"), Domain.WEAPONS, BRANCHES, true);
        var bounds = new Bounds(0, 40, 200, 180);
        nav.bind(camera, key, tree, bounds, Optional.empty(), () -> tree.tiles().get(0));
        camera.center(new Pose(464, 300, 1.6));
        var old = camera.snapshot();
        for (int i = 0; i < 50; i++) nav.push(camera, Optional.empty());
        camera.pan(63, -18);
        assertTrue(nav.restore(camera, nav.pop().bookmark()));
        assertEquals(old, camera.snapshot());
        int left = 0;
        while (nav.canReturn()) { nav.pop(); left++; }
        assertEquals(23, left);
        nav.bind(camera, key, TechTreeSheetLayout.EMPTY, bounds, Optional.empty(), () -> fail("loading"));
        nav.bind(camera, key, tree, bounds, Optional.empty(), () -> fail("refresh"));
        assertEquals(old, camera.snapshot());
        nav.bind(camera, new Key(key.profile(), key.domain(), TechTreeSheetLayout.Arrangement.FAMILIES, true),
                tree, bounds, Optional.empty(), () -> tree.tiles().get(0));
        assertEquals(1, camera.scale());
        var reopened = new ResearchSheetNavigation();
        assertEquals(Optional.of(key.domain()), reopened.lastDomain(key.profile(), key.arrangement(), true));
        assertTrue(reopened.lastDomain(key.profile(), key.arrangement(), false).isEmpty());
        assertTrue(reopened.lastDomain(ResourceLocation.tryParse("test:other"), key.arrangement(), true).isEmpty());
        reopened.bind(camera, key, tree, bounds, Optional.empty(), () -> fail("saved view"));
        assertEquals(old, camera.snapshot());
        ResearchSheetNavigation.disconnect();
        reopened.save(camera);
        new ResearchSheetNavigation().bind(camera, key, tree, bounds, Optional.empty(), () -> tree.tiles().get(0));
        assertEquals(1, camera.scale());
    }

    @Test void diagonalTrackpadInputAccumulatesWhileZoomIsEasing() {
        var camera = camera();
        camera.animated(true);
        for (int i = 0; i < 8; i++) camera.wheel(.05, .125, 100, 140, false, false, false);
        for (int i = 0; i < 25; i++) camera.advance(.016);
        assertEquals(1.12, camera.scale(), 1e-8);
        assertTrue(camera.snapshot().center().x() < 900);
    }

    @Test void appearanceRefreshKeepsFractionalPanAndQueuedZoom() {
        var camera = camera();
        var nav = new ResearchSheetNavigation();
        var key = new Key(ResourceLocation.tryParse("test:appearance"), Domain.WEAPONS, BRANCHES, true);
        var bounds = new Bounds(0, 40, 200, 180);
        var selected = Optional.of(ResourceLocation.tryParse("test:node_3_3"));
        nav.bind(camera, key, tree(), bounds, selected, () -> fail("selected"));
        camera.animated(true);
        camera.pan(-2.75, 6.25);
        camera.zoom(1);
        camera.advance(.01);
        var active = camera.snapshot();
        nav.bind(camera, key, tree(), bounds, selected, () -> fail("refresh"));
        assertEquals(active, camera.snapshot());
        for (int i = 0; i < 25; i++) camera.advance(.016);
        assertEquals(1.12, camera.scale(), 1e-8);
    }
}
