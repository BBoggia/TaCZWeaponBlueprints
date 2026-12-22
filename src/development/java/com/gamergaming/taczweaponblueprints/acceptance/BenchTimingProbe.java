package com.gamergaming.taczweaponblueprints.acceptance;

import com.gamergaming.taczweaponblueprints.menu.ResearchBenchMenu;
import com.gamergaming.taczweaponblueprints.menu.ResearchPlanningAdmission;
import java.lang.management.ManagementFactory;
import java.lang.management.ThreadMXBean;
import java.lang.reflect.Field;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/** Development-only server tick samples. Times cover the interval between the two events. */
@EventBusSubscriber(modid = "taczweaponblueprints")
public final class BenchTimingProbe {
    private static final boolean ENABLED = Boolean.getBoolean("tacz.benchTiming");
    private static long start, cpuStart;
    private static long lastInteractive = Long.MIN_VALUE;

    private static final class Counters {
        private static final ThreadMXBean CPU = ManagementFactory.getThreadMXBean();
        private static final Field TICK = counter("admittedTick");
        private static final Field PLANS = counter("admittedPlans");
        private static final Field INTERACTIVE = counter("interactiveSlotUsed");

        private static Field counter(String name) {
            try {
                Field field = ResearchPlanningAdmission.class.getDeclaredField(name);
                field.setAccessible(true);
                return field;
            } catch (ReflectiveOperationException e) {
                throw new IllegalStateException("Update the development probe for " + name, e);
            }
        }

        private static long cpu() {
            return CPU.isCurrentThreadCpuTimeSupported() ? CPU.getCurrentThreadCpuTime() : -1;
        }
    }

    @SubscribeEvent
    public static void begin(ServerTickEvent.Pre event) throws IllegalAccessException {
        if (!ENABLED) return;
        // Network actions can arrive after the previous end event, before this tick advances.
        sampleInteractive();
        cpuStart = Counters.cpu();
        start = System.nanoTime();
    }

    @SubscribeEvent
    public static void end(ServerTickEvent.Post event) throws IllegalAccessException {
        if (!ENABLED || start == 0) return;
        long elapsed = System.nanoTime() - start;
        long cpu = Counters.cpu();
        start = 0;
        var server = event.getServer();
        var players = server.getPlayerList().getPlayers();
        if (players.isEmpty()) return;
        long open = players.stream().filter(p -> p.containerMenu instanceof ResearchBenchMenu).count();
        int tick = server.getTickCount();
        boolean active = Counters.TICK.getLong(null) == tick;
        sampleInteractive();
        // These slots cover admission-controlled work only. A project inspection has its own limiter.
        System.out.println("BENCH_TICK " + tick + " " + players.size() + " " + open + " " + elapsed + " "
                + (cpuStart < 0 || cpu < 0 ? -1 : cpu - cpuStart) + " "
                + (active ? Counters.PLANS.getInt(null) : 0));
    }

    private static void sampleInteractive() throws IllegalAccessException {
        long admitted = Counters.TICK.getLong(null);
        if (admitted != lastInteractive && Counters.INTERACTIVE.getBoolean(null)) {
            lastInteractive = admitted;
            System.out.println("BENCH_INTERACTIVE " + admitted);
        }
    }
}
