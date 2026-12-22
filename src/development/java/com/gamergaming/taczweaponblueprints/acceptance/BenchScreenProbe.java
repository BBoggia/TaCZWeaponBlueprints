package com.gamergaming.taczweaponblueprints.acceptance;

import com.gamergaming.taczweaponblueprints.client.ClientResearchAffordabilityState;
import com.gamergaming.taczweaponblueprints.client.ClientResearchState;
import com.gamergaming.taczweaponblueprints.client.TechTreeSheetScreen;
import com.gamergaming.taczweaponblueprints.research.tree.ResearchTreeGraph;
import io.netty.buffer.ByteBuf;
import io.netty.channel.ChannelDuplexHandler;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.ChannelPromise;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.atomic.AtomicLong;
import net.minecraft.client.Minecraft;
import net.minecraft.network.Connection;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.client.event.ScreenEvent;

/** Passive development probe. Enable with -Dtacz.benchTiming=true in an isolated game. */
@Mod.EventBusSubscriber(modid = "taczweaponblueprints", value = Dist.CLIENT)
public final class BenchScreenProbe {
    private static final boolean ENABLED = Boolean.getBoolean("tacz.benchTiming");
    private static Traffic traffic;
    private static Connection current;
    // Keep reflection confined to this opt-in development source set.
    private static final class Fields {
        static final Field LAYOUT = field(TechTreeSheetScreen.class, "layout");
        static final Field SELECTION = field(TechTreeSheetScreen.class, "selection");
        static final Field INSPECT = field(SELECTION.getType(), "selectionRequest");
        static final Field RESEARCH = field(SELECTION.getType(), "researchRequest");
        static final Field MAP = field(TechTreeSheetScreen.class, "map");
        static final Field MIXED = field(TechTreeSheetScreen.class, "mixed");
        static final Field CATALOG = field(MAP.getType(), "catalog");
        static final Field GRAPH = field(TechTreeSheetScreen.class, "graph");
        static final Field LEFT = field(TechTreeSheetScreen.class, "sheetX");
        static final Field TOP = field(TechTreeSheetScreen.class, "sheetY");
        static final Field WIDTH = field(TechTreeSheetScreen.class, "sheetWidth");
        static final Field HEIGHT = field(TechTreeSheetScreen.class, "sheetHeight");
        static final Field CAMERA = field(TechTreeSheetScreen.class, "camera");
        static final Field TILES = field(LAYOUT.getType(), "tiles");
        static final Field TILE_WIDTH = field(LAYOUT.getType(), "TILE_WIDTH");
        static final Field TILE_HEIGHT = field(LAYOUT.getType(), "TILE_HEIGHT");
        static final Method TOP_EDGE = method(TechTreeSheetScreen.class, "canvasTop");
        static final Class<?> TILE = Arrays.stream(LAYOUT.getType().getDeclaredClasses())
                .filter(c -> c.getSimpleName().equals("Tile")).findFirst().orElseThrow();
        static final Field X = field(TILE, "x");
        static final Field Y = field(TILE, "y");
        static final Field ID = field(TILE, "nodeId");
        static final Method VIEW = method(CAMERA.getType(), "snapshot");
        static final Method SX = method(TechTreeSheetScreen.class, "sx", int.class);
        static final Method SY = method(TechTreeSheetScreen.class, "sy", int.class);

        private static Method method(Class<?> type, String name, Class<?>... parameters) {
            try {
                Method method = type.getDeclaredMethod(name, parameters);
                method.setAccessible(true);
                return method;
            } catch (ReflectiveOperationException e) {
                throw new IllegalStateException("Update the development probe for " + name, e);
            }
        }

        private static Field field(Class<?> type, String name) {
            try {
                Field field = type.getDeclaredField(name);
                field.setAccessible(true);
                return field;
            } catch (ReflectiveOperationException e) {
                throw new IllegalStateException("Update the development probe for " + name, e);
            }
        }
    }

    private static Object previousLayout;
    private static long previousFrame, initStart;
    private static Viewport previousViewport;

    // Mirror the sheet transform only when the camera or layout changes. Count intersecting tiles
    // below the pinned header, then fully visible, disclosed targets. Do not request any previews.
    private record Viewport(Object layout, int left, int top, int right, int bottom, Object view) {
        static Viewport read(TechTreeSheetScreen sheet) throws ReflectiveOperationException {
            int left = Fields.LEFT.getInt(sheet);
            int top = Fields.TOP.getInt(sheet);
            return new Viewport(Fields.LAYOUT.get(sheet), left, (int) Fields.TOP_EDGE.invoke(sheet),
                    left + Fields.WIDTH.getInt(sheet), top + Fields.HEIGHT.getInt(sheet),
                    Fields.VIEW.invoke(Fields.CAMERA.get(sheet)));
        }

