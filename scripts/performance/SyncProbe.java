package wrb.probe;

import java.lang.management.ManagementFactory;
import jdk.jfr.*;

public final class SyncProbe {
    @Name("wrb.Sync") @Label("Blueprint progression sync") @StackTrace(true)
    static class Sample extends Event {
        public String operation;
        @DataAmount public long allocatedBytes;
    }
    private static final com.sun.management.ThreadMXBean THREADS =
            ManagementFactory.getPlatformMXBean(com.sun.management.ThreadMXBean.class);
    public static Object begin(String operation) {
        Sample sample = new Sample();
        if (!sample.isEnabled()) return null;
        sample.operation = operation;
        sample.allocatedBytes = THREADS.getCurrentThreadAllocatedBytes();
        sample.begin();
        return sample;
    }
    public static void end(Object value) {
        if (value instanceof Sample sample) {
            sample.end();
            sample.allocatedBytes = THREADS.getCurrentThreadAllocatedBytes() - sample.allocatedBytes;
            sample.commit();
        }
    }
}
