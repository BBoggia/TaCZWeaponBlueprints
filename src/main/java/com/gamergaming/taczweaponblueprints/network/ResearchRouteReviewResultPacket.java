package com.gamergaming.taczweaponblueprints.network;

import java.util.Optional;
import java.util.ArrayList;
import com.gamergaming.taczweaponblueprints.progression.ResearchStepCost;
import com.gamergaming.taczweaponblueprints.resource.research.BlueprintResearchCost;
import com.gamergaming.taczweaponblueprints.menu.ResearchBenchMenu;
import net.minecraft.network.FriendlyByteBuf;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;

/** Bounded guidance payload paired with the exact selected quote request. */
public record ResearchRouteReviewResultPacket(ResearchRouteReviewRequestPacket request,
        ResearchBenchMenu.GuidanceResult result) implements CustomPacketPayload {
    public static final Type<ResearchRouteReviewResultPacket> TYPE = new Type<>(
            com.gamergaming.taczweaponblueprints.TaCZWeaponBlueprints.loc("research_route_review_result"));
    public static final StreamCodec<RegistryFriendlyByteBuf, ResearchRouteReviewResultPacket> STREAM_CODEC =
            StreamCodec.ofMember(ResearchRouteReviewResultPacket::toBytes, ResearchRouteReviewResultPacket::new);

    @Override
    public Type<ResearchRouteReviewResultPacket> type() { return TYPE; }

    public ResearchRouteReviewResultPacket {
        if (request == null || result == null || result.snapshot().filter(s -> !s.targetId().equals(request.targetId())).isPresent())
            throw new IllegalArgumentException("invalid route review response");
    }
    public ResearchRouteReviewResultPacket(FriendlyByteBuf b) { this(new ResearchRouteReviewRequestPacket(b), readResult(b)); }
    private static ResearchBenchMenu.GuidanceResult readResult(FriendlyByteBuf b) {
        int ordinal = b.readVarInt(); var codes = ResearchBenchMenu.GuidanceResultCode.values();
        if (ordinal < 0 || ordinal >= codes.length) throw new IllegalArgumentException("invalid review result code");
        var code = codes[ordinal];
        if (code != ResearchBenchMenu.GuidanceResultCode.SUCCESS)
            return new ResearchBenchMenu.GuidanceResult(code, Optional.empty());
        var snapshot = ResearchGuidanceResultPacket.readSnapshot(b);
        int count = b.readVarInt();
        if (count != 0 && count != snapshot.purchaseIds().size()) throw new IllegalArgumentException("Invalid review length");
        var steps = new ArrayList<ResearchStepCost>();
        for (int i = 0; i < count; i++) {
            int points = b.readVarInt(), size = b.readVarInt();
            if (size < 0 || size > BlueprintResearchCost.MAX_INGREDIENT_TYPES)
                throw new IllegalArgumentException("Invalid step materials");
            var parts = new ArrayList<ResearchStepCost.Part>();
            for (int j = 0; j < size; j++) parts.add(new ResearchStepCost.Part(b.readVarInt(), b.readVarInt()));
            steps.add(new ResearchStepCost(points, parts));
        }
        return new ResearchBenchMenu.GuidanceResult(code, Optional.of(snapshot), steps);
    }
    public void toBytes(FriendlyByteBuf b) {
        request.toBytes(b); b.writeVarInt(result.code().ordinal());
        result.snapshot().ifPresent(s -> {
            ResearchGuidanceResultPacket.writeSnapshot(b,s);
            b.writeVarInt(result.steps().size());
            for (var step : result.steps()) {
                b.writeVarInt(step.points()).writeVarInt(step.materials().size());
                for (var part : step.materials()) b.writeVarInt(part.index()).writeVarInt(part.units());
            }
        });
    }
    public void handle(IPayloadContext context) {
        context.enqueueWork(() -> Client.receive(this));
    }

    private static final class Client {
        static void receive(ResearchRouteReviewResultPacket packet) {
            var mc = net.minecraft.client.Minecraft.getInstance();
            if (mc.player != null && mc.player.containerMenu.containerId == packet.request().containerId()
                    && mc.screen instanceof com.gamergaming.taczweaponblueprints.client.TechTreeSheetScreen screen)
                screen.acceptRouteReview(packet);
        }
    }
}
