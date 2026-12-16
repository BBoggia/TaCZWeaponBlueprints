package wrb.agent;

import java.lang.instrument.*;
import java.security.ProtectionDomain;
import java.io.File;
import java.util.jar.JarFile;
import jdk.internal.org.objectweb.asm.*;
import jdk.internal.org.objectweb.asm.commons.AdviceAdapter;

public final class SyncAgent {
    private static final java.util.Set<String> TARGETS = java.util.Set.of(
            "MinecraftServer", "BlueprintProgressionSyncScheduler", "ResearchPointAwardEvents",
            "NetworkHandler", "BlueprintJournalBuilder", "ResearchTreeBuilder",
            "ResearchBenchMenu", "SyncResearchTreePacket");

    public static void premain(String helper, Instrumentation instrumentation) throws Exception {
        instrumentation.appendToBootstrapClassLoaderSearch(new JarFile(new File(helper)));
        instrumentation.addTransformer(new ClassFileTransformer() {
            public byte[] transform(ClassLoader loader, String name, Class<?> previous,
                                    ProtectionDomain domain, byte[] bytes) {
                if (name == null || !(name.equals("net/minecraft/server/MinecraftServer")
                        || name.startsWith("com/gamergaming/taczweaponblueprints/"))) return null;
                String simple = name.substring(name.lastIndexOf('/') + 1);
                if (!TARGETS.contains(simple)) return null;
                ClassReader reader = new ClassReader(bytes);
                ClassWriter writer = new ClassWriter(reader, ClassWriter.COMPUTE_MAXS);
                boolean[] changed = {false};
                reader.accept(new ClassVisitor(Opcodes.ASM8, writer) {
                    public MethodVisitor visitMethod(int access, String method, String desc, String sig, String[] ex) {
                        var visitor = super.visitMethod(access, method, desc, sig, ex);
                        String op = operation(simple, method, desc);
                        if (op == null) return visitor;
                        changed[0] = true;
                        return new AdviceAdapter(Opcodes.ASM8, visitor, access, method, desc) {
                            private int slot;
                            protected void onMethodEnter() {
                                visitLdcInsn(op);
                                visitMethodInsn(INVOKESTATIC, "wrb/probe/SyncProbe", "begin",
                                        "(Ljava/lang/String;)Ljava/lang/Object;", false);
                                slot = newLocal(Type.getType(Object.class));
                                storeLocal(slot);
                            }
                            protected void onMethodExit(int opcode) {
                                if (opcode == ATHROW) return;
                                loadLocal(slot);
                                visitMethodInsn(INVOKESTATIC, "wrb/probe/SyncProbe", "end",
                                        "(Ljava/lang/Object;)V", false);
                            }
                        };
                    }
                }, ClassReader.EXPAND_FRAMES);
                return changed[0] ? writer.toByteArray() : null;
            }
        });
    }
    private static String operation(String owner, String method, String desc) {
        int args = Type.getArgumentTypes(desc).length;
        return switch (owner) {
            case "MinecraftServer" -> (method.equals("tickServer") || method.equals("m_5705_"))
                    && desc.equals("(Ljava/util/function/BooleanSupplier;)V") ? "server.tick" : null;
            case "BlueprintProgressionSyncScheduler" -> (method.equals("markDirty") || method.equals("markKnowledgeDirty"))
                    && !desc.contains("java/util/UUID") ? "request." + method : method.equals("flush") ? "scheduler.flush" : null;
            case "ResearchPointAwardEvents" -> method.equals("onAdvancementProgressed") ? "event.advancement" : null;
            case "NetworkHandler" -> switch (method) {
                case "syncPlayerPointBalance", "syncPlayerProgressionData", "sendPlayerProgressionData", "sendJournalData" -> "network." + method;
                default -> method.startsWith("lambda$sendJournalData$") && desc.endsWith("/SyncResearchTreePacket;)V")
                        ? "dispatch.treeChunk" : null;
            };
            case "BlueprintJournalBuilder" -> method.equals("build") && args == 9 ? "build.journal" : null;
            case "ResearchTreeBuilder" -> method.equals("buildPublication") && (args == 9 || (args == 8 && !neo())) ? "build.tree" : null;
            case "ResearchBenchMenu" -> method.equals("refreshAuthoritativePreview") ? "menu.refreshBench" : null;
            case "SyncResearchTreePacket" -> method.equals("toBytes") && args == 1 ? "encode.treeChunk" : null;
            default -> null;
        };
    }
    private static boolean neo() {
        return Boolean.getBoolean("wrb.probe.neo");
    }
}
