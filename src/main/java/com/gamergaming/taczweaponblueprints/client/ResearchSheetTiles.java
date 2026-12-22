package com.gamergaming.taczweaponblueprints.client;

import com.gamergaming.taczweaponblueprints.client.ui.UiSheet;
import com.gamergaming.taczweaponblueprints.client.ui.UiTheme;
import com.gamergaming.taczweaponblueprints.network.ProjectPage;
import com.gamergaming.taczweaponblueprints.progression.project.ProjectProgress;
import com.gamergaming.taczweaponblueprints.research.catalog.NodeRequirement;
import com.gamergaming.taczweaponblueprints.research.catalog.UnlockKey;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;

/** All art and state marks fit inside a fixed tile, including before the first quote. */
final class ResearchSheetTiles {
    private ResearchSheetTiles() {}

    static int accessLevel(int bench, boolean enforceTiers, boolean creative, boolean bypass) {
        return !enforceTiers || creative && bypass
                ? com.gamergaming.taczweaponblueprints.research.tree.ResearchTreeGraph.MAX_BENCH_TIER : bench;
    }

    static UiSheet.TileState state(ProjectPage.Tile tile, boolean payable, int bench, boolean blocked) {
        if (tile.state() == ProjectProgress.Status.COMPLETE) return UiSheet.TileState.LEARNED;
        if (payable) return UiSheet.TileState.READY;
        if (blocked || missingGate(tile)!=null || tile.tier() > bench || tile.state() == ProjectProgress.Status.UNAVAILABLE
                || tile.state() == ProjectProgress.Status.EXTERNAL) return UiSheet.TileState.LOCKED;
        return UiSheet.TileState.OPEN;
    }

    static ProjectPage.Link missingGate(ProjectPage.Tile tile) {
        for (var link : tile.links()) if (!link.met()
                && link.type()==NodeRequirement.Type.GATE) return link;
        return null;
    }

    static boolean confirmation(ProjectPage.Tile tile) {
        return tile.state() == ProjectProgress.Status.CONFIRM && !tile.rewards().isEmpty();
    }

    static void owner(GuiGraphics g, Font font, ResearchTreeNodeArt art, ResearchMapPresentation presentation,
            ProjectPage.Tile tile, UiSheet.TileState state, int x, int y, int w, int h, boolean mini) {
        boolean project = tile.kind() == ProjectPage.Kind.PROJECT;
        boolean milestone = tile.kind() == ProjectPage.Kind.MILESTONE;
        var icon = presentation.authored(tile);
        int left = x+3;
        int top = y+3;
        int known = 0;
        if (project) for (var reward : tile.rewards()) if (reward.known()) known++;
        String count = project && !mini ? known + "/" + tile.rewards().size() : "";
        int artWidth = mini ? w-5 : project ? Math.max(8,w-font.width(count)-10) : w-12;
        int artHeight = mini ? h-4 : 16;
        if (!mini && confirmation(tile)) {
            left += 6;
            artWidth = Math.max(8,artWidth-6);
        }
        if (mini) { left = x+1; top = y+2; }
        var area = new ResearchTreeScene.Bounds(left,top,artWidth,artHeight);
        if (milestone) {
            if (!mini && !icon.isEmpty()) {
                ResearchTreeNodeArt.renderItem(g,icon,new ResearchTreeScene.Bounds(x+9,top,16,16));
                flag(g,x+30,top+1,12);
            } else flag(g,x+(w-Math.min(artHeight,14))/2,top,Math.min(artHeight,14));
        } else if (!icon.isEmpty()) {
            ResearchTreeNodeArt.renderItem(g,icon,area);
        } else {
            var representative = tile.rewards().get(0);
            for (var candidate : tile.rewards()) {
                if (candidate.key().type()==UnlockKey.Type.BLUEPRINT || candidate.melee().isPresent()) {
                    representative = candidate;
                    break;
                }
            }
            reward(g,art,presentation,representative,area);
        }
        if (project) {
            // A stack tab survives even when the counter would be unreadable.
            g.fill(x+2,y,x+Math.min(w-2,12),y+2,UiTheme.MANILA);
            if (!mini) {
                int width = font.width(count);
                int right = x+w-3;
                g.fill(right-width-2,y+10,right+1,y+20,UiTheme.STEEL);
                g.drawString(font,count,right-width,y+11,UiTheme.MANILA,false);
            }
            if (known > 0 && known < tile.rewards().size()) {
                int filled = Math.max(1,Math.min(w-5,(w-4)*known/tile.rewards().size()));
                g.fill(x+2,y+h-2,x+w-2,y+h,UiTheme.STEEL);
                g.fill(x+2,y+h-2,x+2+filled,y+h,UiTheme.GREEN);
            }
        }
        if (!mini) {
            String title = presentation.title(tile);
            int room = w-6;
            String first = font.plainSubstrByWidth(title,room);
            String second = "";
            if (first.length()<title.length()) {
                int split = title.charAt(first.length())==' ' ? first.length() : first.lastIndexOf(' ');
                if (split>0) {
                    first = title.substring(0,split);
                    second = title.substring(split).stripLeading();
                } else {
                    // Keep the second word intact when the first one is wider than the tile.
                    int space = title.indexOf(' ');
                    first = font.plainSubstrByWidth(title,room-font.width("…"))+"…";
                    if (space>0) second = title.substring(space).stripLeading();
                }
            }
            if (font.width(second)>room) second = font.plainSubstrByWidth(second,room-font.width("…"))+"…";
            int color = UiSheet.tileText(state);
            g.drawString(font,first,x+(w-font.width(first))/2,y+(second.isEmpty()?25:21),color,false);
            if (!second.isEmpty()) g.drawString(font,second,x+(w-font.width(second))/2,y+30,color,false);
        }
    }

