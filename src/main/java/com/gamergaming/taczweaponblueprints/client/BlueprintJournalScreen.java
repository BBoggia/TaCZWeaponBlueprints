package com.gamergaming.taczweaponblueprints.client;


import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import com.gamergaming.taczweaponblueprints.client.ui.UiButton;
import com.gamergaming.taczweaponblueprints.client.ui.UiDraw;
import com.gamergaming.taczweaponblueprints.client.ui.UiListRow;
import com.gamergaming.taczweaponblueprints.client.ui.UiTheme;
import com.gamergaming.taczweaponblueprints.item.BlueprintItem;
import com.gamergaming.taczweaponblueprints.journal.BlueprintJournalEntry;
import com.gamergaming.taczweaponblueprints.journal.BlueprintJournalSnapshot;
import com.gamergaming.taczweaponblueprints.resource.research.JournalVisibility;
import com.gamergaming.taczweaponblueprints.util.ItemNameFilterHelper;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;

/** Read-only presentation of the server-authored, disclosure-filtered Journal. */
public final class BlueprintJournalScreen extends Screen {
    private static final int MAX_PANEL_WIDTH = 680;
    private static final int ROW_HEIGHT = 22;
    private static final int CONTROL_HEIGHT = 20;
    private static final int PANEL_PADDING = 10;
    private static final int WIDE_THRESHOLD = 520;
    private static final ResearchTreeGuidancePreference ONBOARDING_PREFERENCE =
            ResearchTreeGuidancePreference.client();

    private BlueprintJournalSnapshot snapshot = BlueprintJournalSnapshot.EMPTY;
    private BlueprintJournalQuery.Result result;
    private BlueprintJournalQuery.HistoryResult historyResult;
    private BlueprintJournalQuery.RecentResult recentResult;
    private final List<AbstractWidget> rowWidgets = new ArrayList<>();
    private final List<Row> rows = new ArrayList<>();

    private EditBox searchBox;
    private Button statusButton;
    private Button categoryButton;
    private Button sortButton;
    private Button viewButton;
    private Button previousButton;
    private Button nextButton;
    private Button backButton;
    private Button guideButton, locateButton;
    private Button onboardingDismissButton, settingsButton;
    private BlueprintJournalQuery.StatusFilter status = BlueprintJournalQuery.StatusFilter.ALL;
    private BlueprintJournalQuery.SortOrder sort = BlueprintJournalQuery.SortOrder.CATALOG;
    private List<String> categories = List.of();
    private int categoryIndex = -1;
    private int page;
    private JournalView view = JournalView.CURRENT;
    private BlueprintJournalEntry selectedEntry;
    private BlueprintJournalSnapshot.HistoryEntry selectedHistory;
    private BlueprintJournalSnapshot.RecentUnlockBatch selectedRecent;
    private boolean onboardingView;
    private int onboardingScroll;
    private int onboardingScrollMax;
    private int detailScroll;
    private int detailScrollMax;
    private int detailNameHeight;
    private final Map<ResourceLocation, String> recentNames = new HashMap<>();
    private boolean onboardingInitialized;

    private int panelX;
    private int panelY;
    private int panelWidth;
    private int panelBottom;
    private int listWidth;
    private int listTop;
    private int listBottom;

    public BlueprintJournalScreen() {
        super(Component.translatable("gui.taczweaponblueprints.journal.title"));
    }

    @Override
    protected void init() {
        recentNames.clear();
        detailScroll = detailScrollMax = 0;
        String previousSearch = searchBox == null ? "" : searchBox.getValue();
        var current = ClientBlueprintJournal.snapshot();
        if (current != snapshot && selectedEntry != null) {
            var id = selectedEntry.blueprintId();
            selectedEntry = id.isEmpty() ? null : current.entries().stream()
                    .filter(entry -> entry.blueprintId().equals(id)).findFirst().orElse(null);
        }
        snapshot = current;
        String previousCategory = selectedCategory();
        categories = BlueprintJournalQuery.categories(snapshot.entries());
        categoryIndex = categories.indexOf(previousCategory);
        if (!onboardingInitialized) {
            onboardingView = ONBOARDING_PREFERENCE.shouldShowOnboarding();
            onboardingInitialized = true;
        }
        calculateLayout();
        buildControls(previousSearch);
        refreshRows();
        setInitialFocus(compactDetailsOpen() ? backButton : searchBox);
    }

    private void calculateLayout() {
        panelWidth = Math.max(300, Math.min(MAX_PANEL_WIDTH, width - 20));
        panelX = (width - panelWidth) / 2;
        panelY = 10;
        panelBottom = height - 10;
        boolean wide = panelWidth >= WIDE_THRESHOLD;
        listWidth = wide ? Math.min(310, (panelWidth - PANEL_PADDING * 3) / 2) : panelWidth - PANEL_PADDING * 2;
        listTop = panelY + 109;
        listBottom = panelBottom - 34;
    }

