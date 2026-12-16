import java.nio.file.Path;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.TreeMap;
import jdk.jfr.consumer.RecordedEvent;
import jdk.jfr.consumer.RecordedFrame;
import jdk.jfr.consumer.RecordingFile;

class Report {
    private static final String PACKAGE = "com.gamergaming.taczweaponblueprints.";

    public static void main(String[] args) throws Exception {
        if (args.length == 0 || args.length == 2 || args.length > 3) {
            throw new IllegalArgumentException("Usage: Report <recording.jfr> [<start UTC> <end UTC>]");
        }
        Instant start = args.length == 3 ? Instant.parse(args[1]) : Instant.MIN;
        Instant end = args.length == 3 ? Instant.parse(args[2]) : Instant.MAX;
        var rows = new TreeMap<String, Samples>();
        try (RecordingFile recording = new RecordingFile(Path.of(args[0]))) {
            while (recording.hasMoreEvents()) {
                var event = recording.readEvent();
                if (!event.getEventType().getName().equals("wrb.Sync")
                        || event.getStartTime().isBefore(start) || !event.getStartTime().isBefore(end)) {
                    continue;
                }
                String operation = event.getString("operation");
                rows.computeIfAbsent(operation, ignored -> new Samples()).add(event);
                caller(event, operation).ifPresent(name -> rows.computeIfAbsent(
                        operation + ".from." + name, ignored -> new Samples()).add(event));
            }
        }
        if (rows.isEmpty()) throw new IllegalArgumentException("No probe events in window");
        System.out.println("operation,count,p50_ms,p95_ms,p99_ms,mean_alloc_bytes");
        rows.forEach((operation, samples) -> samples.print(operation));
    }

    private static Optional<String> caller(RecordedEvent event, String operation) {
        boolean tree = operation.equals("build.tree");
        if ((!tree && !operation.startsWith("request.") && !operation.equals("network.syncPlayerPointBalance"))
                || event.getStackTrace() == null) return Optional.empty();
        return event.getStackTrace().getFrames().stream()
                .map(RecordedFrame::getMethod)
                .filter(method -> method.getType().getName().startsWith(PACKAGE))
                .skip(1)
                .map(method -> method.getType().getName().substring(PACKAGE.length()) + "." + method.getName())
                .filter(name -> !tree || !(name.startsWith("research.tree.ResearchTreeBuilder.")
                        || name.equals("resource.research.BlueprintResearchDataManager.buildTree")))
                .findFirst();
    }

    private static final class Samples {
        private final List<Long> durations = new ArrayList<>();
        private long allocatedBytes;

        void add(RecordedEvent event) {
            durations.add(event.getDuration().toNanos());
            allocatedBytes += event.getLong("allocatedBytes");
        }

        double percentileMillis(double percentile) {
            int rank = (int) Math.ceil(durations.size() * percentile);
            return durations.get(rank - 1) / 1_000_000.0;
        }

        void print(String operation) {
            Collections.sort(durations);
            System.out.printf(Locale.ROOT, "%s,%d,%.3f,%.3f,%.3f,%d%n", operation, durations.size(),
                    percentileMillis(.50), percentileMillis(.95), percentileMillis(.99),
                    allocatedBytes / durations.size());
        }
    }
}