    static void reward(GuiGraphics g, ResearchTreeNodeArt art, ResearchMapPresentation presentation,
            ProjectPage.Reward reward, ResearchTreeScene.Bounds area) {
        if (reward.key().type()==UnlockKey.Type.BLUEPRINT && art.renderReward(g,reward.key().id(),area)) return;
        ResearchTreeNodeArt.renderItem(g,presentation.fallback(reward),area);
    }

    private static void flag(GuiGraphics g, int x, int y, int size) {
        g.fill(x,y,x+2,y+size,UiTheme.INK);
        g.fill(x+2,y,x+size,y+size/2,UiTheme.MANILA);
        g.fill(x+size/2,y+size/2,x+size,y+size/2+1,UiTheme.AMBER);
    }

    static void mark(GuiGraphics g, int x, int y, int w, int h, UiSheet.TileState state, boolean confirm) {
        boolean small = h < 22;
        int right = x+w-2, top = y+2;
        if (confirm) {
            // A bent return arrow denotes a final confirmation even before its price is known.
            int left = x+2;
            int color = state == UiSheet.TileState.READY ? UiTheme.AMBER_HIGHLIGHT : UiTheme.INK;
            g.fill(left,top,left+7,top+6,UiTheme.STEEL);
            g.fill(left+5,top+1,left+6,top+4,color);
            g.fill(left+1,top+3,left+6,top+4,color);
            g.fill(left+2,top+2,left+3,top+5,color);
        }
        if (state == UiSheet.TileState.OPEN || state == UiSheet.TileState.HIDDEN) return;
        g.fill(right-7,top,right,top+7,UiTheme.STEEL);
        if (state == UiSheet.TileState.LOCKED) {
            if (!small) UiSheet.padlock(g,right-7,top);
            else {
                g.renderOutline(right-5,top+1,3,4,UiTheme.INK);
                g.fill(right-6,top+3,right-1,top+6,UiTheme.INK);
            }
        } else if (state == UiSheet.TileState.READY) {
            g.fill(right-6,top+3,right-1,top+4,UiTheme.AMBER_HIGHLIGHT);
            g.fill(right-4,top+1,right-3,top+6,UiTheme.AMBER_HIGHLIGHT);
        } else UiSheet.check(g,right-7,top+1);
    }
}