    private void buildControls(String initialSearch) {
        int left = panelX + PANEL_PADDING;
        int half = (listWidth - 4) / 2;
        searchBox = addRenderableWidget(new EditBox(
                font, left + 5, panelY + 45, listWidth - 10, 10,
                Component.translatable("gui.taczweaponblueprints.journal.search.narration")));
        searchBox.setBordered(false);
        searchBox.setTextColor(UiTheme.TEXT);
        searchBox.setMaxLength(BlueprintJournalQuery.MAX_SEARCH_LENGTH);
        searchBox.setHint(Component.translatable("gui.taczweaponblueprints.journal.search"));
        searchBox.setValue(initialSearch);
        searchBox.setResponder(ignored -> resetAndRefresh());

        statusButton = addRenderableWidget(UiButton.secondary(left, panelY + 63, half, CONTROL_HEIGHT, statusLabel(), ignored -> {
            status = status.next();
            statusButton.setMessage(statusLabel());
            resetAndRefresh();
        }));
        categoryButton = addRenderableWidget(UiButton.secondary(left + half + 4, panelY + 63, half, CONTROL_HEIGHT, categoryLabel(), ignored -> {
            cycleCategory();
            categoryButton.setMessage(categoryLabel());
            resetAndRefresh();
        }));
        sortButton = addRenderableWidget(UiButton.secondary(left, panelY + 85, half, CONTROL_HEIGHT, sortLabel(), ignored -> {
            sort = sort.next();
            sortButton.setMessage(sortLabel());
            resetAndRefresh();
        }));
        viewButton = addRenderableWidget(UiButton.secondary(left + half + 4, panelY + 85, half, CONTROL_HEIGHT, viewLabel(), ignored -> {
            view = view.next(snapshot);
            page = 0;
            selectedEntry = null;
            selectedHistory = null;
            selectedRecent = null;
            updateControlState();
            refreshRows();
        }));

        int pagerWidth = Math.min(90, (listWidth - 70) / 2);
        previousButton = addRenderableWidget(UiButton.secondary(left, panelBottom - 28, pagerWidth, CONTROL_HEIGHT, Component.translatable("gui.taczweaponblueprints.journal.previous"), ignored -> changePage(-1)));
        nextButton = addRenderableWidget(UiButton.secondary(left + listWidth - pagerWidth, panelBottom - 28, pagerWidth, CONTROL_HEIGHT, Component.translatable("gui.taczweaponblueprints.journal.next"), ignored -> changePage(1)));
        backButton = addRenderableWidget(UiButton.secondary(left, panelBottom - 28, Math.min(100, listWidth), CONTROL_HEIGHT, Component.translatable("gui.taczweaponblueprints.journal.back"), ignored -> closeCompactDetails()));
        guideButton = addRenderableWidget(UiButton.secondary(panelX + panelWidth - PANEL_PADDING - 20, panelY + 5, 20, 20, Component.literal("?"), ignored -> toggleOnboarding()));
        var locate = Component.translatable("gui.taczweaponblueprints.projects.locate");
        int locateWidth = Math.min(panelWidth < 380 ? 72 : 108,font.width(locate)+12);
        locateButton = addRenderableWidget(Button.builder(locate, ignored -> {
            if (selectedEntry != null) selectedEntry.blueprintId().ifPresent(id -> TechTreeSheetScreen.openJournal(this,id));
        }).bounds(guideButton.getX()-locateWidth-4,panelY+5,locateWidth,20).build());
        updateLocateButton();
        guideButton.setTooltip(Tooltip.create(Component.translatable(
                "gui.taczweaponblueprints.journal.onboarding.help")));
        settingsButton = addRenderableWidget(Button.builder(
                Component.translatable("gui.taczweaponblueprints.designer.library.settings"),
                ignored -> minecraft.setScreen(new com.gamergaming.taczweaponblueprints.client.settings.SettingsLandingScreen(this)))
                .bounds(panelX + panelWidth / 2 + 4, panelBottom - 31, 100, CONTROL_HEIGHT).build());
        onboardingDismissButton = addRenderableWidget(UiButton.primary(panelX + panelWidth / 2 - 104, panelBottom - 31, 100, CONTROL_HEIGHT, Component.translatable("gui.taczweaponblueprints.journal.onboarding.got_it"),
                ignored -> dismissOnboarding()));
        updateControlState();
    }

    private void updateLocateButton() {
        locateButton.active = !TechTreeSheetScreen.spectatorMapBlocked(minecraft);
        locateButton.setTooltip(Tooltip.create(locateButton.active ? locateButton.getMessage()
                : ResearchMapPublication.label("spectator")));
    }

    private void updateControlState() {
        statusButton.active = view == JournalView.CURRENT;
        categoryButton.active = view == JournalView.CURRENT && !categories.isEmpty();
        sortButton.active = view == JournalView.CURRENT;
        viewButton.active = view.availableViewCount(snapshot) > 1;
        viewButton.setMessage(viewLabel());
        boolean compactDetails = compactDetailsOpen();
        boolean browseVisible = !onboardingView && !compactDetails;
        searchBox.visible = browseVisible;
        statusButton.visible = browseVisible;
        categoryButton.visible = browseVisible;
        sortButton.visible = browseVisible;
        viewButton.visible = browseVisible;
        previousButton.visible = browseVisible;
        nextButton.visible = browseVisible;
        backButton.visible = !onboardingView && compactDetails;
        backButton.active = !onboardingView && compactDetails;
        guideButton.visible = true;
        locateButton.visible = !onboardingView && selectedEntry != null && selectedEntry.blueprintId().isPresent();
        settingsButton.visible = settingsButton.active = onboardingView;
        onboardingDismissButton.visible = onboardingView;
        onboardingDismissButton.active = onboardingView;
        for (AbstractWidget row : rowWidgets) {
            row.visible = browseVisible;
            row.active = browseVisible;
        }
    }

    private void resetAndRefresh() {
        page = 0;
        selectedEntry = null;
        selectedHistory = null;
        selectedRecent = null;
        refreshRows();
    }

    private void cycleCategory() {
        if (categories.isEmpty()) {
            categoryIndex = -1;
            return;
        }
        categoryIndex++;
        if (categoryIndex >= categories.size()) {
            categoryIndex = -1;
        }
    }

    private void refreshRows() {
        for (AbstractWidget widget : rowWidgets) {
            removeWidget(widget);
        }
        rowWidgets.clear();
        rows.clear();

        int pageSize = Math.max(1, (listBottom - listTop) / ROW_HEIGHT);
        String search = searchBox == null ? "" : searchBox.getValue();
        if (view == JournalView.UNAVAILABLE) {
            historyResult = BlueprintJournalQuery.queryHistory(
                    snapshot.unavailableHistory(), search, page, pageSize);
            page = historyResult.page();
            for (BlueprintJournalSnapshot.HistoryEntry entry : historyResult.entries()) {
                addHistoryRow(entry);
            }
        } else if (view == JournalView.RECENT) {
            recentResult = BlueprintJournalQuery.queryRecent(
                    snapshot.recentUnlocks(), search, page, pageSize, this::recentName);
            page = recentResult.page();
            for (BlueprintJournalSnapshot.RecentUnlockBatch entry : recentResult.entries()) {
                addRecentRow(entry);
            }
        } else {
            result = BlueprintJournalQuery.query(
                    snapshot.entries(), search, status, selectedCategory(), sort,
                    page, pageSize, this::resolvedName);
            page = result.page();
            for (BlueprintJournalEntry entry : result.entries()) {
                addEntryRow(entry);
            }
        }
        updatePagerState();
        updateControlState();
    }

