package com.gamergaming.taczweaponblueprints.item;

import java.util.List;
import com.gamergaming.taczweaponblueprints.block.BlueprintRecyclerBlock;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;

/** Reads tier identity from its block so inventory and placed station cannot disagree. */
public final class BlueprintAnalyzerItem extends BlockItem {
    public BlueprintAnalyzerItem(Block block, Properties properties) {
        super(block, properties);
        if (!(block instanceof BlueprintRecyclerBlock)) {
            throw new IllegalArgumentException("Blueprint Analyzer item requires an Analyzer block");
        }
    }

    // The model and existing saves keep the root on the right. Anchor the left half
    // at the player's chosen position and let vanilla validate the actual root.
    @Override
    public BlockPlaceContext updatePlacementContext(BlockPlaceContext context) {
        var root = context.getClickedPos().relative(context.getHorizontalDirection().getClockWise());
        var shifted = BlockPlaceContext.at(context, root, context.getClickedFace());
        // A blocked root would redirect the context to the next block on that face.
        if (!root.equals(shifted.getClickedPos()) || !shifted.canPlace()) return null;
        var player = context.getPlayer();
        return player == null || player.mayUseItemAt(root, shifted.getClickedFace(), shifted.getItemInHand())
                ? shifted : null;
    }

    @Override
    protected boolean placeBlock(BlockPlaceContext context, BlockState state) {
        return BlueprintRecyclerBlock.placeCompleteStructure(
                context.getLevel(), context.getClickedPos(), state);
    }

    @Override
    public void appendHoverText(ItemStack stack, Level level, List<Component> tooltip, TooltipFlag flag) {
        if (com.gamergaming.taczweaponblueprints.init.ModConfigs.BLUEPRINT.stationSetup().analyzer()
                == com.gamergaming.taczweaponblueprints.progression.StationSetup.AnalyzerMode.SINGLE)
            tooltip.add(Component.translatable("item.taczweaponblueprints.station.single").withStyle(ChatFormatting.GRAY));
        else tooltip.add(Component.translatable("item.taczweaponblueprints.blueprint_analyzer.tooltip.tier",
                ((BlueprintRecyclerBlock) getBlock()).tier().level()).withStyle(ChatFormatting.GRAY));
        super.appendHoverText(stack, level, tooltip, flag);
    }
}
