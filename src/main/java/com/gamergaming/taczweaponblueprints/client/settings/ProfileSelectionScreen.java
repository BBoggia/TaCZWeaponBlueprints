package com.gamergaming.taczweaponblueprints.client.settings;

import java.util.List;
import java.util.Locale;

import com.gamergaming.taczweaponblueprints.compat.fzzy_config.BlueprintConfig;
import com.gamergaming.taczweaponblueprints.settings.*;
import com.gamergaming.taczweaponblueprints.villager.stock.StockReloadBarrier.Outcome;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/** Operates only on the settings session that opened it. Choosing a row never applies a change. */
final class ProfileSelectionScreen extends Screen {
    private final Screen parent;
    private final SettingsEditSession session;
    private final SettingsProfiles profiles;
    private final String current, original;
    private final List<SettingsProfiles.Choice> choices;
    private String value;
    private EditBox input;
    private Button queue;
    private int left, span, page, pages;

    ProfileSelectionScreen(Screen parent, SettingsEditSession session) {
        super(text("title"));
        this.parent = parent;
        this.session = session;
        profiles = session.baseline().profiles().orElse(null);
        choices = profiles == null ? List.of() : profiles.choices();
        current = SettingsValues.scalar(session.baseline().values().get(SettingsProfiles.FIELD));
        value = original = SettingsValues.scalar(session.preview().get(SettingsProfiles.FIELD));
    }

    private static Component text(String key, Object... args) {
        return Component.translatable("settings.taczweaponblueprints.profiles." + key, args);
    }

    private boolean writable() {
        return session == ClientSettingsAccess.draft().orElse(null) && session.baseline().editable()
                && ClientSettingsAccess.status().orElse(null) == SettingsTransaction.Status.READY
                && !ClientSettingsAccess.pending() && !ClientSettingsAccess.needsReview();
    }

    private Button button(Component label, int x, int y, int width, Runnable action) {
        var widget = Button.builder(label, b -> action.run()).bounds(x, y, width, 20).build();
        widget.setTooltip(Tooltip.create(label));
        return addRenderableWidget(widget);
    }

    private void select(String id) {
        input.setValue(id);
        input.moveCursorToEnd(false);
        input.setHighlightPos(0);
        setFocused(input);
    }

    private boolean unlisted() {
        return profiles == null || !(profiles.listed(value) || current.equals(value) && profiles.loaded());
    }

    private void validateInput() {
        boolean valid = BlueprintConfig.validProfileId(value);
        queue.active = writable() && valid && !original.equals(value);
        queue.setMessage(text(valid && unlisted() ? "stage" : "queue"));
        queue.setTooltip(Tooltip.create(text("scope").copy().append(" ").append(text("effects"))
                .append(" ").append(text("apply"))));
        input.setTextColor(valid ? 0xFFFFFF : 0xFFB16C);
    }