    private void addEntryRow(BlueprintJournalEntry entry) {
        int y = listTop + rows.size() * ROW_HEIGHT;
        Component name = entryName(entry);
        Component message = Component.literal("[")
                .append(statusName(entry))
                .append(Component.literal("] "))
                .append(name)
                .append(journalFragmentRowSuffix(entry));
        Button button = new UiListRow(panelX + PANEL_PADDING + 2, y, listWidth - 4, ROW_HEIGHT - 2, message,
                name.copy().append(journalFragmentRowSuffix(entry)), entryKnown(entry) ? UiTheme.TEXT : UiTheme.TEXT_MUTED,
                statusName(entry), statusColor(entry), entry.blueprintId().isPresent() ? 18 : 0, () -> selectedEntry == entry, ignored -> {
            detailScroll = 0;
            selectedEntry = entry;
            selectedHistory = null;
            selectedRecent = null;
            updateControlState();
            if (compactDetailsOpen()) {
                setInitialFocus(backButton);
            }
            triggerImmediateNarration(true);
        });
        addRenderableWidget(button);
        rowWidgets.add(button);
        rows.add(new Row(button, entry));
    }

    private void addHistoryRow(BlueprintJournalSnapshot.HistoryEntry entry) {
        int y = listTop + rows.size() * ROW_HEIGHT;
        Component status = ClientResearchCurrency.text(entry.learned()
                ? "gui.taczweaponblueprints.journal.status.learned"
                : "gui.taczweaponblueprints.journal.status.discovered");
        Component message = Component.literal("[").append(status).append("] ")
                .append(Component.literal(entry.blueprintId().toString()));
        Button button = new UiListRow(panelX + PANEL_PADDING + 2, y, listWidth - 4, ROW_HEIGHT - 2, message,
                Component.literal(entry.blueprintId().toString()), UiTheme.TEXT_MUTED,
                status, entry.learned() ? UiTheme.GREEN : UiTheme.TEXT_MUTED, 0, () -> selectedHistory == entry, ignored -> {
            detailScroll = 0;
            selectedHistory = entry;
            selectedEntry = null;
            selectedRecent = null;
            updateControlState();
            if (compactDetailsOpen()) {
                setInitialFocus(backButton);
            }
            triggerImmediateNarration(true);
        });
        addRenderableWidget(button);
        rowWidgets.add(button);
        rows.add(new Row(button, null));
    }

    private void addRecentRow(BlueprintJournalSnapshot.RecentUnlockBatch entry) {
        int y = listTop + rows.size() * ROW_HEIGHT;
        Component message = Component.translatable(
                "gui.taczweaponblueprints.journal.recent.row",
                recentName(entry.targetBlueprintId()),
                entry.totalMemberCount());
        Button button = new UiListRow(panelX + PANEL_PADDING + 2, y, listWidth - 4, ROW_HEIGHT - 2, message,
                message, UiTheme.TEXT, Component.empty(), UiTheme.TEXT_MUTED, 0, () -> selectedRecent == entry, ignored -> {
            detailScroll = 0;
            selectedRecent = entry;
            selectedEntry = null;
            selectedHistory = null;
            updateControlState();
            if (compactDetailsOpen()) {
                setInitialFocus(backButton);
            }
            triggerImmediateNarration(true);
        });
        addRenderableWidget(button);
        rowWidgets.add(button);
        rows.add(new Row(button, null));
    }

    private static boolean entryKnown(BlueprintJournalEntry entry) {
        return entry.learned() || entry.researchable() || entry.discovered();
    }

    /** Green for learned, amber for something the player can research now, quiet for everything else. */
    private static int statusColor(BlueprintJournalEntry entry) {
        if (entry.learned()) {
            return UiTheme.GREEN;
        }
        return entry.researchable() ? UiTheme.AMBER_HIGHLIGHT : UiTheme.TEXT_MUTED;
    }

    private void updatePagerState() {
        int pageCount = activePageCount();
        previousButton.active = page > 0;
        nextButton.active = page + 1 < pageCount;
    }

    private void changePage(int direction) {
        int pageCount = activePageCount();
        page = Math.max(0, Math.min(page + direction, pageCount - 1));
        selectedEntry = null;
        selectedHistory = null;
        selectedRecent = null;
        refreshRows();
    }

    @Override
    public void tick() {
        if (locateButton.active == TechTreeSheetScreen.spectatorMapBlocked(minecraft)) updateLocateButton();
        if (searchBox.visible) {

        }
        BlueprintJournalSnapshot latest = ClientBlueprintJournal.snapshot();
        if (latest != snapshot) {
            snapshot = latest;
            recentNames.clear();
            detailScroll = detailScrollMax = 0;
            String previousCategory = selectedCategory();
            categories = BlueprintJournalQuery.categories(snapshot.entries());
            categoryIndex = categories.indexOf(previousCategory);
            if (!view.available(snapshot)) {
                view = JournalView.CURRENT;
            }
            selectedEntry = null;
            selectedHistory = null;
            selectedRecent = null;
            updateControlState();
            categoryButton.setMessage(categoryLabel());
            refreshRows();
        }
    }

    @Override
    public void renderBackground(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        super.renderBackground(graphics, mouseX, mouseY, partialTick);
        UiDraw.raisedPanel(graphics, panelX, panelY, panelWidth, panelBottom - panelY);
        renderHeader(graphics);
        if (onboardingView) {
            renderOnboarding(graphics);
        } else {
            if (!compactDetailsOpen()) {
                renderListBackground(graphics);
            }
            renderDetails(graphics);
        }
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        super.render(graphics, mouseX, mouseY, partialTick);
        if (!onboardingView && !compactDetailsOpen()) {
            renderRowIcons(graphics);
            renderPagerLabel(graphics);
        }
        if (!onboardingView && selectedEntry != null && selectedEntry.blueprintId().isPresent()
                && minecraft.options.advancedItemTooltips && overDetails(mouseX, mouseY)
                && mouseY >= panelY + 66 - detailScroll
                && mouseY < panelY + 66 - detailScroll + detailNameHeight) {
            graphics.renderTooltip(font, Component.literal(selectedEntry.blueprintId().orElseThrow().toString()),
                    mouseX, mouseY);
        }
    }

