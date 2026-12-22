package com.gamergaming.taczweaponblueprints.network;

import com.gamergaming.taczweaponblueprints.research.designer.DesignerApply;
import com.gamergaming.taczweaponblueprints.research.designer.DesignerApply.*;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.network.NetworkEvent;

public record DesignerApplyReplyPacket(Reply reply) {
    public DesignerApplyReplyPacket(FriendlyByteBuf b){this(new Reply(b));}
    public void toBytes(FriendlyByteBuf b){reply.write(b);}
    public void handle(java.util.function.Supplier<NetworkEvent.Context> supplier){
        var context=supplier.get();context.enqueueWork(()-> net.minecraftforge.fml.DistExecutor.unsafeRunWhenOn(net.minecraftforge.api.distmarker.Dist.CLIENT,
                () -> () -> com.gamergaming.taczweaponblueprints.client.designer.DesignerApplyScreen.accept(reply)));
        context.setPacketHandled(true);
    }
}
