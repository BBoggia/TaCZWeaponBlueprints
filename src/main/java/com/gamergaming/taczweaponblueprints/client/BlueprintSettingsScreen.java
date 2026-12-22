package com.gamergaming.taczweaponblueprints.client;

import me.fzzyhmstrs.fzzy_config.api.ConfigApiJava;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/** Direct entry for Quick Play launches which skip Fzzy's title-screen registration. */
public final class BlueprintSettingsScreen extends Screen {
    private final Screen parent;

    public BlueprintSettingsScreen(Screen parent) {
        super(Component.translatable("gui.taczweaponblueprints.designer.library.settings"));
        this.parent = parent;
    }

    @Override protected void init() {
        category("research_tree_client", height / 2 - 34);
        category("blueprint", height / 2 - 10);
        addRenderableWidget(Button.builder(Component.translatable("gui.back"), b -> onClose())
                .bounds(width / 2 - 100, height / 2 + 22, 200, 20).build());
    }

    private void category(String path, int y) {
        addRenderableWidget(Button.builder(Component.translatable("config.taczweaponblueprints." + path),
                b -> ConfigApiJava.INSTANCE.openScreen("taczweaponblueprints." + path))
                .bounds(width / 2 - 100, y, 200, 20).build());
    }

    @Override public void onClose() { minecraft.setScreen(parent); }

    @Override public void render(GuiGraphics graphics, int x, int y, float delta) {
        renderBackground(graphics);
        super.render(graphics, x, y, delta);
        graphics.drawCenteredString(font, title, width / 2, height / 2 - 58, 0xFFFFFF);
    }
}