    private void renderHeader(GuiGraphics graphics) {
        int left = panelX + PANEL_PADDING;
        graphics.drawString(font, title, left, panelY + 10, UiTheme.TEXT, false);
        if (onboardingView) {
            return;
        }
        Component points = ClientResearchCurrency.text(
                "gui.taczweaponblueprints.journal.points",
                snapshot.researchPoints(), snapshot.pointCap());
        int pointsRight = guideButton == null ? left + listWidth : (locateButton.visible ? locateButton : guideButton).getX() - 4;
        if (left + font.width(title) + 6 > pointsRight - font.width(points)) {
            points = ClientResearchCurrency.text(
                    "gui.taczweaponblueprints.journal.points.compact",
                    snapshot.researchPoints(), snapshot.pointCap());
        }
        if (pointsRight-font.width(points)>left+font.width(title)) graphics.drawString(font, points, pointsRight - font.width(points), panelY + 10, UiTheme.MANILA, false);
        var currencyIcon=ClientResearchCurrency.icon();
        if(!currencyIcon.isEmpty() && pointsRight-font.width(points)-18>left+font.width(title)) graphics.renderItem(currencyIcon,pointsRight-font.width(points)-18,panelY+6);

        int total = snapshot.completionTotal();
        int learned = snapshot.learnedCount();
        Component completion = Component.translatable(
                "gui.taczweaponblueprints.journal.completion", learned, total);
        graphics.drawString(font, completion, left, panelY + 23, UiTheme.TEXT_MUTED, false);
        if (researchDisabled()) {
            Component off = Component.translatable("gui.taczweaponblueprints.journal.research_off");
            int x = left + listWidth - font.width(off);
            if (x >= left + font.width(completion) + 4) {
                graphics.drawString(font, off, x, panelY + 23, UiTheme.MANILA, false);
            }
        }
        int barY = panelY + 34;
        graphics.fill(left, barY, left + listWidth, barY + 2, UiTheme.STEEL_DARKEST);
        int filled = total == 0 ? 0 : (int) ((long) listWidth * learned / total);
        graphics.fill(left, barY, left + filled, barY + 2, UiTheme.GREEN);
        if (searchBox != null && searchBox.visible) {
            UiDraw.field(graphics, left, panelY + 39, listWidth, CONTROL_HEIGHT);
            if (searchBox.isFocused()) {
                graphics.renderOutline(left, panelY + 39, listWidth, CONTROL_HEIGHT, UiTheme.TEXT_MUTED);
            }
        }
    }

    private void renderOnboarding(GuiGraphics graphics) {
        int x = panelX + PANEL_PADDING;
        int y = panelY + 39;
        int contentWidth = panelWidth - PANEL_PADDING * 2;
        int contentBottom = panelBottom - 38;
        UiDraw.field(graphics, x, y, contentWidth, contentBottom - y);
        graphics.enableScissor(x + 1, y + 1, x + contentWidth - 1, contentBottom - 1);

        int textX = x + 10;
        int textWidth = contentWidth - 20;
        int line = y + 9 - onboardingScroll;
        Component heading = Component.translatable(
                "gui.taczweaponblueprints.journal.onboarding.title");
        graphics.drawString(font, heading, textX, line, UiTheme.TEXT, false);
        line += font.lineHeight + 5;

        BlueprintOnboardingPlan plan = onboardingPlan();
        boolean optional = false;
        for (BlueprintOnboardingPlan.Step step : plan.steps()) {
            if (!optional && step.state() == BlueprintOnboardingPlan.State.OPTIONAL) {
                optional = true;
                line = detailText(graphics, textX, line + 6, textWidth,
                        Component.translatable("gui.taczweaponblueprints.journal.onboarding.state.optional"),
                        UiTheme.TEXT) + 2;
            }
            Component label = onboardingStep(step.key());
            Component rendered = step.state() == BlueprintOnboardingPlan.State.INFO ? label
                    : Component.literal(onboardingPrefix(step.state()) + " ").append(label);
            int color = onboardingColor(step.state());
            graphics.drawWordWrap(font, rendered, textX, line, textWidth, color);
            line += Math.max(1, font.split(rendered, textWidth).size()) * font.lineHeight + 2;
        }

        if (!plan.earningHelp().isEmpty()) {
            line += 3;
            graphics.drawString(font, ClientResearchCurrency.text(
                    "gui.taczweaponblueprints.journal.onboarding.earning_title"),
                    textX, line, UiTheme.TEXT, false);
            line += font.lineHeight + 3;
            for (var help : plan.earningHelp()) {
                Component earning = ClientResearchCurrency.text(
                        "gui.taczweaponblueprints.journal.onboarding.earning",
                        ClientResearchCurrency.text(help.nameKey()), help.points());
                graphics.drawWordWrap(font, earning, textX + 6, line, textWidth - 6, UiTheme.TEXT_MUTED);
                line += Math.max(1, font.split(earning, textWidth - 6).size()) * font.lineHeight + 3;
            }
        }
        onboardingScrollMax = Math.max(0, line + onboardingScroll + 8 - contentBottom);
        onboardingScroll = Math.min(onboardingScroll, onboardingScrollMax);
        graphics.disableScissor();
        if (onboardingScrollMax > 0) {
            int track = contentBottom - y - 8;
            int thumb = Math.max(12, track * track / (track + onboardingScrollMax));
            int thumbY = y + 4 + (track - thumb) * onboardingScroll / onboardingScrollMax;
            graphics.fill(x + contentWidth - 4, y + 4, x + contentWidth - 2, contentBottom - 4, UiTheme.STEEL_LOW);
            graphics.fill(x + contentWidth - 4, thumbY, x + contentWidth - 2, thumbY + thumb, UiTheme.TEXT_MUTED);
        }
    }

    private static String onboardingPrefix(BlueprintOnboardingPlan.State state) {
        return switch (state) {
            case COMPLETE -> "✓";
            case CURRENT -> "→";
            case LATER -> "□";
            case OPTIONAL -> "◇";
            case INFO -> "";
        };
    }

    private static int onboardingColor(BlueprintOnboardingPlan.State state) {
        return switch (state) {
            case COMPLETE -> UiTheme.GREEN;
            case CURRENT -> UiTheme.AMBER_HIGHLIGHT;
            case LATER -> UiTheme.TEXT_MUTED;
            case OPTIONAL -> UiTheme.MANILA;
            case INFO -> UiTheme.TEXT;
        };
    }

    private void renderListBackground(GuiGraphics graphics) {
        UiDraw.field(graphics, panelX + PANEL_PADDING, listTop - 2, listWidth, listBottom - listTop + 2);
        int matches = activeTotalMatches();
        if (matches == 0) {
            String emptyKey;
            if (view == JournalView.UNAVAILABLE) {
                emptyKey = "gui.taczweaponblueprints.journal.history.empty";
            } else if (view == JournalView.RECENT) {
                emptyKey = "gui.taczweaponblueprints.journal.recent.empty";
            } else if (snapshot.entries().isEmpty()) {
                emptyKey = researchDisabled() ? "gui.taczweaponblueprints.journal.disabled"
                        : "gui.taczweaponblueprints.journal.unavailable";
            } else {
                emptyKey = "gui.taczweaponblueprints.journal.empty";
            }
            Component empty = ClientResearchCurrency.text(emptyKey);
            graphics.drawWordWrap(font, empty, panelX + PANEL_PADDING + 8, listTop + 10, listWidth - 16,
                    UiTheme.TEXT_MUTED);
        }
    }

