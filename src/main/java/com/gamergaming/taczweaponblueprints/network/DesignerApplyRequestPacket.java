package com.gamergaming.taczweaponblueprints.network;

import com.gamergaming.taczweaponblueprints.research.designer.DesignerApply.*;
import net.minecraft.network.FriendlyByteBuf;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;

public record DesignerApplyRequestPacket(Request request) implements CustomPacketPayload {
    public static final Type<DesignerApplyRequestPacket> TYPE = new Type<>(
            com.gamergaming.taczweaponblueprints.TaCZWeaponBlueprints.loc("designer_apply_request"));
    public static final StreamCodec<RegistryFriendlyByteBuf, DesignerApplyRequestPacket> STREAM_CODEC =
            StreamCodec.ofMember(DesignerApplyRequestPacket::toBytes, DesignerApplyRequestPacket::new);

    @Override
    public Type<DesignerApplyRequestPacket> type() { return TYPE; }

    public DesignerApplyRequestPacket(FriendlyByteBuf b){this(new Request(b));}
    public void toBytes(FriendlyByteBuf b){request.write(b);}
    public void handle(IPayloadContext supplier){
        var context=supplier;context.enqueueWork(()->{
            var player=NetworkHandler.sender(context);if(player!=null) com.gamergaming.taczweaponblueprints.research.designer.server.DesignerDeployment.handle(player,request);
        });
    }
}
