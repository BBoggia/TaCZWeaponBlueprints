package com.gamergaming.taczweaponblueprints.research.designer.io;

import com.gamergaming.taczweaponblueprints.research.designer.DesignerJson;
import com.google.gson.JsonObject;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.file.*;
import java.nio.charset.StandardCharsets;
import java.util.UUID;
import static java.nio.file.LinkOption.NOFOLLOW_LINKS;
import static java.nio.file.StandardCopyOption.*;

/** Immutable revisions and one atomic pointer. The empty history means use the world's datapacks. */
public final class DesignerWorldHistory {
    public static final String BASE="datapacks";
    private final Path root;
    public DesignerWorldHistory(Path world) throws IOException {
        var real=world.toRealPath();
        root=real.resolve("taczweaponblueprints/designer");
        ResearchDesignerProjectStore.ensureDirectories(real,root);
    }
    private static String check(String id) throws IOException {
        if(!BASE.equals(id)&&!id.matches("[a-f0-9]{64}"))throw new IOException("Invalid tree revision");
        return id;
    }
    public String head() throws IOException {
        Path path=root.resolve("active");
        if(!Files.exists(path,NOFOLLOW_LINKS))return BASE;
        byte[] bytes=ResearchDesignerProjectStore.read(path,4096);
        String value=new String(bytes,StandardCharsets.US_ASCII);
        // A broken pointer can only be compared and reset, never used as a filename.
        return BASE.equals(value)||value.matches("[a-f0-9]{64}") ? value : "invalid-"+DesignerJson.digest(bytes);
    }
    public record Version(String previous,String title,JsonObject resources,String restoreChanges) {
        public Version(String previous,String title,JsonObject resources){this(previous,title,resources,"");}
    }
    public Version read(String id) throws IOException {
        if(BASE.equals(id))return new Version(BASE,"World datapacks",null);
        byte[] bytes=ResearchDesignerProjectStore.read(root.resolve(check(id)+".json"),DesignerJson.RECOVERY_BYTES);
        if(!id.equals(DesignerJson.digest(bytes)))throw new IOException("Damaged tree revision");
        var json=DesignerJson.parse(bytes,DesignerJson.RECOVERY_BYTES);
        if(DesignerJson.integer(json.get("format"))!=1)throw new IOException("Unsupported tree revision");
        return new Version(check(json.get("previous").getAsString()),json.get("title").getAsString(),
                java.util.Objects.requireNonNull(json.getAsJsonObject("resources")),
                json.has("restore_changes")?json.get("restore_changes").getAsString():"");
    }
    public String stage(Version version) throws IOException {
        var doc=new JsonObject();
        doc.addProperty("format",1);
        doc.addProperty("previous",check(version.previous()));
        doc.addProperty("title",version.title());
        doc.add("resources",version.resources());
        if(!version.restoreChanges().isEmpty())doc.addProperty("restore_changes",version.restoreChanges());
        var bytes=DesignerJson.bytes(doc,DesignerJson.RECOVERY_BYTES);
        String id=DesignerJson.digest(bytes);
        var file=root.resolve(id+".json");
        if(!Files.exists(file,NOFOLLOW_LINKS))write(file,bytes);
        read(id);
        return id;
    }
    public void activate(String expected,String next) throws IOException {
        read(next);
        activateVerified(expected,next);
    }
    /** The worker already verified the immutable revision. Only switch the small pointer here. */
    public void activateVerified(String expected,String next) throws IOException {
        check(next);
        if(!head().equals(expected))throw new IOException("World tree changed. Review again.");
        write(root.resolve("active"),next.getBytes(StandardCharsets.US_ASCII));
    }
    private void write(Path target,byte[] bytes) throws IOException {
        ResearchDesignerProjectStore.ensureDirectories(root.getRoot(),root);
        var temp=root.resolve(UUID.randomUUID()+".tmp");
        try {
            try(var out=FileChannel.open(temp,StandardOpenOption.CREATE_NEW,StandardOpenOption.WRITE)){
                var buffer=ByteBuffer.wrap(bytes);
                while(buffer.hasRemaining())out.write(buffer);
                out.force(true);
            }
            Files.move(temp,target,ATOMIC_MOVE,REPLACE_EXISTING);
        } finally {Files.deleteIfExists(temp);}
    }
}