    private void renderRowIcons(GuiGraphics graphics) {
        for (Row row : rows) {
            if (row.entry == null || row.entry.blueprintId().isEmpty()) {
                continue;
            }
            ItemStack stack = BlueprintItem.createBlueprint(row.entry.blueprintId().orElseThrow().toString());
            graphics.renderItem(stack, row.button.getX() + 2, row.button.getY() + 2);
        }
    }

    private void renderPagerLabel(GuiGraphics graphics) {
        int pageCount = activePageCount();
        Component label = Component.translatable(
                "gui.taczweaponblueprints.journal.page", page + 1, pageCount);
        graphics.drawString(font, label, panelX + PANEL_PADDING + (listWidth - font.width(label)) / 2,
                panelBottom - 22, UiTheme.TEXT_MUTED, false);
    }

    private void renderDetails(GuiGraphics graphics) {
        boolean compact = panelWidth < WIDE_THRESHOLD;
        if (compact && !compactDetailsOpen()) {
            return;
        }
        int x = compact ? panelX + PANEL_PADDING : panelX + PANEL_PADDING * 2 + listWidth;
        int detailWidth = compact ? listWidth : panelX + panelWidth - PANEL_PADDING - x;
        if (!compact) {
            graphics.fill(x - PANEL_PADDING / 2, panelY + 39, x - PANEL_PADDING / 2 + 1, panelBottom - PANEL_PADDING,
                    UiTheme.RULE);
        }
        graphics.drawString(
                font,
                Component.translatable("gui.taczweaponblueprints.journal.details"),
                x + 8, panelY + 45, UiTheme.TEXT, false);
        UiDraw.rule(graphics, x + 8, panelY + 58, detailWidth - 16);
        int top = panelY + 62;
        int bottom = detailBottom();
        int y = top + 4 - detailScroll;
        int end;
        graphics.enableScissor(x + 1, top, x + detailWidth - 1, bottom);
        if (selectedEntry != null) {
            end = renderEntryDetails(graphics, x + 8, y, detailWidth - 16, selectedEntry);
        } else if (selectedHistory != null) {
            end = renderHistoryDetails(graphics, x + 8, y, detailWidth - 16, selectedHistory);
        } else if (selectedRecent != null) {
            end = renderRecentDetails(graphics, x + 8, y, detailWidth - 16, selectedRecent);
        } else {
            detailScroll = 0;
            end = detailText(graphics, x + 8, top + 4, detailWidth - 16,
                    Component.translatable("gui.taczweaponblueprints.journal.details.hint"), UiTheme.TEXT_MUTED);
        }
        graphics.disableScissor();
        detailScrollMax = Math.max(0, end + detailScroll + 4 - bottom);
        detailScroll = Math.min(detailScroll, detailScrollMax);
        int track = bottom - top;
        if (detailScrollMax > 0 && track > 0) {
            int thumb = Math.min(track, Math.max(12, track * track / (track + detailScrollMax)));
            int thumbY = top + (track - thumb) * detailScroll / detailScrollMax;
            graphics.fill(x + detailWidth - 4, thumbY, x + detailWidth - 2, thumbY + thumb, UiTheme.TEXT_MUTED);
        }
    }

    private int detailBottom() {
        return panelWidth < WIDE_THRESHOLD ? panelBottom - 34 : panelBottom - PANEL_PADDING - 1;
    }

    private boolean overDetails(double mouseX, double mouseY) {
        int left = panelX + PANEL_PADDING + (compactDetailsOpen() ? 0 : PANEL_PADDING + listWidth);
        return !onboardingView && (panelWidth >= WIDE_THRESHOLD || compactDetailsOpen())
                && mouseX >= left && mouseX < panelX + panelWidth - PANEL_PADDING
                && mouseY >= panelY + 62 && mouseY < detailBottom();
    }

    private int detailText(GuiGraphics graphics, int x, int y, int width, Component text, int color) {
        graphics.drawWordWrap(font, text, x, y, width, color);
        return y + Math.max(1, font.split(text, width).size()) * font.lineHeight + 2;
    }

    private int renderEntryDetails(
            GuiGraphics graphics,
            int x,
            int y,
            int detailWidth,
            BlueprintJournalEntry entry) {
        int textX = x;
        if (entry.visibility().revealsIcon() && entry.blueprintId().isPresent()) {
            ItemStack stack = BlueprintItem.createBlueprint(entry.blueprintId().orElseThrow().toString());
            graphics.renderItem(stack, x, y);
            textX += 22;
        }
        Component name = entryName(entry);
        int nameWidth = detailWidth - (textX - x);
        graphics.drawWordWrap(font, name, textX, y + 2, nameWidth, UiTheme.TEXT);
        detailNameHeight = Math.max(18, font.split(name, nameWidth).size() * font.lineHeight + 2);
        Component summary = entry.itemType().isPresent()
                ? Component.translatable("gui.taczweaponblueprints.journal.detail.summary",
                        categoryName(entry.itemType().orElseThrow()), statusName(entry))
                : statusName(entry);
        int line = detailText(graphics, x, y + detailNameHeight + 3, detailWidth, summary, UiTheme.TEXT_MUTED) + 4;
        if (entry.craftingAccess().isPresent()) {
            line = detailLine(
                    graphics,
                    x,
                    line,
                    detailWidth,
                    Component.translatable(
                            "gui.taczweaponblueprints.journal.detail.crafting"),
                    craftingAccessText(entry.craftingAccess().orElseThrow()));
        }
        if (entry.fragmentProgress().isPresent()) {
            BlueprintJournalEntry.FragmentProgress progress =
                    entry.fragmentProgress().orElseThrow();
            line = detailLine(
                    graphics,
                    x,
                    line,
                    detailWidth,
                    Component.translatable(
                            "gui.taczweaponblueprints.journal.detail.fragments"),
                    ClientResearchCurrency.text(
                            progress.complete()
                                    ? "gui.taczweaponblueprints.journal.detail.fragments_complete"
                                    : "gui.taczweaponblueprints.journal.detail.fragments_progress",
                            progress.displayedArchived(),
                            progress.threshold()));
        }
        var research = BlueprintJournalDetails.research(entry, earlierResearchRequired());
        if (!research.isEmpty()) {
            line = detailText(graphics, x, line + 4, detailWidth,
                    Component.translatable("gui.taczweaponblueprints.journal.research"), UiTheme.MANILA);
            for (Component fact : research) {
                line = detailText(graphics, x, line, detailWidth, fact, UiTheme.TEXT);
            }
        }
        if (entry.recyclingValue() > 0) {
            line = detailLine(graphics, x, line + 4, detailWidth,
                    Component.translatable("gui.taczweaponblueprints.journal.detail.recycling_value"),
                    BlueprintJournalDetails.currencyAmount(entry.recyclingValue()));
        }
        return line;
    }

