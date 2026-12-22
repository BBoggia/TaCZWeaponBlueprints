package com.gamergaming.taczweaponblueprints.network;

import java.util.*;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.network.NetworkEvent;

public record ProjectQuery(UUID view, int container, long generation, int sequence,
        Action action, String node, UUID token, int baseSequence) {

    public enum Action { LIST, INSPECT, CONFIRM }
    public static final UUID NONE = new UUID(0, 0);

    public ProjectQuery(UUID view, int container, long generation, int sequence,
            Action action, String node, UUID token) {
        this(view,container,generation,sequence,action,node,token,0);
    }

    public ProjectQuery {
        if (baseSequence < 0 || baseSequence >= sequence
                || baseSequence != 0 && (action != Action.LIST || container < 0))
            throw new IllegalArgumentException("Invalid research map base");
        var id = ResourceLocation.tryParse(node);
        if (view.equals(NONE) || generation == Long.MIN_VALUE || container == -1 && action != Action.LIST || container < -1 || sequence < 1 || node.length() > 256
                || (action == Action.LIST ? !node.isEmpty() : id == null || id.getPath().isEmpty() || !id.toString().equals(node))
                || (action == Action.CONFIRM) == token.equals(NONE))
            throw new IllegalArgumentException("Invalid project request");
    }

    public ProjectQuery(FriendlyByteBuf buf) {
        this(buf.readUUID(), buf.readVarInt(), buf.readLong(), buf.readVarInt(),
                buf.readEnum(Action.class), buf.readUtf(256), buf.readUUID(), buf.readVarInt());
    }

    public void toBytes(FriendlyByteBuf buf) {
        buf.writeUUID(view).writeVarInt(container).writeLong(generation);
        buf.writeVarInt(sequence).writeEnum(action).writeUtf(node, 256).writeUUID(token).writeVarInt(baseSequence);
    }

    public void handle(java.util.function.Supplier<NetworkEvent.Context> supplier) {
        var context = supplier.get();
        var player = context.getSender();
        context.enqueueWork(() -> ProjectExchange.handle(player, this));
        context.setPacketHandled(true);
    }

}
