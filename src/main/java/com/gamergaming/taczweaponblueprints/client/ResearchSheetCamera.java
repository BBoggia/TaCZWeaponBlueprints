package com.gamergaming.taczweaponblueprints.client;

import static com.gamergaming.taczweaponblueprints.client.TechTreeSheetLayout.HEADER_HEIGHT;
import static com.gamergaming.taczweaponblueprints.client.TechTreeSheetLayout.TILE_HEIGHT;
import static com.gamergaming.taczweaponblueprints.client.TechTreeSheetLayout.TILE_WIDTH;

/** One transform for the scrolling part of the sheet. The layout includes the pinned header in its Y values. */
final class ResearchSheetCamera {
    static final double MAX = 2;
    private static final double STEP = 1.12;
    private static final double PAN_STEP = 28;
    private final ResearchTreeViewport viewport = new ResearchTreeViewport(MAX);
    private int left, top, width = 1, height = 1;
    private double fit = 1;
    private Pose beforeFit;

    record Pose(double x, double y, double scale) {}
    record View(Pose center, Pose beforeFit) {}

    void configure(int left, int top, int width, int height, int layoutWidth, int layoutHeight) {
        this.left = left;
        this.top = top;
        this.width = Math.max(1, width);
        this.height = Math.max(1, height);
        int worldHeight = Math.max(1, layoutHeight - HEADER_HEIGHT);
        int worldWidth = Math.max(1, layoutWidth);
        fit = Math.min(1, Math.min((double)this.width / worldWidth, (double)this.height / worldHeight));
        viewport.configure(this.width, this.height, worldWidth, worldHeight);
        center(new Pose(worldWidth * 0.5, HEADER_HEIGHT + worldHeight * 0.5, 1));
    }

    int x(double worldX) { return left + viewport.viewportX(worldX); }
    int y(double worldY) { return top + viewport.viewportY(worldY - HEADER_HEIGHT); }
    double worldX(double x) { return viewport.canvasX(x - left); }
    double worldY(double y) { return HEADER_HEIGHT + viewport.canvasY(y - top); }
    double scale() { return viewport.scale(); }
    boolean fitted() { return beforeFit != null; }
    boolean tiny() { return scale() * TILE_HEIGHT < 12; }
    boolean contains(double x, double y) {
        return x >= left && x < left + width && y >= top && y < top + height;
    }

    boolean visible(TechTreeSheetLayout.Tile tile) {
        return viewport.intersects(tile.x(), tile.y() - HEADER_HEIGHT, TILE_WIDTH, TILE_HEIGHT);
    }

    View snapshot() {
        return new View(new Pose(worldX(left + width * 0.5), worldY(top + height * 0.5), scale()), beforeFit);
    }

    void restore(View view) {
        if (view.beforeFit() == null) center(view.center());
        else {
            center(view.beforeFit());
            toggleFit();
        }
    }

    void center(Pose pose) {
        place(pose, left + width * 0.5, top + height * 0.5);
    }

    void place(Pose pose, double x, double y) {
        beforeFit = null;
        double scale = Math.max(fit, Math.min(MAX, pose.scale()));
        viewport.restore(new ResearchTreeViewport.Snapshot(pose.x() - (x - left) / scale,
                pose.y() - HEADER_HEIGHT - (y - top) / scale, scale));
    }

    void toggleFit() {
        if (fitted()) center(beforeFit);
        else {
            beforeFit = snapshot().center();
            viewport.restore(new ResearchTreeViewport.Snapshot(0, 0, fit));
        }
    }

    void reveal(TechTreeSheetLayout.Tile tile) {
        center(new Pose(tile.centerX(), tile.y() + TILE_HEIGHT * 0.5, Math.max(1, scale())));
    }

    void interrupt() { viewport.cancelAnimation(); }

    void pan(double dx, double dy) {
        if (dx == 0 && dy == 0 || fitted()) return;
        viewport.panByScreenDelta(dx, dy);
    }

    void wheel(double dx, double dy, double x, double y, boolean scrollToPan, boolean control, boolean shift) {
        if (!Double.isFinite(dx) || !Double.isFinite(dy)) return;
        if (shift && !control) {
            pan(PAN_STEP * (dx == 0 ? dy : dx), 0);
        } else if (scrollToPan && !control) {
            pan(dx * PAN_STEP, dy * PAN_STEP);
        } else {
            // A trackpad may report both axes before the next frame. Pan interrupts the
            // current animation, so accumulate vertical input from the queued destination.
            double pending = viewport.snapshot().scale();
            if (dx != 0) pan(dx * PAN_STEP, 0);
            if (dy != 0) zoom(dy, x, y, pending);
        }
    }

    boolean canZoom(int direction) {
        double current = viewport.snapshot().scale();
        return direction > 0 ? current < MAX : current > fit;
    }

    void zoom(double steps) {
        zoom(steps, left + width * 0.5, top + height * 0.5, viewport.snapshot().scale());
    }

    private void zoom(double steps, double x, double y, double pending) {
        double next = Math.max(fit, Math.min(MAX, pending * Math.pow(STEP, steps)));
        if (next == viewport.snapshot().scale()) return;
        beforeFit = null;
        viewport.zoomTo(next, x - left, y - top);
    }

    void actualSize() {
        beforeFit = null;
        viewport.zoomTo(1, width * 0.5, height * 0.5);
    }

    void animated(boolean enabled) { viewport.setAnimated(enabled); }

    void advance(double seconds) {
        // Give a short ease without depending on monitor refresh rate. Settle even sub-pixel deltas.
        viewport.tick(seconds * 2);
        if (!viewport.isAnimating() && viewport.scale() != viewport.snapshot().scale()) viewport.finishAnimation();
    }
}