    private int renderHistoryDetails(
            GuiGraphics graphics,
            int x,
            int y,
            int detailWidth,
            BlueprintJournalSnapshot.HistoryEntry entry) {
        Component unavailable = Component.translatable("gui.taczweaponblueprints.journal.history.unavailable");
        graphics.drawWordWrap(font, unavailable, x, y, detailWidth, UiTheme.AMBER_HIGHLIGHT);
        int line = y + Math.max(1, font.split(unavailable, detailWidth).size()) * font.lineHeight + 4;
        line = detailLine(graphics, x, line, detailWidth,
                Component.translatable("gui.taczweaponblueprints.journal.detail.id"),
                Component.literal(entry.blueprintId().toString()));
        return detailLine(graphics, x, line, detailWidth,
                Component.translatable("gui.taczweaponblueprints.journal.detail.status"),
                ClientResearchCurrency.text(entry.learned()
                        ? "gui.taczweaponblueprints.journal.status.learned"
                        : "gui.taczweaponblueprints.journal.status.discovered"));
    }

    private int renderRecentDetails(
            GuiGraphics graphics,
            int x,
            int y,
            int detailWidth,
            BlueprintJournalSnapshot.RecentUnlockBatch entry) {
        Component target = Component.translatable(
                "gui.taczweaponblueprints.journal.recent.target",
                recentName(entry.targetBlueprintId()));
        graphics.drawWordWrap(font, target, x, y, detailWidth, UiTheme.TEXT);
        int line = y + Math.max(1, font.split(target, detailWidth).size()) * font.lineHeight + 4;
        line = detailLine(graphics, x, line, detailWidth,
                Component.translatable("gui.taczweaponblueprints.journal.recent.source"),
                recentSourceName(entry));
        line = detailText(graphics, x, line + 4, detailWidth,
                Component.translatable("gui.taczweaponblueprints.journal.recent.heading", entry.totalMemberCount()),
                UiTheme.MANILA);
        List<ResourceLocation> displayedMembers = entry.memberBlueprintIds();
        for (ResourceLocation member : displayedMembers) {
            Component memberName = Component.literal("• ").append(Component.literal(recentName(member)));
            graphics.drawWordWrap(font, memberName, x, line, detailWidth, UiTheme.TEXT);
            line += Math.max(1, font.split(memberName, detailWidth).size()) * font.lineHeight + 1;
        }
        int undisplayed = entry.totalMemberCount() - displayedMembers.size();
        if (undisplayed > 0) {
            Component more = Component.translatable(
                    "gui.taczweaponblueprints.journal.recent.more",
                    undisplayed);
            line = detailText(graphics, x, line, detailWidth, more, UiTheme.TEXT_MUTED);
        }
        return line;
    }

    private int detailLine(
            GuiGraphics graphics,
            int x,
            int y,
            int width,
            Component label,
            Component value) {
        Component line = label.copy().withStyle(style -> style.withColor(UiTheme.TEXT_MUTED & 0xFFFFFF))
                .append(Component.literal(": "))
                .append(value.copy().withStyle(style -> style.withColor(UiTheme.TEXT & 0xFFFFFF)));
        graphics.drawWordWrap(font, line, x, y, width, UiTheme.TEXT);
        int lines = Math.max(1, font.split(line, width).size());
        return y + lines * font.lineHeight + 2;
    }

    private Component entryName(BlueprintJournalEntry entry) {
        if (entry.visibility() == JournalVisibility.SILHOUETTE) {
            return Component.translatable(
                    "gui.taczweaponblueprints.journal.undiscovered", entry.ordinal() + 1);
        }
        // Pack-authored colour codes would fight the status colours, so the Journal shows plain names.
        String plain = net.minecraft.ChatFormatting.stripFormatting(resolvedName(entry));
        return Component.literal(plain == null ? "" : plain);
    }

    private Component journalFragmentRowSuffix(BlueprintJournalEntry entry) {
        return entry.fragmentProgress()
                .filter(progress -> progress.archived() > 0)
                .<Component>map(progress -> Component.translatable(
                        "gui.taczweaponblueprints.journal.row.fragments",
                        progress.displayedArchived(),
                        progress.threshold()))
                .orElse(Component.empty());
    }

    private String resolvedName(BlueprintJournalEntry entry) { return displayName(entry); }

    static String displayName(BlueprintJournalEntry entry) {
        String resolved = entry.nameKey().map(key -> ClientResearchCurrency.text(key).getString()).orElse("");
        if (entry.itemType().isEmpty()) {
            return resolved;
        }
        return switch (entry.itemType().orElseThrow()) {
            case "rifle", "shotgun", "pistol", "sniper", "smg", "mg", "rpg" ->
                    ItemNameFilterHelper.filterGunName(resolved);
            case "ammo" -> ItemNameFilterHelper.filterAmmoName(resolved);
            default -> resolved;
        };
    }

    private Component statusName(BlueprintJournalEntry entry) {
        String suffix;
        if (entry.learned()) {
            suffix = "learned";
        } else if (entry.researchable()) {
            suffix = "researchable";
        } else if (entry.discovered()) {
            suffix = "discovered";
        } else if (entry.recyclable()) {
            suffix = "recyclable";
        } else if (entry.visibility() == JournalVisibility.SILHOUETTE
                || entry.visibility() == JournalVisibility.NAME) {
            suffix = "unrevealed";
        } else if (entry.visibility() == JournalVisibility.PREVIEW) {
            suffix = "preview";
        } else {
            suffix = "locked";
        }
        return Component.translatable("gui.taczweaponblueprints.journal.status." + suffix);
    }

    private Component visibilityName(JournalVisibility visibility) {
        return Component.translatable(
                "gui.taczweaponblueprints.journal.visibility." + visibility.name().toLowerCase(Locale.ROOT));
    }

    private Component statusLabel() {
        return Component.translatable(
                "gui.taczweaponblueprints.journal.filter",
                Component.translatable("gui.taczweaponblueprints.journal.filter."
                        + status.name().toLowerCase(Locale.ROOT)));
    }

    private Component categoryLabel() {
        Component value = categoryIndex < 0
                ? Component.translatable("gui.taczweaponblueprints.journal.category.all")
                : categoryName(categories.get(categoryIndex));
        return Component.translatable("gui.taczweaponblueprints.journal.category", value);
    }

