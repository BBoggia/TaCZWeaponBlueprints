package com.gamergaming.taczweaponblueprints.client;

import java.util.*;
import com.gamergaming.taczweaponblueprints.network.*;
import com.gamergaming.taczweaponblueprints.network.ProjectPage.*;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;

/** Routes published map pages to the current viewer. No screen or inventory is retained. */
public final class ResearchMapPublication {
    private ResearchMapPublication() {}
    private static final String KEY = "gui.taczweaponblueprints.projects.";
    static UUID disclosure() { return ClientResearchState.mapMode().disclosure(); }

    static Component label(String key) { return Component.translatable(KEY+key); }
    static boolean announced() {
        long generation = ClientResearchState.mapMode().generation();
        return generation != Long.MIN_VALUE && generation == ClientResearchState.publication().generation();
    }
    static boolean enabled() { return ClientResearchState.mapMode().typed() && announced(); }

    static boolean retainsDrawing(ResearchMapSession map) {
        long published = ClientResearchState.publication().generation();
        var mode = ClientResearchState.mapMode();
        return mode.typed() && mode.generation() > published && map.generation() == published
                && map.compatible(mode.disclosure());
    }

    static Component waitingMessage(int ticks) {
        return label(ticks < 100 ? "loading" : "sync_failed");
    }
    static void send(ProjectQuery packet) {
        net.neoforged.neoforge.network.PacketDistributor.sendToServer(packet);
    }

    public static void receive(ProjectPage page) {
        if (page.status().announcement()) {
            ClientResearchState.announce(new ClientResearchState.MapMode(page.generation(),
                    page.status() == Status.TYPED, page.view()));
        } else if (Minecraft.getInstance().screen instanceof TechTreeSheetScreen sheet) {
            sheet.receiveMap(page);
        }
    }
}
