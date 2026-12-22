package com.gamergaming.taczweaponblueprints.progression.project;

import java.util.*;
import com.gamergaming.taczweaponblueprints.init.ModItems;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.world.level.Level;

public final class ResearchDocumentItem extends Item {
    private static final String KEY = "taczweaponblueprints:document";
    public ResearchDocumentItem() { super(new Properties().stacksTo(1)); }

    static ItemStack create(UUID ticket) {
        var item = new ItemStack(ModItems.RESEARCH_DOCUMENT.get());
        net.minecraft.world.item.component.CustomData.update(net.minecraft.core.component.DataComponents.CUSTOM_DATA,
                item, tag -> put(tag, ticket));
        return item;
    }

    private static void put(CompoundTag tag, UUID ticket) {
        var document = new CompoundTag();
        document.putInt("Format", 1);
        document.putUUID("Ticket", ticket);
        tag.put(KEY, document);
    }

    static Optional<UUID> ticket(ItemStack item) {
        if (!(item.getItem() instanceof ResearchDocumentItem) || item.getCount() != 1) return Optional.empty();
        var root = item.getOrDefault(net.minecraft.core.component.DataComponents.CUSTOM_DATA,
                net.minecraft.world.item.component.CustomData.EMPTY).copyTag();
        if (root == null) return Optional.empty();
        var document = root.getCompound(KEY);
        return document.size() == 2 && document.contains("Format", net.minecraft.nbt.Tag.TAG_INT)
                && document.getInt("Format") == 1 && document.hasUUID("Ticket")
                ? Optional.of(document.getUUID("Ticket")) : Optional.empty();
    }

    @Override public void appendHoverText(ItemStack stack, Item.TooltipContext context,
            List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("item.taczweaponblueprints.research_document.hint"));
    }

    @Override public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        if (player instanceof ServerPlayer server) {
            var result = ProjectService.study(server, hand);
            player.displayClientMessage(Component.translatable("item.taczweaponblueprints.research_document." + result), false);
            if (!result.equals("learned")) return InteractionResultHolder.fail(player.getItemInHand(hand));
        }
        return InteractionResultHolder.sidedSuccess(player.getItemInHand(hand), level.isClientSide);
    }
}