        void sample(long now, TechTreeSheetScreen sheet) throws ReflectiveOperationException {
            var graph = (ResearchTreeGraph) Fields.GRAPH.get(sheet);
            int w = Fields.TILE_WIDTH.getInt(null);
            int h = Fields.TILE_HEIGHT.getInt(null);
            var tiles = (List<?>) Fields.TILES.get(layout);
            var owners = Fields.MIXED.getBoolean(sheet)
                    ? (java.util.Map<?,?>) Fields.CATALOG.get(Fields.MAP.get(sheet)) : java.util.Map.of();
            int visible = 0, named = 0;
            for (Object tile : tiles) {
                int x = Fields.X.getInt(tile), y = Fields.Y.getInt(tile);
                int tx = (int) Fields.SX.invoke(sheet, x);
                int ty = (int) Fields.SY.invoke(sheet, y);
                int width = Math.max(1, (int) Fields.SX.invoke(sheet, x + w) - tx);
                int height = Math.max(1, (int) Fields.SY.invoke(sheet, y + h) - ty);
                if (tx >= right || ty >= bottom || tx + width <= left || ty + height <= top) continue;
                var node = graph.node((ResourceLocation) Fields.ID.get(tile));
                boolean owner = owners.containsKey(Fields.ID.get(tile).toString());
                if (!owner && node.isEmpty()) continue;
                visible++;
                if (tx >= left && ty >= top && tx + width <= right && ty + height <= bottom
                        && (owner || node.get().visibility().revealsName())) named++;
            }
            System.out.println("BENCH_TILES " + now + " " + tiles.size() + " " + visible + " " + named);
        }
    }

    private static int builds;

    // Count whole-connection bytes at the transport boundary. Never inspect or retain packet contents.
    private static final class Traffic extends ChannelDuplexHandler {
        final AtomicLong received = new AtomicLong();
        final AtomicLong sent = new AtomicLong();

        @Override public void channelRead(ChannelHandlerContext ctx, Object msg) throws Exception {
            if (msg instanceof ByteBuf bytes) received.addAndGet(bytes.readableBytes());
            super.channelRead(ctx, msg);
        }

        @Override public void write(ChannelHandlerContext ctx, Object msg, ChannelPromise promise) throws Exception {
            if (msg instanceof ByteBuf bytes) sent.addAndGet(bytes.readableBytes());
            super.write(ctx, msg, promise);
        }
    }

    private static String bytes() {
        return traffic == null ? "-1 -1" : traffic.received.get() + " " + traffic.sent.get();
    }

    private static void measureTraffic(Connection connection) {
        if (current == connection) return;
        current = connection;
        var pipeline = connection.channel().pipeline();
        traffic = pipeline.get(Traffic.class);
        if (traffic == null) {
            traffic = new Traffic();
            pipeline.addFirst("bench-timing", traffic);
        }
    }

    @SubscribeEvent
    public static void tick(TickEvent.ClientTickEvent event) throws ReflectiveOperationException {
        if (!ENABLED || event.phase != TickEvent.Phase.END) return;
        var mc = Minecraft.getInstance();
        var listener = mc.getConnection();
        if (listener == null) {
            current = null;
            traffic = null;
        } else {
            measureTraffic(listener.getConnection());
        }
        if (!(mc.screen instanceof TechTreeSheetScreen sheet)) {
            previousLayout = null;
            previousViewport = null;
            previousFrame = 0;
            builds = 0;
            return;
        }
        Object selection = Fields.SELECTION.get(sheet);
        Object layout = Fields.LAYOUT.get(sheet);
        if (previousLayout != layout) builds++;
        previousLayout = layout;
        var snapshot = ClientResearchAffordabilityState.snapshot();
        var preview = sheet.getMenu().preview();
        System.out.println("BENCH_VIEW " + System.nanoTime() + " " + ClientResearchState.publication().generation()
                + " " + builds + " " + snapshot.checkedTargets() + " " + snapshot.totalTargets() + " "
                + snapshot.pending() + " " + preview.blueprintId().isPresent() + " " + preview.researchable()
                + " " + bytes() + " " + Fields.INSPECT.getInt(selection) + " " + Fields.RESEARCH.getInt(selection));
    }

    @SubscribeEvent
    public static void beforeInit(ScreenEvent.Init.Pre event) {
        if (!ENABLED || !(event.getScreen() instanceof TechTreeSheetScreen)) return;
        previousFrame = 0;
        previousViewport = null;
        initStart = System.nanoTime();
    }

    @SubscribeEvent
    public static void afterInit(ScreenEvent.Init.Post event) {
        if (!ENABLED || !(event.getScreen() instanceof TechTreeSheetScreen) || initStart == 0) return;
        long now = System.nanoTime();
        System.out.println("BENCH_INIT " + initStart + " " + (now - initStart));
        initStart = 0;
    }

    @SubscribeEvent
    public static void frame(ScreenEvent.Render.Post event) throws ReflectiveOperationException {
        if (!ENABLED || !(event.getScreen() instanceof TechTreeSheetScreen sheet)) return;
        long now = System.nanoTime();
        System.out.println("BENCH_FRAME " + now + " " + (previousFrame == 0 ? 0 : now - previousFrame));
        previousFrame = now;
        Viewport viewport = Viewport.read(sheet);
        if (!viewport.equals(previousViewport)) {
            viewport.sample(now, sheet);
            previousViewport = viewport;
        }
    }
}
