package com.gamergaming.taczweaponblueprints.network;

import static org.junit.jupiter.api.Assertions.*;
import java.util.*;
import com.gamergaming.taczweaponblueprints.compat.fzzy_config.BlueprintConfig;
import com.gamergaming.taczweaponblueprints.settings.*;
import io.netty.buffer.Unpooled;
import net.minecraft.core.RegistryAccess;
import net.minecraft.network.RegistryFriendlyByteBuf;
import org.junit.jupiter.api.Test;

class SettingsPacketTest {
    private RegistryFriendlyByteBuf buffer() { return new RegistryFriendlyByteBuf(Unpooled.buffer(), RegistryAccess.EMPTY); }
    @Test void requestsAndAuthoritativeRepliesRetainCorrelationAndValues() {
        var session = UUID.randomUUID();
        var plan = new SettingsChangePlan(session, "abc", Map.of("enableResearch", SettingsValues.bool(false),
                "exactCraftingOverrides", SettingsValues.canonical("value = { \"missing:gun\" = \"DISABLED\" }")));
        var b = buffer();
        try {
            for (var packet : List.of(new SettingsRequestPacket(UUID.randomUUID(), SettingsRequestPacket.Action.OPEN, null),
                    new SettingsRequestPacket(UUID.randomUUID(), SettingsRequestPacket.Action.APPLY, plan))) {
                SettingsRequestPacket.STREAM_CODEC.encode(b, packet);
                assertEquals(packet, SettingsRequestPacket.STREAM_CODEC.decode(b)); assertEquals(0, b.readableBytes());
            }
            var snapshot = new SettingsSnapshot(session, "abc", true, FzzySettingsAdapter.capture(new BlueprintConfig()),
                    SettingsPresentation.Profile.unavailable("example:missing"));
            for (var status : SettingsTransaction.Status.values()) {
                var reply = new SettingsReplyPacket(UUID.randomUUID(), status, snapshot);
                SettingsReplyPacket.STREAM_CODEC.encode(b, reply);
                assertEquals(reply, SettingsReplyPacket.STREAM_CODEC.decode(b)); assertEquals(0, b.readableBytes());
            }
            var empty = new SettingsReplyPacket(UUID.randomUUID(), SettingsTransaction.Status.UNAVAILABLE, null);
            SettingsReplyPacket.STREAM_CODEC.encode(b, empty); assertEquals(empty, SettingsReplyPacket.STREAM_CODEC.decode(b));
        } finally { b.release(); }
    }
    @Test void onlyOperatorsReceiveBoundedProfileChoicesAndManualEntryStaysInTheDraft() {
        var config = new BlueprintConfig();
        var baseline = FzzySettingsAdapter.capture(config);
        var profile = SettingsPresentation.Profile.unavailable("test:current");
        var settings = new SettingsSnapshot(UUID.randomUUID(), "abc", true, baseline, profile);
        var list = new SettingsProfiles(List.of(new SettingsProfiles.Choice("test:custom", "My tree")),
                false, true, "test:previous", "test:tree",
                com.gamergaming.taczweaponblueprints.resource.research.ResearchProfileStatus.State.READY,
                com.gamergaming.taczweaponblueprints.villager.stock.StockReloadBarrier.Outcome.RETAINED);
        assertThrows(IllegalArgumentException.class, () ->
                new SettingsSnapshot(UUID.randomUUID(), "abc", false, baseline, profile).withProfiles(list));
        var reply = new SettingsReplyPacket(UUID.randomUUID(), SettingsTransaction.Status.READY, settings.withProfiles(list));
        var b = buffer();
        try {
            SettingsReplyPacket.STREAM_CODEC.encode(b, reply);
            assertEquals(reply, SettingsReplyPacket.STREAM_CODEC.decode(b));
            assertEquals(0, b.readableBytes());
        } finally { b.release(); }
        var draft = new SettingsEditSession(reply.snapshot());
        draft.setProfile("test:custom");
        assertEquals("test:custom", SettingsValues.scalar(draft.preview().get(SettingsProfiles.FIELD)));
        draft.setProfile("test:staged");
        assertEquals("test:staged", SettingsValues.scalar(draft.preview().get(SettingsProfiles.FIELD)));
        for (String bad : List.of("", "bad", ":empty", "bad:CAPITALS", "a:" + "a".repeat(255), "a:b\"\nkey=true"))
            assertThrows(IllegalArgumentException.class, () -> draft.setProfile(bad));
        assertEquals(baseline, FzzySettingsAdapter.capture(config));
        draft.freeze();
        assertThrows(IllegalStateException.class, () -> draft.setProfile("test:custom"));
        assertTrue(list.fit(0).truncated());
        assertTrue(list.fit(0).choices().isEmpty());
    }

