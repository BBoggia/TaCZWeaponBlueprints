package com.gamergaming.taczweaponblueprints.network;

import java.util.*;
import com.gamergaming.taczweaponblueprints.resource.research.ResearchProfileStatus;
import com.gamergaming.taczweaponblueprints.villager.stock.StockReloadBarrier.Outcome;
import com.gamergaming.taczweaponblueprints.settings.*;
import com.gamergaming.taczweaponblueprints.resource.research.BlueprintResearchProfile.DomainPolicy;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.neoforged.neoforge.network.handling.IPayloadContext;

public record SettingsReplyPacket(UUID request, SettingsTransaction.Status status, SettingsSnapshot snapshot) implements CustomPacketPayload {
    public static final int MAX_BYTES = 196_608;
    public static final Type<SettingsReplyPacket> TYPE = new Type<>(com.gamergaming.taczweaponblueprints.TaCZWeaponBlueprints.loc("settings_reply"));
    public static final StreamCodec<RegistryFriendlyByteBuf, SettingsReplyPacket> STREAM_CODEC = StreamCodec.ofMember(SettingsReplyPacket::write, SettingsReplyPacket::read);
    @Override public Type<SettingsReplyPacket> type() { return TYPE; }
    // Existing settings keep their entire budget. A large config can still use manual entry.
    private static int choiceBudget(SettingsSnapshot snapshot) {
        return (int) (MAX_BYTES - 2048L - Math.min(MAX_BYTES, SettingsRequestPacket.mapSize(snapshot.values())));
    }
    public static SettingsSnapshot withChoices(SettingsSnapshot snapshot, SettingsProfiles choices) {
        int budget = choiceBudget(snapshot);
        return budget < 0 ? snapshot : snapshot.withProfiles(choices.fit(budget));
    }
    public boolean withinLimit() {
        if (snapshot == null) return true;
        if (!SettingsRequestPacket.mapFits(snapshot.values(), MAX_BYTES - 1024)) return false;
        int budget = choiceBudget(snapshot);
        return snapshot.profiles().map(p -> budget >= 0 && p.fit(budget).equals(p)).orElse(true);
    }
    private static SettingsReplyPacket read(FriendlyByteBuf b) {
        if (b.readableBytes() > MAX_BYTES) throw new IllegalArgumentException("Settings snapshot too large");
        UUID request = b.readUUID(); var status = b.readEnum(SettingsTransaction.Status.class);
        SettingsSnapshot snapshot = null;
        if (b.readBoolean()) {
            UUID session = b.readUUID(); String revision = b.readUtf(64); boolean editable = b.readBoolean();
            var profile = new SettingsPresentation.Profile(b.readUtf(256), b.readBoolean(), domain(b), domain(b), domain(b));
            snapshot = new SettingsSnapshot(session, revision, editable, SettingsRequestPacket.readMap(b, MAX_BYTES), profile);
            if (b.readBoolean()) {
                if (!editable) throw new IllegalArgumentException("Unexpected profile list");
                snapshot = snapshot.withProfiles(readChoices(b));
            }
        }
        return new SettingsReplyPacket(request, status, snapshot);
    }
    private void write(FriendlyByteBuf b) {
        if (!withinLimit()) throw new IllegalArgumentException("Settings snapshot too large");
        b.writeUUID(request); b.writeEnum(status); b.writeBoolean(snapshot != null);
        if (snapshot == null) return;
        b.writeUUID(snapshot.session()); b.writeUtf(snapshot.revision(), 64); b.writeBoolean(snapshot.editable());
        var profile = snapshot.profile(); b.writeUtf(profile.id(), 256); b.writeBoolean(profile.available());
        domain(b, profile.weapons()); domain(b, profile.ammo()); domain(b, profile.attachments());
        SettingsRequestPacket.writeMap(b, snapshot.values());
        b.writeBoolean(snapshot.profiles().isPresent());
        snapshot.profiles().ifPresent(p -> {
            b.writeBoolean(p.truncated()); b.writeBoolean(p.loaded());
            b.writeUtf(p.previous(), 256); b.writeUtf(p.linkedTree(), 256);
            b.writeEnum(p.state()); b.writeEnum(p.reload());
            b.writeVarInt(p.choices().size());
            p.choices().forEach(c -> { b.writeUtf(c.id(), 256); b.writeUtf(c.title(), 80); });
        });
    }
    private static SettingsProfiles readChoices(FriendlyByteBuf b) {
        boolean truncated = b.readBoolean(), loaded = b.readBoolean();
        String previous = b.readUtf(256), tree = b.readUtf(256);
        var state = b.readEnum(ResearchProfileStatus.State.class);
        var reload = b.readEnum(Outcome.class);
        int count = b.readVarInt();
        if (count < 0 || count > SettingsProfiles.MAX_CHOICES) throw new IllegalArgumentException("Profile count");
        var choices = new ArrayList<SettingsProfiles.Choice>(count);
        for (int i = 0; i < count; i++) choices.add(new SettingsProfiles.Choice(b.readUtf(256), b.readUtf(80)));
        return new SettingsProfiles(choices, truncated, loaded, previous, tree, state, reload);
    }
    private static DomainPolicy domain(FriendlyByteBuf b) { return new DomainPolicy(b.readBoolean(), b.readBoolean()); }
    private static void domain(FriendlyByteBuf b, DomainPolicy value) { b.writeBoolean(value.treeEnabled()); b.writeBoolean(value.researchEnabled()); }
    public void handle(IPayloadContext context) { new ClientHandler().handle(context); }
    @net.neoforged.api.distmarker.OnlyIn(net.neoforged.api.distmarker.Dist.CLIENT)
    private final class ClientHandler {
        void handle(IPayloadContext context) { context.enqueueWork(() -> com.gamergaming.taczweaponblueprints.client.settings.ClientSettingsAccess.accept(SettingsReplyPacket.this)); }
    }
}