    private Component sortLabel() {
        return Component.translatable(
                "gui.taczweaponblueprints.journal.sort",
                Component.translatable("gui.taczweaponblueprints.journal.sort."
                        + sort.name().toLowerCase(Locale.ROOT)));
    }

    private Component viewLabel() {
        return Component.translatable(
                "gui.taczweaponblueprints.journal.view",
                Component.translatable("gui.taczweaponblueprints.journal.view."
                        + view.name().toLowerCase(Locale.ROOT)));
    }

    private String recentName(ResourceLocation id) {
        if (id == null) {
            return "";
        }
        return recentNames.computeIfAbsent(id, this::resolveRecentName);
    }

    private String resolveRecentName(ResourceLocation id) {
        return snapshot.entries().stream()
                .filter(entry -> entry.blueprintId().filter(id::equals).isPresent())
                .findFirst()
                .map(this::resolvedName)
                .filter(name -> !name.isBlank())
                .orElse(id.toString());
    }

    private Component recentSourceName(BlueprintJournalSnapshot.RecentUnlockBatch batch) {
        return Component.translatable("gui.taczweaponblueprints.journal.recent.source."
                + batch.source().name().toLowerCase(Locale.ROOT));
    }

    private int activePageCount() {
        return switch (view) {
            case CURRENT -> result.pageCount();
            case RECENT -> recentResult.pageCount();
            case UNAVAILABLE -> historyResult.pageCount();
        };
    }

    private int activeTotalMatches() {
        return switch (view) {
            case CURRENT -> result.totalMatches();
            case RECENT -> recentResult.totalMatches();
            case UNAVAILABLE -> historyResult.totalMatches();
        };
    }

    static Component categoryName(String category) {
        String normalized = category.toLowerCase(Locale.ROOT);
        String fallback = normalized.isEmpty()
                ? normalized
                : Character.toUpperCase(normalized.charAt(0)) + normalized.substring(1).replace('_', ' ');
        return Component.translatableWithFallback(
                "gui.taczweaponblueprints.journal.category." + normalized, fallback);
    }

    private String selectedCategory() {
        return categoryIndex < 0 || categoryIndex >= categories.size() ? "" : categories.get(categoryIndex);
    }

    private Component yesNo(boolean value) {
        return ClientResearchCurrency.text(value ? "gui.yes" : "gui.no");
    }

    @Override
    public Component getNarrationMessage() {
        if (onboardingView) {
            return onboardingNarration();
        }
        if (selectedEntry != null) {
            Component narration = Component.translatable(
                    "gui.taczweaponblueprints.journal.detail.narration",
                    entryName(selectedEntry),
                    statusName(selectedEntry),
                    visibilityName(selectedEntry.visibility()));
            if (selectedEntry.itemType().isPresent()) {
                narration = narration.copy().append(Component.literal(" ")).append(Component.translatable(
                        "gui.taczweaponblueprints.journal.detail.category_narration",
                        categoryName(selectedEntry.itemType().orElseThrow())));
            }
            var research = BlueprintJournalDetails.research(selectedEntry, earlierResearchRequired());
            if (!research.isEmpty()) {
                narration = narration.copy().append(" ").append(Component.translatable(
                        "gui.taczweaponblueprints.journal.research"));
                for (Component fact : research) narration = narration.copy().append(". ").append(fact);
                if (selectedEntry.researchPointCost() > 0 && selectedEntry.visibility().revealsExactPolicy()
                        && selectedEntry.canAffordPoints()) {
                    narration = narration.copy().append(". ").append(Component.translatable(
                            "gui.taczweaponblueprints.journal.detail.affordable"));
                }
            }
            if (selectedEntry.recyclingValue() > 0) {
                narration = narration.copy().append(". ").append(Component.translatable(
                        "gui.taczweaponblueprints.journal.detail.recycling_value")).append(" ")
                        .append(BlueprintJournalDetails.currencyAmount(selectedEntry.recyclingValue()));
            }
            if (selectedEntry.fragmentProgress().isPresent()) {
                BlueprintJournalEntry.FragmentProgress progress =
                        selectedEntry.fragmentProgress().orElseThrow();
                narration = narration.copy().append(Component.literal(" ")).append(
                        Component.translatable(
                                "gui.taczweaponblueprints.journal.detail.fragments_narration",
                                progress.displayedArchived(),
                                progress.threshold(),
                                yesNo(progress.complete())));
            }
            if (selectedEntry.craftingAccess().isPresent()) {
                narration = narration.copy().append(Component.literal(" ")).append(
                        Component.translatable(
                                "gui.taczweaponblueprints.journal.detail.crafting_narration",
                                craftingAccessText(
                                        selectedEntry.craftingAccess().orElseThrow())));
            }
            return narration;
        }
        if (selectedHistory != null) {
            return Component.translatable(
                    "gui.taczweaponblueprints.journal.history.narration",
                    selectedHistory.blueprintId().toString(),
                    ClientResearchCurrency.text(selectedHistory.learned()
                            ? "gui.taczweaponblueprints.journal.status.learned"
                            : "gui.taczweaponblueprints.journal.status.discovered"));
        }
        if (selectedRecent != null) {
            return Component.translatable(
                    "gui.taczweaponblueprints.journal.recent.narration",
                    recentName(selectedRecent.targetBlueprintId()),
                    selectedRecent.totalMemberCount(),
                    recentSourceName(selectedRecent));
        }
        return super.getNarrationMessage();
    }

    private Component craftingAccessText(
            com.gamergaming.taczweaponblueprints.progression.DisclosedCraftingAccess access) {
        return switch (access.disposition()) {
            case TIERED -> Component.translatable(
                    "gui.taczweaponblueprints.crafting_access.level",
                    access.requiredWorkbenchTier().orElseThrow().level());
            case UNRESTRICTED -> Component.translatable(
                    "gui.taczweaponblueprints.crafting_access.any_workbench");
            case DISABLED -> Component.translatable(
                    "gui.taczweaponblueprints.crafting_access.disabled");
        };
    }

    private static boolean researchDisabled() {
        return TechTreeCategory.allDisabled(ClientResearchState.publication().domainAvailability());
    }