    @Test void choiceBudgetPreservesSettingsForLargeCatalogs() {
        var entries = java.util.stream.IntStream.range(0, SettingsProfiles.MAX_CHOICES)
                .mapToObj(i -> new SettingsProfiles.Choice("test:profile_" + i, "界".repeat(80))).toList();
        var list = new SettingsProfiles(entries, false, true, "", "",
                com.gamergaming.taczweaponblueprints.resource.research.ResearchProfileStatus.State.NO_TREE,
                com.gamergaming.taczweaponblueprints.villager.stock.StockReloadBarrier.Outcome.CURRENT);
        var values = new LinkedHashMap<>(FzzySettingsAdapter.capture(new BlueprintConfig()));
        values.put("startingBlueprints", "x".repeat(160000));
        var settings = new SettingsSnapshot(UUID.randomUUID(), "abc", true, values, SettingsPresentation.Profile.unavailable("test:id"));
        var trimmed = SettingsReplyPacket.withChoices(settings, list);
        assertTrue(trimmed.profiles().orElseThrow().truncated());
        assertEquals(values, trimmed.values());
        var packet = new SettingsReplyPacket(UUID.randomUUID(), SettingsTransaction.Status.READY, trimmed);
        var b = buffer();
        try {
            SettingsReplyPacket.STREAM_CODEC.encode(b, packet);
            assertTrue(b.readableBytes() <= SettingsReplyPacket.MAX_BYTES);
            assertEquals(packet, SettingsReplyPacket.STREAM_CODEC.decode(b));
        } finally { b.release(); }
        assertThrows(IllegalArgumentException.class, () -> new SettingsProfiles.Choice("no_namespace", "x"));
        assertThrows(IllegalArgumentException.class, () -> new SettingsProfiles(List.of(entries.getFirst(), entries.getFirst()),
                false, true, "", "", list.state(), list.reload()));
    }

    @Test void duplicateFieldsAndExcessiveCountsAreRejected() {
        for (int count : List.of(-1, 129, 2)) {
            var b = buffer();
            try {
                b.writeUUID(UUID.randomUUID()); b.writeEnum(SettingsRequestPacket.Action.APPLY);
                b.writeUUID(UUID.randomUUID()); b.writeUtf("abc"); b.writeVarInt(count);
                if (count == 2) for (int i = 0; i < 2; i++) { b.writeUtf("enableResearch"); b.writeUtf("value = false"); }
                assertThrows(IllegalArgumentException.class, () -> SettingsRequestPacket.STREAM_CODEC.decode(b));
            } finally { b.release(); }
        }
    }
    @Test void byteBudgetsAccountForMultibyteTextAndBoundInboundAllocation() {
        assertFalse(SettingsRequestPacket.mapFits(Map.of("startingBlueprints", "界".repeat(9000)), SettingsRequestPacket.MAX_BYTES));
        var b = buffer();
        try {
            b.writeZero(SettingsRequestPacket.MAX_BYTES + 1);
            assertThrows(IllegalArgumentException.class, () -> SettingsRequestPacket.STREAM_CODEC.decode(b));
            b.clear(); b.writeZero(SettingsReplyPacket.MAX_BYTES + 1);
            assertThrows(IllegalArgumentException.class, () -> SettingsReplyPacket.STREAM_CODEC.decode(b));
        } finally { b.release(); }
    }
    @Test void lanSyncRequiresOneCompleteBoundedConfig() {
        var values = FzzySettingsAdapter.capture(new BlueprintConfig());
        var packet = new SettingsConfigSyncPacket(values); var b = buffer();
        try {
            SettingsConfigSyncPacket.STREAM_CODEC.encode(b, packet);
            assertEquals(packet, SettingsConfigSyncPacket.STREAM_CODEC.decode(b));
            assertEquals(0, b.readableBytes());
            b.clear(); b.writeZero(SettingsReplyPacket.MAX_BYTES + 1);
            assertThrows(IllegalArgumentException.class, () -> SettingsConfigSyncPacket.STREAM_CODEC.decode(b));
        } finally { b.release(); }
        assertThrows(IllegalArgumentException.class, () -> new SettingsConfigSyncPacket(Map.of()));
        var oversized = new HashMap<>(values); oversized.put("startingBlueprints", "界".repeat(70000));
        assertThrows(IllegalArgumentException.class, () -> new SettingsConfigSyncPacket(oversized));
    }
}
