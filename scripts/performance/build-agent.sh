#!/usr/bin/env bash
set -eu
src="$(cd "$(dirname "$0")" && pwd)"
out="${1:?supply an output directory}"
mkdir -p "$out/classes"
jdk="${JAVA_HOME:?build with JDK 17}/bin"
"$jdk/javac" --add-exports java.base/jdk.internal.org.objectweb.asm=ALL-UNNAMED --add-exports java.base/jdk.internal.org.objectweb.asm.commons=ALL-UNNAMED -d "$out/classes" "$src/SyncAgent.java" "$src/SyncProbe.java"
printf 'Premain-Class: wrb.agent.SyncAgent\n' > "$out/manifest"
"$jdk/jar" cf "$out/helper.jar" -C "$out/classes" wrb/probe
"$jdk/jar" cfm "$out/agent.jar" "$out/manifest" -C "$out/classes" wrb/agent
