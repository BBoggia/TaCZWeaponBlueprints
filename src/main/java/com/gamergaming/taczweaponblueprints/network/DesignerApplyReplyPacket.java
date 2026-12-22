package com.gamergaming.taczweaponblueprints.network;

import com.gamergaming.taczweaponblueprints.research.designer.DesignerApply;
import com.gamergaming.taczweaponblueprints.research.designer.DesignerApply.*;
import net.minecraft.network.FriendlyByteBuf;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;

public record DesignerApplyReplyPacket(Reply reply) implements CustomPacketPayload {
    public static final Type<DesignerApplyReplyPacket> TYPE = new Type<>(
            com.gamergaming.taczweaponblueprints.TaCZWeaponBlueprints.loc("designer_apply_reply"));
    public static final StreamCodec<RegistryFriendlyByteBuf, DesignerApplyReplyPacket> STREAM_CODEC =
            StreamCodec.ofMember(DesignerApplyReplyPacket::toBytes, DesignerApplyReplyPacket::new);

    @Override
    public Type<DesignerApplyReplyPacket> type() { return TYPE; }

    public DesignerApplyReplyPacket(FriendlyByteBuf b){this(new Reply(b));}
    public void toBytes(FriendlyByteBuf b){reply.write(b);}
    public void handle(IPayloadContext context) {
        new ClientHandler().handle(context);
    }

    /** Loaded only when this clientbound payload is handled, never during server registration. */
    @net.neoforged.api.distmarker.OnlyIn(net.neoforged.api.distmarker.Dist.CLIENT)
    private final class ClientHandler {
        void handle(IPayloadContext supplier) {
            var context=supplier;context.enqueueWork(()-> com.gamergaming.taczweaponblueprints.client.designer.DesignerApplyScreen.accept(reply));
        }
    }
}
