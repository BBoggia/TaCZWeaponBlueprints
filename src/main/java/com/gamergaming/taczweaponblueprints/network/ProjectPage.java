package com.gamergaming.taczweaponblueprints.network;

import java.util.*;
import com.gamergaming.taczweaponblueprints.progression.project.ProjectProgress;
import com.gamergaming.taczweaponblueprints.research.catalog.NodeRequirement;
import com.gamergaming.taczweaponblueprints.research.catalog.UnlockKey;
import com.gamergaming.taczweaponblueprints.research.tree.ResearchTechTreeContract.Domain;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;

public record ProjectPage(UUID view, int container, long generation, int sequence, int page, int pages,
        List<Tile> tiles, Status status, List<Detail> details, UUID token) implements CustomPacketPayload {
    public static final Type<ProjectPage> TYPE = new Type<>(
            com.gamergaming.taczweaponblueprints.TaCZWeaponBlueprints.loc("project_page"));
    public static final StreamCodec<RegistryFriendlyByteBuf, ProjectPage> STREAM_CODEC =
            StreamCodec.ofMember(ProjectPage::toBytes, ProjectPage::new);
    @Override public Type<ProjectPage> type() { return TYPE; }

    public static final int VERSION = 5;
    public static final int PAGE_SIZE = 8, DETAIL_SIZE = 256, MAX_DETAIL_PAGES = 32;
    public enum Status {
        CLASSIC, TYPED, LIST, PATCH, CURRENT, EMPTY, DISCOVER, LEARN, CONFIRM, PRINT, COPY, LEARN_DONE, PRINT_DONE, COPY_DONE,
        UNAVAILABLE, EXTERNAL, COMPLETE, PREREQUISITE, TIER, BLOCKED, LARGE, INVISIBLE, UNSUPPORTED, CHANGED,
        BUSY, PAYMENT, OUTPUT, CAPACITY;
        public boolean payable() { return this == LEARN || this == PRINT || this == COPY || this == CONFIRM; }
        public boolean receipt() { return this == LEARN_DONE || this == PRINT_DONE || this == COPY_DONE; }
        public boolean announcement() { return this == CLASSIC || this == TYPED; }
        public boolean rows() { return this == LIST || this == PATCH; }
        public boolean listing() { return rows() || this == CURRENT || this == EMPTY || this == DISCOVER; }
        public String key() { return name().toLowerCase(Locale.ROOT); }
    }

    public enum Kind { CLASSIC, INDIVIDUAL, PROJECT, MILESTONE }
    public enum Line { DESCRIPTION, PRICE, SAVING, STEP, MATERIAL, OPTION, CHOICE, FRAGMENTS, PAID, GRANTS }

    /** PRICE carries the action and balance, MATERIAL the reserved allocation, STEP actual partial credit. */
    public record Detail(Line type, String text, int number, int available, boolean partialCredit) {
        public Detail(Line type, String text, int number) { this(type, text, number, -1, false); }
        private static boolean counted(Line type) { return type == Line.PRICE || type == Line.MATERIAL; }
        public Detail {
            if (available < -1 || available != -1 && !counted(type) || type == Line.MATERIAL && available > number
                    || partialCredit && type != Line.STEP
                    || type == Line.PRICE && !text.isEmpty() && !Set.of("LEARN", "PRINT", "COPY").contains(text))
                throw new IllegalArgumentException("Invalid research quote");
            if (number < 0 || text.length() > 320) throw new IllegalArgumentException("Invalid research detail");
            if (type == Line.PAID || type == Line.STEP || type == Line.CHOICE || type == Line.FRAGMENTS) checkId(text);
            if (type == Line.CHOICE && number >= 64) throw new IllegalArgumentException("Invalid link index");
        }
        Detail(FriendlyByteBuf b) { this(b.readEnum(Line.class), b); }
        private Detail(Line type, FriendlyByteBuf b) {
            this(type, b.readUtf(320), b.readVarInt(), counted(type) ? b.readVarInt() : -1,
                    type == Line.STEP && b.readBoolean());
        }
        void write(FriendlyByteBuf b) {
            b.writeEnum(type).writeUtf(text,320).writeVarInt(number);
            if (counted(type)) b.writeVarInt(available);
            if (type == Line.STEP) b.writeBoolean(partialCredit);
        }
    }

    /** One bounded display selector per permission, independent of its knowledge key. */
    public enum OutputKind { NONE, MELEE, ITEM, VARIANT, TAG }
    public record Display(OutputKind kind, Optional<ResourceLocation> id) {
        public static final Display NONE = new Display(OutputKind.NONE, Optional.empty());
        public Display {
            if ((kind == OutputKind.NONE) != id.isEmpty())
                throw new IllegalArgumentException("Invalid output selector");
            id.ifPresent(value -> checkId(value.toString()));
        }
        static Display read(FriendlyByteBuf b) {
            int type = b.readUnsignedByte();
            if (type >= OutputKind.values().length) throw new IllegalArgumentException("Invalid output kind");
            return type == 0 ? NONE : new Display(OutputKind.values()[type], Optional.of(checkId(b.readUtf(256))));
        }
    }
    public record Reward(UnlockKey key, boolean known, boolean external, Display display) {
        public Reward(UnlockKey key, boolean known, boolean external, Optional<ResourceLocation> melee) {
            this(key,known,external,melee.isEmpty() ? Display.NONE : new Display(OutputKind.MELEE,melee));
        }
        public Optional<ResourceLocation> melee() {
            return display.kind()==OutputKind.MELEE ? display.id() : Optional.empty();
        }
        public Reward {
            checkId(key.id().toString());
            if (known && external || display.id().isPresent() && key.type() != UnlockKey.Type.PERMISSION)
                throw new IllegalArgumentException("Invalid research reward");
        }
        Reward(FriendlyByteBuf b) {
            this(new UnlockKey(b.readEnum(UnlockKey.Type.class), checkId(b.readUtf(256))),
                    b.readBoolean(), b.readBoolean(), Display.read(b));
        }
        void write(FriendlyByteBuf b) {
            b.writeEnum(key.type()).writeUtf(key.id().toString(),256);
            b.writeBoolean(known).writeBoolean(external).writeByte(display.kind().ordinal());
            display.id().ifPresent(id -> b.writeUtf(id.toString(),256));
        }
    }

    /** Group numbers are dense within the disclosed projection. Member indexes address the parent's rewards. */
    public record Link(int group, NodeRequirement.Type type, String parent, int member, boolean required, boolean met) {
        public Link {
            checkId(parent);
            boolean reward = type == NodeRequirement.Type.BLUEPRINT || type == NodeRequirement.Type.PERMISSION;
            if (group < 0 || group >= 64 || member < -1 || member >= 64 || reward != (member >= 0)
                    || type == NodeRequirement.Type.GATE && !required) throw new IllegalArgumentException("Invalid research link");
        }
        Link(FriendlyByteBuf b) {
            this(b.readVarInt(), b.readEnum(NodeRequirement.Type.class), b.readUtf(256), b.readVarInt(),
                    b.readBoolean(), b.readBoolean());
        }
        void write(FriendlyByteBuf b) {
            b.writeVarInt(group).writeEnum(type).writeUtf(parent,256).writeVarInt(member);
            b.writeBoolean(required).writeBoolean(met);
        }
    }

    public record Tile(String id, String title, String icon, Domain domain, String branch, int rank,
            Kind kind, ProjectProgress.Status state, int tier, List<Reward> rewards, List<Link> links) {
        public Tile {
            checkId(id);
            checkId(icon);
            if (kind != Kind.CLASSIC) checkId(branch);
            rewards = List.copyOf(rewards);
            links = List.copyOf(links);
            if (title.length() > 128 || branch.length() > 256 || rank < 0 || rank > 1_000_000
                    || tier < 1 || tier > 3 || rewards.size() > 64 || links.size() > 64
                    || (kind == Kind.MILESTONE) != rewards.isEmpty()
                    || kind == Kind.INDIVIDUAL && rewards.size() != 1
                    || kind == Kind.CLASSIC && (rewards.size()!=1 || !rewards.get(0).key().equals(UnlockKey.blueprint(checkId(id))))
                    || rewards.stream().map(Reward::key).distinct().count() != rewards.size()
                    || links.stream().distinct().count() != links.size())
                throw new IllegalArgumentException("Invalid research tile");
        }

        /** A patch may change knowledge, external eligibility and satisfied edges only. */
        public boolean sameStructure(Tile t) {
            if (!id.equals(t.id) || !title.equals(t.title) || !icon.equals(t.icon) || domain != t.domain
                    || !branch.equals(t.branch) || rank != t.rank || kind != t.kind || tier != t.tier
                    || rewards.size() != t.rewards.size() || links.size() != t.links.size()) return false;
            for (int i = 0; i < rewards.size(); i++) {
                var left = rewards.get(i);
                var right = t.rewards.get(i);
                if (!left.key().equals(right.key()) || !left.display().equals(right.display())) return false;
            }
            for (int i = 0; i < links.size(); i++) {
                var left = links.get(i);
                var right = t.links.get(i);
                if (left.group() != right.group() || left.type() != right.type() || left.member() != right.member()
                        || left.required() != right.required() || !left.parent().equals(right.parent())) return false;
            }
            return true;
        }

        Tile(FriendlyByteBuf b) {
            this(b.readUtf(256), b.readUtf(128), b.readUtf(256), b.readEnum(Domain.class), b.readUtf(256),
                    b.readVarInt(), b.readEnum(Kind.class), b.readEnum(ProjectProgress.Status.class), b.readVarInt(),
                    read(b,64,Reward::new), read(b,64,Link::new));
        }

        void write(FriendlyByteBuf b) {
            b.writeUtf(id,256).writeUtf(title,128).writeUtf(icon,256).writeEnum(domain).writeUtf(branch,256).writeVarInt(rank);
            b.writeEnum(kind).writeEnum(state).writeVarInt(tier);
            b.writeVarInt(rewards.size());
            rewards.forEach(reward -> reward.write(b));
            b.writeVarInt(links.size());
            links.forEach(link -> link.write(b));
        }
    }

    public ProjectPage {
        tiles = List.copyOf(tiles);
        details = List.copyOf(details);
        boolean last = page == pages - 1;
        if (container < -1 || sequence < 1 || generation == Long.MIN_VALUE || page < 0 || page >= pages
                || pages > (status.rows() ? 512 : MAX_DETAIL_PAGES)
                || (status == Status.CLASSIC) != view.equals(ProjectQuery.NONE)
                || status.announcement() && (container != -1 || sequence != 1)
                || container == -1 && !(status.announcement() || status.listing() || status == Status.BUSY || status == Status.CHANGED)
                || (status.rows()) != !tiles.isEmpty() || tiles.size() > PAGE_SIZE
                || status.rows() && !last && tiles.size() != PAGE_SIZE
                || (status.announcement() || status.listing()) && (!details.isEmpty() || !status.rows() && pages != 1)
                || status.receipt() && (pages != 1 || details.size() != 2
                        || details.get(0).type() != Line.PAID || details.get(1).type() != Line.GRANTS)
                || status == Status.BUSY && (pages != 1 || !details.isEmpty())
                || details.size() > DETAIL_SIZE || !last && !status.listing() && details.size()!=DETAIL_SIZE
                || (last && status.payable()) != !token.equals(ProjectQuery.NONE))
            throw new IllegalArgumentException("Invalid research page");
    }

    private static ResourceLocation checkId(String value) {
        var id = ResourceLocation.tryParse(value);
        if (id == null || id.getPath().isEmpty() || value.length() > 256 || !id.toString().equals(value))
            throw new IllegalArgumentException("Invalid research id");
        return id;
    }

    private static UUID header(FriendlyByteBuf b) {
        if (b.readableBytes() > BlueprintSyncLimits.MAX_CHUNK_BYTES || b.readVarInt() != VERSION)
            throw new IllegalArgumentException("Incompatible research page");
        return b.readUUID();
    }

    public ProjectPage(FriendlyByteBuf b) {
        this(header(b), b.readVarInt(), b.readLong(), b.readVarInt(), b.readVarInt(), b.readVarInt(),
                read(b,PAGE_SIZE,Tile::new), b.readEnum(Status.class), read(b,DETAIL_SIZE,Detail::new), b.readUUID());
    }

    private static <T> List<T> read(FriendlyByteBuf b, int limit, java.util.function.Function<FriendlyByteBuf,T> reader) {
        int size = b.readVarInt();
        if (size < 0 || size > limit) throw new IllegalArgumentException("Invalid research page length");
        var result = new ArrayList<T>(size);
        for (int i = 0; i < size; i++) result.add(reader.apply(b));
        return result;
    }

    public void toBytes(FriendlyByteBuf b) {
        int start = b.writerIndex();
        b.writeVarInt(VERSION).writeUUID(view).writeVarInt(container).writeLong(generation);
        b.writeVarInt(sequence).writeVarInt(page).writeVarInt(pages).writeVarInt(tiles.size());
        tiles.forEach(tile -> tile.write(b));
        b.writeEnum(status).writeVarInt(details.size());
        details.forEach(detail -> detail.write(b));
        b.writeUUID(token);
        if (b.writerIndex() - start > BlueprintSyncLimits.MAX_CHUNK_BYTES)
            throw new IllegalArgumentException("Research page exceeds transport limit");
    }

    public void handle(IPayloadContext context) {


        context.enqueueWork(() -> Client.receive(this));

    }

    private static final class Client {
        static void receive(ProjectPage page) {
            com.gamergaming.taczweaponblueprints.client.ResearchMapPublication.receive(page);
        }
    }
}