    private BlueprintOnboardingPlan onboardingPlan() {
        var config = com.gamergaming.taczweaponblueprints.init.ModConfigs.BLUEPRINT;
        var rules = config.progressionSnapshot();
        if (researchDisabled() || !rules.researchEnabled() || !rules.blueprintsEnabled())
            return BlueprintOnboardingPlan.researchDisabled();
        var trades = config.villagerSettings();
        var data = ClientResearchCurrency.current().map(p -> p.dataSettings().behavior())
                .orElseGet(() -> config.dataSettings().behavior());
        var options = new BlueprintOnboardingPlan.Options(rules.researchCostMode().pointsEnabled(),
                ClientConnectionEvents.portableResearch(), data, trades.gunsmith(), trades.researcher());
        return BlueprintOnboardingPlan.build(snapshot, ClientResearchPointPresentationState.help(), options);
    }

    private Component onboardingStep(String key) {
        if (key.equals("portable")) {
            var binding = BlueprintJournalKeyMappings.OPEN_JOURNAL;
            return binding.isUnbound()
                    ? Component.translatable("gui.taczweaponblueprints.journal.onboarding.step.bind")
                    : Component.translatable("gui.taczweaponblueprints.journal.onboarding.step.portable",
                            binding.getTranslatedKeyMessage());
        }
        return ClientResearchCurrency.text("gui.taczweaponblueprints.journal.onboarding.step." + key);
    }

    private Component onboardingNarration() {
        BlueprintOnboardingPlan plan = onboardingPlan();
        var narration = Component.translatable(
                "gui.taczweaponblueprints.journal.onboarding.narration");
        for (BlueprintOnboardingPlan.Step step : plan.steps()) {
            if (step.state() == BlueprintOnboardingPlan.State.INFO) {
                narration.append(" ").append(onboardingStep(step.key()));
                continue;
            }
            narration.append(Component.literal(" ")).append(Component.translatable(
                    "gui.taczweaponblueprints.journal.onboarding.step.narration",
                    Component.translatable("gui.taczweaponblueprints.journal.onboarding.state."
                            + step.state().name().toLowerCase(Locale.ROOT)),
                    onboardingStep(step.key())));
        }
        for (var help : plan.earningHelp()) {
            narration.append(" ").append(ClientResearchCurrency.text(
                    "gui.taczweaponblueprints.journal.onboarding.earning",
                    ClientResearchCurrency.text(help.nameKey()), help.points()));
        }
        return narration;
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double horizontal, double delta) {
        if (onboardingView && mouseX >= panelX && mouseX <= panelX + panelWidth
                && mouseY >= panelY + 39 && mouseY <= panelBottom - 38 && delta != 0) {
            onboardingScroll = net.minecraft.util.Mth.clamp(onboardingScroll - (int)Math.signum(delta) * 24, 0, onboardingScrollMax);
            return true;
        }
        if (detailScrollMax > 0 && delta != 0 && overDetails(mouseX, mouseY)) {
            detailScroll = net.minecraft.util.Mth.clamp(detailScroll - (int) Math.signum(delta) * 24,
                    0, detailScrollMax);
            return true;
        }
        if (!onboardingView && !compactDetailsOpen()
                && mouseX >= panelX + PANEL_PADDING
                && mouseX <= panelX + PANEL_PADDING + listWidth
                && mouseY >= listTop
                && mouseY <= listBottom
                && delta != 0.0D) {
            changePage(delta > 0.0D ? -1 : 1);
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, horizontal, delta);
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (onboardingView && (keyCode == 266 || keyCode == 267 || keyCode == 268 || keyCode == 269)) {
            int page = Math.max(24, panelBottom - panelY - 96);
            onboardingScroll = keyCode == 268 ? 0 : keyCode == 269 ? onboardingScrollMax
                    : net.minecraft.util.Mth.clamp(onboardingScroll + (keyCode == 266 ? -page : page), 0, onboardingScrollMax);
            return true;
        }
        if (!onboardingView && (panelWidth >= WIDE_THRESHOLD || compactDetailsOpen())
                && detailScrollMax > 0 && !searchBox.isFocused() && keyCode >= 266 && keyCode <= 269) {
            int page = Math.max(24, detailBottom() - panelY - 74);
            detailScroll = keyCode == 268 ? 0 : keyCode == 269 ? detailScrollMax
                    : net.minecraft.util.Mth.clamp(detailScroll + (keyCode == 266 ? -page : page), 0, detailScrollMax);
            return true;
        }
        if (keyCode == 256 && onboardingView) {
            onboardingView = false;
            updateControlState();
            setInitialFocus(searchBox);
            return true;
        }
        if (keyCode == 256 && compactDetailsOpen()) {
            closeCompactDetails();
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    private boolean compactDetailsOpen() {
        return panelWidth < WIDE_THRESHOLD
                && (selectedEntry != null || selectedHistory != null || selectedRecent != null);
    }

    private void closeCompactDetails() {
        selectedEntry = null;
        selectedHistory = null;
        selectedRecent = null;
        updateControlState();
        setInitialFocus(searchBox);
    }

    private void toggleOnboarding() {
        onboardingView = !onboardingView;
        onboardingScroll = 0;
        updateControlState();
        setInitialFocus(onboardingView ? onboardingDismissButton : searchBox);
        triggerImmediateNarration(true);
    }

    private void dismissOnboarding() {
        ONBOARDING_PREFERENCE.dismissOnboarding();
        onboardingView = false;
        updateControlState();
        setInitialFocus(searchBox);
        triggerImmediateNarration(true);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    private record Row(Button button, BlueprintJournalEntry entry) {
    }

    private enum JournalView {
        CURRENT,
        RECENT,
        UNAVAILABLE;

        private JournalView next(BlueprintJournalSnapshot snapshot) {
            JournalView candidate = this;
            do {
                candidate = values()[(candidate.ordinal() + 1) % values().length];
            } while (!candidate.available(snapshot) && candidate != this);
            return candidate;
        }

        private boolean available(BlueprintJournalSnapshot snapshot) {
            return switch (this) {
                case CURRENT -> true;
                case RECENT -> snapshot != null && !snapshot.recentUnlocks().isEmpty();
                case UNAVAILABLE -> snapshot != null && !snapshot.unavailableHistory().isEmpty();
            };
        }

        private int availableViewCount(BlueprintJournalSnapshot snapshot) {
            int count = 1;
            if (snapshot != null && !snapshot.recentUnlocks().isEmpty()) {
                count++;
            }
            if (snapshot != null && !snapshot.unavailableHistory().isEmpty()) {
                count++;
            }
            return count;
        }
    }

    private static boolean earlierResearchRequired() {
        return com.gamergaming.taczweaponblueprints.init.ModConfigs.BLUEPRINT
                .progressionSnapshot().requireEarlierResearch();
    }
}
