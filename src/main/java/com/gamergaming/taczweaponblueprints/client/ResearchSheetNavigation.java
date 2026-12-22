package com.gamergaming.taczweaponblueprints.client;

import java.util.ArrayDeque;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.Optional;
import java.util.function.Supplier;

import com.gamergaming.taczweaponblueprints.client.ResearchSheetCamera.Pose;
import com.gamergaming.taczweaponblueprints.client.TechTreeSheetLayout.Tile;
import com.gamergaming.taczweaponblueprints.research.tree.ResearchTechTreeContract.Domain;
import net.minecraft.resources.ResourceLocation;

/** Connection-local view bookmarks. Never cache a catalog, price or pending selection across menus. */
final class ResearchSheetNavigation {
    private static final int LIMIT = 24;
    private static LinkedHashMap<Key, Bookmark> connection = new LinkedHashMap<>(16, 0.75f, true);
    // A late removed() from the old connection can only write to the retired map.
    private final LinkedHashMap<Key, Bookmark> views = connection;
    private final ArrayDeque<Return> history = new ArrayDeque<>();
    private Key key;
    private TechTreeSheetLayout layout;
    private Bounds bounds;

    record Key(ResourceLocation profile, Domain domain, TechTreeSheetLayout.Arrangement arrangement, boolean mixed) {}
    record Bounds(int left, int top, int width, int height) {}
    record Return(Domain domain, Optional<ResourceLocation> selection, Bookmark bookmark, ResearchSheetSearch.Context context) {}
    record Bookmark(ResearchSheetCamera.View view, Tile landmark) {}

    static void disconnect() { connection = new LinkedHashMap<>(16, 0.75f, true); }

    boolean bound() { return key != null; }

    Optional<Domain> lastDomain(ResourceLocation profile, TechTreeSheetLayout.Arrangement arrangement, boolean mixed) {
        Domain latest = null;
        for (Key entry : views.keySet()) {
            if (entry.profile().equals(profile) && entry.arrangement() == arrangement && entry.mixed() == mixed)
                latest = entry.domain();
        }
        return Optional.ofNullable(latest);
    }

    private Bookmark bookmark(ResearchSheetCamera camera) {
        var view = camera.snapshot();
        Pose center = view.beforeFit() == null ? view.center() : view.beforeFit();
        Tile landmark = layout.tiles().stream().min(Comparator.comparingDouble(tile ->
                Math.abs(tile.centerX() - center.x()) + Math.abs(midY(tile) - center.y()))).orElseThrow();
        return new Bookmark(view, landmark);
    }

    private static int midY(Tile tile) { return tile.y() + TechTreeSheetLayout.TILE_HEIGHT / 2; }

    void save(ResearchSheetCamera camera) {
        if (key == null) return;
        views.put(key, bookmark(camera));
        if (views.size() > LIMIT) views.remove(views.keySet().iterator().next());
    }

    void clearHistory() { history.clear(); }

    void push(ResearchSheetCamera camera, Optional<ResourceLocation> selection) {
        push(camera,selection,null);
    }

    void push(ResearchSheetCamera camera, Optional<ResourceLocation> selection, ResearchSheetSearch.Context context) {
        if (key == null) return;
        history.push(new Return(key.domain(), selection, bookmark(camera),context));
        if (history.size() > LIMIT) history.removeLast();
    }

    boolean canReturn() { return !history.isEmpty(); }
    Return pop() { return history.pollFirst(); }

    /** Rebase around a surviving tile if pack edits moved a branch. */
    boolean restore(ResearchSheetCamera camera, Bookmark bookmark) {
        if (bookmark == null) return false;
        Tile old = bookmark.landmark();
        Tile current = layout.tile(old.nodeId()).orElse(null);
        if (current == null) return false;
        var view = bookmark.view();
        var point = view.beforeFit() == null ? view.center() : view.beforeFit();
        camera.center(new Pose(point.x() + current.x() - old.x(), point.y() + current.y() - old.y(), point.scale()));
        if (view.beforeFit() != null) camera.toggleFit();
        return true;
    }

    void bind(ResearchSheetCamera camera, Key next, TechTreeSheetLayout nextLayout, Bounds nextBounds,
            Optional<ResourceLocation> selected, Supplier<Tile> start) {
        if (nextLayout.tiles().isEmpty()) return; // Publication gaps must not replace a usable view.
        boolean same = next.equals(key);
        if (same && bounds.equals(nextBounds)) {
            // A visual refresh must not round, clamp or stop an in-flight pointer zoom.
            if (layout == nextLayout) return;
            if (layout.width() == nextLayout.width() && layout.height() == nextLayout.height()
                    && selected.flatMap(layout::tile).equals(selected.flatMap(nextLayout::tile))) {
                layout = nextLayout;
                return;
            }
        }
        if (!same) {
            save(camera);
            if (key != null && (!key.profile().equals(next.profile()) || key.mixed() != next.mixed()
                    || key.arrangement() != next.arrangement())) history.clear();
        }
        var previous = camera.snapshot();
        Tile old = same ? selected.flatMap(layout::tile).filter(camera::visible).orElse(null) : null;
        int x = old == null ? 0 : camera.x(old.centerX());
        int y = old == null ? 0 : camera.y(midY(old));
        key = next;
        layout = nextLayout;
        bounds = nextBounds;
        camera.configure(bounds.left(), bounds.top(), bounds.width(), bounds.height(), layout.width(), layout.height());
        var focus = selected.flatMap(layout::tile);
        if (!same) {
            if (!restore(camera, views.get(key))) camera.reveal(focus.orElseGet(start));
        } else if (old != null && focus.isPresent() && previous.beforeFit() == null) {
            var tile = focus.get();
            double scale = previous.center().scale();
            double marginX = Math.min(bounds.width() * 0.5, TechTreeSheetLayout.TILE_WIDTH * scale * 0.5 + 2);
            double marginY = Math.min(bounds.height() * 0.5, TechTreeSheetLayout.TILE_HEIGHT * scale * 0.5 + 2);
            camera.place(new Pose(tile.centerX(), midY(tile), scale),
                    clamp(x, bounds.left(), bounds.width(), marginX), clamp(y, bounds.top(), bounds.height(), marginY));
        } else {
            camera.restore(previous);
        }
    }

    private static double clamp(int value, int start, int size, double margin) {
        return Math.max(start + margin, Math.min(start + size - margin, value));
    }
}
