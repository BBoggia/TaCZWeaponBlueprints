package com.gamergaming.taczweaponblueprints.network;

import com.gamergaming.taczweaponblueprints.research.designer.DesignerApply.*;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.network.NetworkEvent;

public record DesignerApplyRequestPacket(Request request) {
    public DesignerApplyRequestPacket(FriendlyByteBuf b){this(new Request(b));}
    public void toBytes(FriendlyByteBuf b){request.write(b);}
    public void handle(java.util.function.Supplier<NetworkEvent.Context> supplier){
        var context=supplier.get();context.enqueueWork(()->{
            var player=context.getSender();if(player!=null) com.gamergaming.taczweaponblueprints.research.designer.server.DesignerDeployment.handle(player,request);
        });context.setPacketHandled(true);
    }
}
