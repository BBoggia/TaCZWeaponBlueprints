# Recording progression sync on a test server

This standalone diagnostic uses Java Flight Recorder (JFR). The QA JVM instruments the mod as it loads. Start a normal server without the agent to run the shipped mod at its ordinary cost. Build the agent with a JDK 17 installation. It uses the ASM bundled with the JDK and requires the two JVM exports below.

    JAVA_HOME=/path/to/jdk17 bash scripts/performance/build-agent.sh /absolute/path/to/probe

Add these JVM arguments **before** the main class or Forge/NeoForge argument file. Quote each full argument if the directory contains spaces. Supply the loader flag on NeoForge 1.21.1 so the probe times its deepest tree builder overload.

    --add-exports=java.base/jdk.internal.org.objectweb.asm=ALL-UNNAMED
    --add-exports=java.base/jdk.internal.org.objectweb.asm.commons=ALL-UNNAMED
    -Dwrb.probe.neo=true
    -javaagent:/absolute/path/to/probe/agent.jar=/absolute/path/to/probe/helper.jar
    -XX:StartFlightRecording=filename=progression.jfr,settings=profile,maxsize=300m

On Forge 1.20.1 use `-Dwrb.probe.neo=false`. Stop the server cleanly to flush the recording. Run the following with the recording's JDK or newer. Optional second and third arguments to Report are UTC start (inclusive) and end (exclusive), such as `2026-12-04T22:30:00Z`.

    java scripts/performance/Report.java progression.jfr
    jfr print --events wrb.Sync --stack-depth 12 progression.jfr

`event.advancement` counts completed criterion callbacks. Stack traces on `request.markDirty` identify who queued the work. `scheduler.flush` counts checks including idle checks. `network.sendPlayerProgressionData` counts completed sends, including direct callers. `build.journal` and `build.tree` count completed builds, even when the tree is reused after construction. `dispatch.treeChunk` counts completed individual tree chunk send calls. `encode.treeChunk` counts serializations. After a refactor, check the hooks against the new code and verify that a first login records both builders and packet events before treating a zero as a performance improvement.

Durations are elapsed time on the method invocation. The tick event measures work in the server tick, excluding the scheduled wait until the next tick. Allocations are current-thread deltas. Nested events overlap. Compare matching windows and never sum parent and child costs. JFR and the hooks themselves contribute overhead. For release testing, repeat with an uninstrumented control.