    @Override protected void init() {
        span = Math.min(width - 24, 500);
        left = (width - span) / 2;
        var currentLabel = profiles == null ? text("current", current)
                : text(profiles.loaded() ? "loaded" : "missing", current);
        button(currentLabel, left, 21, span, () -> select(current))
                .setTooltip(Tooltip.create(text("reset", current)));
        input = new EditBox(font, left + 1, 61, span - 71, 20, text("id"));
        // Keep one extra character so oversized clipboard input cannot become a valid truncated ID.
        input.setMaxLength(257);
        input.setValue(value);
        input.setResponder(s -> { value = s; validateInput(); });
        addRenderableWidget(input);
        button(text("paste"), left + span - 64, 61, 64, () -> select(minecraft.keyboardHandler.getClipboard().strip()));

        int rows = Math.max(1, (height - 190) / 32);
        pages = Math.max(1, (choices.size() + rows - 1) / rows);
        page = Math.min(page, pages - 1);
        for (int i = 0; i < rows && page * rows + i < choices.size(); i++) {
            var choice = choices.get(page * rows + i);
            var label = choice.title().isBlank() ? Component.literal(choice.id())
                    : text("row", choice.title(), choice.id());
            var row = new Button(left, 99 + i * 32, span, 30, label, b -> select(choice.id()), supplier -> supplier.get()) {
                @Override public void renderWidget(GuiGraphics g, int mx, int my, float dt) {
                    int x=getX(), y=getY();
                    g.fill(x,y,x+width,y+height,isHoveredOrFocused()?0xFF90DFD6:0xFF416373);
                    g.fill(x+1,y+1,x+width-1,y+height-1,isHoveredOrFocused()?0xFF204151:0xFF162D39);
                    var name=choice.title().isBlank()?text("no_title").getString():choice.title();
                    g.drawString(font,fit(name,width-12),x+6,y+5,0xDAF1FA,false);
                    g.drawString(font,fit(choice.id(),width-12),x+6,y+16,0x9CD7CE,false);
                }
            };
            row.setTooltip(Tooltip.create(label));
            addRenderableWidget(row);
        }
        int navY = height - 91;
        if (pages > 1) {
            button(text("prev"), left, navY, 52, () -> { page--; rebuildWidgets(); }).active = page > 0;
            button(text("next"), left + 56, navY, 52, () -> { page++; rebuildWidgets(); }).active = page + 1 < pages;
        }
        if (profiles != null && !profiles.previous().isEmpty()) {
            String previous = profiles.previous();
            int gap = pages > 1 ? 112 : 0;
            button(text("previous", previous), left + gap, navY, span - gap, () -> select(previous));
        }
        button(Component.translatable("gui.cancel"), left, height - 26, 80, this::onClose);
        queue = button(text("queue"), left + span - 112, height - 26, 112, () -> {
            if (!writable() || !BlueprintConfig.validProfileId(value)) return;
            session.setProfile(value);
            onClose();
        });
        validateInput();
    }

    @Override public void tick() {
        if (minecraft.getConnection() == null) minecraft.setScreen(null);
        else if (!writable()) onClose();
    }
    @Override public void onClose() { minecraft.setScreen(parent); }
    @Override public boolean isPauseScreen() { return false; }

    private Component status() {
        if (profiles == null) return text("manual");
        if (profiles.reload() != Outcome.CURRENT)
            return text("reload." + profiles.reload().name().toLowerCase(Locale.ROOT));
        return text("state." + profiles.state().name().toLowerCase(Locale.ROOT), profiles.linkedTree());
    }

    private String fit(String value, int available) {
        return font.width(value) > available ? font.plainSubstrByWidth(value, available - font.width("…")) + "…" : value;
    }

    @Override public void renderBackground(GuiGraphics g, int mx, int my, float partial) {
        g.fill(0, 0, width, height, 0xFF101C27);
    }

    private void line(GuiGraphics g, Component message, int y, int color, int mx, int my) {
        boolean clipped = font.width(message) > span;
        String visible = clipped ? font.plainSubstrByWidth(message.getString(), span - font.width("…")) + "…" : message.getString();
        g.drawCenteredString(font, visible, width / 2, y, color);
        if (clipped && my >= y - 1 && my < y + 10) g.renderTooltip(font, font.split(message, span), mx, my);
    }

    @Override public void render(GuiGraphics g, int mx, int my, float partial) {
        super.render(g, mx, my, partial);
        line(g, title, 7, 0xFFFFFF, mx, my);
        line(g, status(), 46, 0xFFD984, mx, my);
        boolean invalid = !BlueprintConfig.validProfileId(value);
        boolean incomplete = profiles == null || profiles.truncated();
        Component hint = invalid ? text("invalid") : unlisted() ? text(incomplete ? "unlisted" : "staged")
                : text(incomplete ? "truncated" : "select", page + 1, pages);
        line(g, hint, 86, invalid || unlisted() ? 0xFFB16C : 0xA5E7DB, mx, my);
        line(g, text("scope"), height - 65, 0xFFD984, mx, my);
        line(g, text("effects"), height - 53, 0xFFD984, mx, my);
        line(g, text("apply"), height - 41, 0xD2E0EB, mx, my);
    }
}
