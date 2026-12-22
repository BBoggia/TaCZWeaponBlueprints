package com.gamergaming.taczweaponblueprints.research.designer;

import java.io.ByteArrayOutputStream;
import java.util.UUID;
import net.minecraft.network.FriendlyByteBuf;

/** A bounded project upload. Review never mutates the world. Confirmation uses a server-issued nonce. */
public final class DesignerApply {
    private DesignerApply() {}
    public static final int CHUNK=24*1024;
    public enum Action { UPLOAD, RESTORE, CONFIRM, CANCEL, DATAPACKS }
    public enum Status { REVIEW, DONE, ERROR }
    public record Request(UUID id,Action action,int offset,int total,byte[] data) {
        public Request {
            if(action==Action.UPLOAD) {
                if(total<1 || total>DesignerJson.PROJECT_BYTES || offset<0 || offset>=total
                        || offset%CHUNK!=0 || data.length!=Math.min(total-offset,CHUNK))
                    throw new IllegalArgumentException("Invalid project chunk");
            } else if(offset!=0 || total!=0 || data.length!=0)throw new IllegalArgumentException("Unexpected project bytes");
        }
        public Request(UUID id,Action action){this(id,action,0,0,new byte[0]);}
        public Request(FriendlyByteBuf b){this(b.readUUID(),b.readEnum(Action.class),b.readVarInt(),b.readVarInt(),b.readByteArray(CHUNK));}
        public void write(FriendlyByteBuf b){b.writeUUID(id);b.writeEnum(action);b.writeVarInt(offset);b.writeVarInt(total);b.writeByteArray(data);}
    }
    public record Reply(UUID id,Status status,UUID token,String message) {
        public Reply(FriendlyByteBuf b){this(b.readUUID(),b.readEnum(Status.class),b.readUUID(),b.readUtf(1024));}
        public void write(FriendlyByteBuf b){b.writeUUID(id);b.writeEnum(status);b.writeUUID(token);b.writeUtf(message,1024);}
    }
    public static final class Upload {
        private final UUID id;
        private final int total;
        private final ByteArrayOutputStream bytes=new ByteArrayOutputStream();
        public Upload(Request first) { id=first.id(); total=first.total(); }
        public byte[] accept(Request r) {
            if(r.action()!=Action.UPLOAD || !id.equals(r.id()) || r.total()!=total || bytes.size()!=r.offset())
                throw new IllegalArgumentException("Interrupted upload. Review again.");
            bytes.writeBytes(r.data());
            return bytes.size()==total?bytes.toByteArray():null;
        }
    }
}
