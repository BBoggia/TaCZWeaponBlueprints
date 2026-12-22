package com.gamergaming.taczweaponblueprints.client;

import java.util.ArrayList;
import com.gamergaming.taczweaponblueprints.network.ProjectPage;
import com.gamergaming.taczweaponblueprints.progression.project.ProjectProgress;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

import com.gamergaming.taczweaponblueprints.client.ui.UiButton;
import com.gamergaming.taczweaponblueprints.client.ui.UiDraw;
import com.gamergaming.taczweaponblueprints.client.ui.UiSheet;
import com.gamergaming.taczweaponblueprints.client.ui.UiTheme;
import com.gamergaming.taczweaponblueprints.menu.ResearchBenchMenu;
import com.gamergaming.taczweaponblueprints.menu.ResearchBenchResearchAction;
import com.gamergaming.taczweaponblueprints.menu.ResearchSelectionPreview;
import com.gamergaming.taczweaponblueprints.network.ResearchBenchActionPacket;
import com.gamergaming.taczweaponblueprints.research.tree.ResearchTechTreeContract.Domain;
import com.gamergaming.taczweaponblueprints.research.tree.ResearchTechTreePresentation;
import com.gamergaming.taczweaponblueprints.research.tree.ResearchTreeGraph;
import com.gamergaming.taczweaponblueprints.util.ItemNameFilterHelper;

import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.narration.NarratedElementType;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import com.gamergaming.taczweaponblueprints.research.catalog.UnlockKey;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.player.Inventory;
import com.gamergaming.taczweaponblueprints.network.NetworkHandler;

/**
 * The Tech Tree drawn as a drafting sheet: family lanes across, tiers down, a gate bar above each tier.
 * The server still owns selection, pricing and research; this screen only presents them.
 */
public final class TechTreeSheetScreen extends AbstractContainerScreen<ResearchBenchMenu>
        implements ResearchBenchActionResultListener, ResearchBenchPreviewListener, ResearchAffordabilityListener {
    private static final String BENCH = "gui.taczweaponblueprints.research_bench.";
    private static final String TREE = BENCH + "tree.";
    private static final String SHEET = "gui.taczweaponblueprints.tech_tree.";
    private static final int BAR_HEIGHT = 24;
    private TechTreeToolbar.Panel panel;
    private boolean optionsOpen, roomySpacing, focusedLinks, showGrid, resumeSearch;
    private ResearchSheetCamera.View originalView, dockedView;
    private final ResearchSheetReview review = new ResearchSheetReview();
    private final ResearchTreeRouteReviewState route = new ResearchTreeRouteReviewState();
    private ResearchSheetReview.Offer routeOffer;
    private com.gamergaming.taczweaponblueprints.progression.ResearchGuidanceSnapshot quotedClassic;
    private static final String VIEW = SHEET + "view.";
    private static final String BUY = SHEET + "purchase.";
    private static final int SEARCH_HEIGHT = 44;
    private static final int FEEDBACK_TICKS = 80;
    /** The strip under the sheet that says what to do next. */
    private static final int GUIDE_HEIGHT = 20;

    private final Inventory inventory;
    private final ResearchTreeNodeArt art = new ResearchTreeNodeArt();
    private final Map<ResourceLocation, String> names = new HashMap<>();
    private final Map<Domain, UiButton> domainButtons = new java.util.EnumMap<>(Domain.class);
    private int domainsRight;
    private Component gateTooltip;
    private TechTreeSheetLayout layout = TechTreeSheetLayout.EMPTY;
    private ResearchTreeGraph graph = ResearchTreeGraph.EMPTY;
    private List<ResearchTechTreePresentation.DomainView> domains = List.of();
    private final Map<ResourceLocation, Domain> domainIndex = new HashMap<>();
    private List<Object> inspectorContentKey = List.of();
    private long builtGeneration = Long.MIN_VALUE;
    private Domain domain = Domain.WEAPONS;
    private List<TechTreeCategory> categories = List.of();
    private record CategoryHelp(Button button, Tooltip tooltip, Component text) {}
    private CategoryHelp categoryHelp;
    private final ResearchSheetSelection selection = new ResearchSheetSelection();
    private UiButton researchButton;
    private UiButton nextButton;
    private List<TechTreeGuidance.Entry> guideEntries = List.of();
    private TechTreeGuidance.Advice advice = TechTreeGuidance.advise(List.of());
    private boolean legendOpen, showNavigationHint;
    /** False on a narrow window, where the balance moves down to the guide strip. */
    private boolean balanceInBar = true;
    private int legendX, legendY, legendWidth, legendHeight;
    private boolean showTitle = true, showTag = true;
    private boolean rowsAreBenchTiers;
    /** The lane grouping is a personal setting, so it survives closing the bench and restarting the game. */
    private TechTreeSheetLayout.Arrangement arrangement = TechTreeSheetLayout.Arrangement.BRANCHES;
    private final ResearchPurchaseConfirmation confirmation = new ResearchPurchaseConfirmation();
    private ResearchTreeInspectorBody inspectorBody;
    private int inspectorScroll, savedInspectorScroll = -1;
    private PendingMaterialPage materialPage;
    private int materialPageTicks;
    private record PendingMaterialPage(ResourceLocation target, int offset, long generation) { }
    private List<net.minecraft.world.item.ItemStack> affordabilityInventory = List.of();
    private boolean viewportDirty = true;
    private ResearchSheetCamera.View previousView;
    private Object guidanceEvidence, guidanceLayout, guidanceQuote, guidanceSelection, guidanceButton;
    private int guidanceTier;
    private boolean guidanceFailed, guidanceMode;
    private int affordabilityBalance = -1, affordabilityDelay;
    private long affordabilityGeneration = Long.MIN_VALUE;
    private Object affordabilityCurrency;
    private boolean affordabilityInitialized, affordabilityCreative, affordabilityMode;

    private int sheetX, sheetY, sheetWidth, sheetHeight;
    private int barRight;
    private final ResearchSheetCamera camera = new ResearchSheetCamera();
    private final ResearchSheetNavigation navigation = new ResearchSheetNavigation();
    private final ResearchTreeGestureTracker gesture = new ResearchTreeGestureTracker();
    private UiButton zoomIn, zoomOut, fitButton, actualButton, backButton;
    private long lastFrame;
    private double dragFromX, dragFromY;
    private boolean scrollToPan, fitKeyDown, backKeyDown;
    private net.minecraft.client.gui.components.EditBox searchBox;
    private boolean searchOpen;
    private int savedSearchCursor;
    private String searchText = "";
    private java.util.Set<ResourceLocation> matches = java.util.Set.of();
    /** Ticks until a keyboard selection is sent, so holding an arrow key does not flood the server. */
    private int selectDelay;
    private Component feedback = Component.empty();
    private int feedbackColor = UiTheme.TEXT_MUTED;
    private int feedbackTicks;

    public TechTreeSheetScreen(ResearchBenchMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
        this.inventory = inventory;
        map = new ResearchMapSession(menu.containerId, ResearchMapPublication::send);
        presentation = new ResearchMapPresentation(map);
    }

    @Override
    protected void init() {
        cancelGesture();
        imageWidth = width;
        imageHeight = height;
        super.init();
        sheetX = 0;
        sheetY = BAR_HEIGHT;
        sheetHeight = height - BAR_HEIGHT - GUIDE_HEIGHT;
        cancelHold(false);
        selection.restore(menu.selectedBlueprint());
        showNavigationHint |= !readOnly() && ResearchTreeGuidancePreference.client().claimTechTreeLegend();
        var options = com.gamergaming.taczweaponblueprints.init.ModConfigs.RESEARCH_TREE_CLIENT;
        arrangement = options.techTreeLanes.get() == TechTreeLaneMode.TYPES
                ? TechTreeSheetLayout.Arrangement.FAMILIES : TechTreeSheetLayout.Arrangement.BRANCHES;
        roomySpacing = options.roomySpacing.get();
        focusedLinks = options.focusedLinks.get();
        showGrid = options.showBackgroundGrid.get();
        originalView = dockedView = null;
        scrollToPan = options.scrollToPan.get();
        camera.animated(!options.reduceMotion.get());
        lastFrame = net.minecraft.Util.getMillis();
        rebuild(true);
        buildWidgets();
        locateJournalTarget();
    }

    private BlueprintJournalScreen journalParent;
    private ResourceLocation journalTarget;

    static boolean spectatorMapBlocked(net.minecraft.client.Minecraft mc) {
        return mc != null && mc.player != null && mc.player.isSpectator()
                && (!ResearchMapPublication.announced() || ResearchMapPublication.enabled());
    }

    static void openJournal(BlueprintJournalScreen parent, ResourceLocation target) {
        var mc = net.minecraft.client.Minecraft.getInstance();
        if (mc.player == null || mc.player.containerMenu != mc.player.inventoryMenu || spectatorMapBlocked(mc)) return;
        var inventory = mc.player.getInventory();
        // A local layout adapter only. Never install a container on the player.
        var screen = new TechTreeSheetScreen(ResearchBenchMenu.portable(-1,inventory), inventory,
                ResearchMapPublication.label("read_only"));
        screen.journalParent = parent;
        screen.journalTarget = target;
        mc.setScreen(screen);
    }

    private boolean readOnly() { return journalParent != null; }

    private void locateJournalTarget() {
        if (journalTarget == null || !announced || mixed && !map.loaded()) return;
        var id = journalTarget;
        journalTarget = null;
        var reward = UnlockKey.blueprint(id);
        var owner = mixed ? map.owner(reward) : Optional.<ProjectPage.Tile>empty();
        if (owner.isPresent()) followRequirement(ResourceLocation.tryParse(owner.get().id()),reward);
        else if (domainIndex.containsKey(id) && graph.node(id).filter(node -> node.visibility().revealsIdentity()).isPresent())
            followRequirement(id);
        else showFeedback(ResearchMapPublication.label("not_visible"),UiTheme.TEXT_MUTED,100);
    }

    private Component journalHelp() {
        if (researchOff()) return Component.translatable(SHEET+"category.browse");
        return com.gamergaming.taczweaponblueprints.init.ModConfigs.BLUEPRINT.stationSetup().research()
                == com.gamergaming.taczweaponblueprints.progression.StationSetup.ResearchAccess.PORTABLE
                ? ResearchMapPresentation.label("portable_help",BlueprintJournalKeyMappings.OPEN_JOURNAL.getTranslatedKeyMessage())
                : ResearchMapPublication.label("bench_help");
    }

    @Override public void onClose() {
        if (readOnly()) minecraft.setScreen(journalParent);
        else super.onClose();
    }

    private final ResearchMapSession map;
    private final ResearchMapPresentation presentation;
    private boolean mixed, announced;
    private int publicationWait;
    private Component otherReceipt;
    private boolean classicPrint;
    private int otherReceiptTicks;
    private int mapRevision;
    private boolean inspectAfterLoad;
    private Object language;
    private long artGeneration = -1;
    private int[] learnedByTier = new int[0], learnedByLane = new int[0];
    private List<TechTreeSheetLayout.Tile> readingOrder = List.of();

    void receiveMap(ProjectPage page) {
        if (map.paying() || currentMap() && page.generation() == builtGeneration) {
            map.accept(page);
        }
    }

    private int inspectedBalance, inspectedRevision;
    private boolean inspectedCreative;

    private void inspectOwner(ResourceLocation id) {
        if (readOnly()) return;
        if (map.tile(id) == null) return;
        if (map.paying() || map.readingList()) {
            inspectAfterLoad = true;
            return;
        }
        inspectedRevision = menu.projectResourceRevision();
        inspectedBalance = currencyBalance();
        inspectedCreative = creative();
        map.inspect(id);
    }

    private boolean resourcesChanged() {
        // The server watches payment alternatives and print capacity, even for a refused offer.
        return inspectedRevision != menu.projectResourceRevision()
                || inspectedBalance != currencyBalance() || inspectedCreative != creative();
    }

    private boolean currentMap() {
        return mixed && ResearchMapPublication.enabled() && map.generation() == ClientResearchState.publication().generation();
    }

    /** A missing mode header is not evidence of a switch to Classic. Keep the private
     * anchor, but never carry an offer or enable interaction across generations. */
    private boolean waitingForPublication() {
        if (ResearchMapPublication.announced()) return false;
        if (announced) {
            announced = false;
            cancelHold(false);
            cancelGesture();
            if (mixed) map.suspend();
            if (researchButton != null) researchButton.active = false;
        }
        return true;
    }

    private boolean staleInput() {
        return researchButton != null && (!announced || !ResearchMapPublication.announced()
                || builtGeneration != ClientResearchState.publication().generation());
    }

    private boolean refreshMapNeeded() {
        return ClientResearchState.publication().generation() != builtGeneration
                || ResearchMapPublication.announced() != announced || mixed != ResearchMapPublication.enabled()
                || mixed && mapRevision != map.revision()
                || language != net.minecraft.locale.Language.getInstance()
                || artGeneration != ResearchTreeNodeArt.reloadGeneration();
    }

    private void refreshPublication() {
        var oldPanel = panel;
        var oldLayout = layout;
        var oldCategories = categories;
        var oldDomain = domain;
        var oldLanguage = language;
        boolean wasMixed = mixed;
        rebuild(false);
        if (panel != oldPanel || layout != oldLayout || !categories.equals(oldCategories) || oldDomain != domain
                || oldLanguage != language || wasMixed != mixed) {
            buildWidgets();
        } else {
            refreshMatches();
            updateResearchButton();
            refreshInspector();
        }
        locateJournalTarget();
    }

    private void refreshMap() {
        if (!currentMap() || map.paying() || map.readingList()) return;
        cancelHold(false);
        resetReview();
        feedback = Component.empty();
        feedbackTicks = 0;
        inspectAfterLoad = selection.selected().isPresent();
        map.reset(builtGeneration, ResearchMapPublication.disclosure());
        updateResearchButton();
        refreshInspector();
    }

    private boolean retryMap() {
        return mixed && !map.waiting() && ("changed".equals(map.status()) || "busy".equals(map.status()));
    }

    // The overlay owns every registered control while open. Keep its widgets in
    // the normal focus and narration lists but draw them together above 3D items.
    private <T extends net.minecraft.client.gui.components.AbstractWidget> T sheetWidget(T widget) {
        return optionsOpen || modal() ? addWidget(widget) : addRenderableWidget(widget);
    }

    private void buildWidgets() {
        cancelHold(false);
        // Rebuilding must not interrupt typing: without focus, the next letter would act as a hotkey.
        boolean inspectorFocused = inspectorBody != null && inspectorBody.isFocused();
        boolean typing = searchBox != null && searchBox.isFocused();
        if (typing) savedSearchCursor = searchBox.getCursorPosition();
        int cursor = savedSearchCursor;
        Domain focusedTab = null;
        for (var entry : domainButtons.entrySet()) {
            if (entry.getValue() == getFocused()) focusedTab = entry.getKey();
        }
        closeCategoryHelp();
        setFocused(null);
        clearWidgets();
        domainButtons.clear();
        zoomIn = zoomOut = actualButton = fitButton = backButton = nextButton = null;
        searchBox = null;
        if (optionsOpen || modal()) {
            resumeSearch |= typing;
            if (optionsOpen) buildOptions();
            else buildInspector(inspectorFocused);
            return;
        }
        typing |= resumeSearch;
        resumeSearch = false;
        int close = width - 20;
        UiButton closeButton = sheetWidget(UiButton.secondary(close, 4, 16, 16, Component.literal("×"),
                ignored -> onClose()));
        closeButton.setTooltip(Tooltip.create(Component.translatable(BENCH + "close")));
        UiButton legendButton = sheetWidget(UiButton.secondary(
                close - 36, 4, 16, 16, Component.literal("?"), ignored -> {
                    if (searchOpen) toggleSearch();
                    legendOpen = !legendOpen;
                    buildWidgets();
                }));
        legendButton.setSelected(legendOpen);
        legendButton.setTooltip(Tooltip.create(Component.translatable(SHEET + "legend.tooltip")));
        int controls = close - 38;
        var options = Component.translatable(VIEW + "options");
        int size = Math.min(76, Math.max(40, font.width(options) + 10));
        var settings = sheetWidget(UiButton.secondary(controls -= size, 4, size, 16, options,
                ignored -> toggleOptions()));
        settings.setTooltip(Tooltip.create(Component.translatable(VIEW + "tooltip")));
        if (width >= 520) {
            actualButton = cameraButton(controls -= 26, 24, Component.literal("1:1"), "actual", camera::actualSize);
            fitButton = cameraButton(controls -= 28, 26, Component.translatable(SHEET + "fit"), "overview", camera::toggleFit);
            zoomIn = cameraButton(controls -= 18, 16, Component.literal("+"), "zoom_in", () -> camera.zoom(1));
            zoomOut = cameraButton(controls -= 18, 16, Component.literal("−"), "zoom_out", () -> camera.zoom(-1));
        }
        backButton = cameraButton(controls -= 20, 18, Component.literal("←"), "back", this::goBack);
        updateCameraButtons();
        UiButton searchButton = sheetWidget(UiButton.secondary(close - 18, 4, 16, 16,
                Component.literal("⌕"), ignored -> toggleSearch()));
        searchButton.setSelected(searchOpen);
        searchButton.setTooltip(Tooltip.create(Component.translatable(
                TREE + (searchOpen ? "search.close" : "search.toggle"))));
        searchBox = null;
        if (searchOpen) {
            searchBox = sheetWidget(new net.minecraft.client.gui.components.EditBox(font,
                    sheetX + 13, sheetY + TechTreeSheetLayout.HEADER_HEIGHT + 10, 104, 10,
                    Component.translatable(TREE + "search.toggle")));
            searchBox.setBordered(false);
            searchBox.setTextColor(UiTheme.TEXT);
            searchBox.setMaxLength(256);
            searchBox.setHint(Component.translatable("gui.taczweaponblueprints.journal.search"));
            searchBox.setValue(searchText);
            searchBox.setResponder(value -> {
                hitIndex = 0;
                searchText = value;
                refreshMatches();
            });
            buildResults();
        }
        refreshMatches();

        int domainWidth = categories.stream().mapToInt(tab -> font.width(categoryLabel(tab, false)) + 14).sum();
        barRight = controls - 2;
        int tierSpace = menu.portable() ? 0 : font.width(tierLabel()) + 14;
        int balanceSpace = font.width(ClientResearchCurrency.text(TREE + "balance", currencyBalance())) + 8;
        int room = barRight - 16 - 22 * categories.size();
        showTag = tierSpace > 0 && room >= tierSpace;
        if (showTag) room -= tierSpace;
        int reserve = room >= balanceSpace ? balanceSpace : 0;
        showTitle = barRight - 16 - domainWidth - (showTag ? tierSpace : 0) - reserve >= font.width(title) + 8;
        var toolbar = TechTreeToolbar.fit(barRight - (showTag ? tierSpace : 0) - reserve, 0, domainWidth, categories.size());
        int x = 8 + (showTitle ? font.width(title) + 8 : 0) + (showTag ? font.width(tierLabel()) + 14 : 0);
        for (var tab : categories) {
            Component label = categoryLabel(tab, toolbar.compactDomains());
            int buttonWidth = toolbar.compactDomains()
                    ? Math.min(font.width(label) + 12, toolbar.maxDomainWidth()) : font.width(label) + 12;
            Domain target = tab.domain();
            UiButton button = UiButton.secondary(x, 4, buttonWidth, 16, label, source -> activateCategory(target));
            button.setTooltip(Tooltip.create(categorySummary(tab)));
            button.setSelected(tab.browsable() && tab.domain() == domain);
            domainButtons.put(target, sheetWidget(button));
            x += buttonWidth + 2;
        }
        domainsRight = domainButtons.isEmpty() ? 0 : x + 6;
        buildInspector(inspectorFocused);
        Component next = Component.translatable(SHEET + "guide.next");
        int nextWidth = font.width(next) + 12;
        nextButton = sheetWidget(UiButton.secondary(sheetX + sheetWidth - nextWidth - 4,
                height - GUIDE_HEIGHT + 2, nextWidth, 16, next, ignored -> jumpToNextReady()));
        nextButton.setTooltip(Tooltip.create(Component.translatable(SHEET + "guide.next.tooltip")));
        refreshGuidance();
        if (typing && searchBox != null) {
            setFocused(searchBox);
            searchBox.setCursorPosition(Math.min(cursor, searchBox.getValue().length()));
            searchBox.setHighlightPos(searchBox.getCursorPosition());
        } else if (focusedTab != null) {
            setFocused(domainButtons.get(focusedTab));
        }
    }

    private boolean modal() { return panel != null && panel.modal(); }

    private void buildInspector(boolean focused) {
        researchButton = UiButton.primary(panel == null ? 0 : panel.x() + 10, panel == null ? 0 : panel.bottom() - 29,
                panel == null ? 1 : panel.width() - 20, 20, Component.empty(), ignored -> primaryAction(false));
        researchButton.visible = researchButton.active = false;
        if (panel == null) {
            inspectorContentKey = List.of();
            if (inspectorBody != null) inspectorBody.visible = false;
            return;
        }
        var close = sheetWidget(UiButton.secondary(panel.x() + panel.width() - 24, panel.y() + 7,
                16, 16, Component.literal("×"), ignored -> dismissInspector()));
        close.setTooltip(Tooltip.create(Component.translatable(VIEW + "dismiss")));
        if (inspectorBody == null) {
            inspectorBody = new ResearchTreeInspectorBody(font, this::followRequirement,
                    value -> inspectorScroll = value, this::requestMaterialPage);
            inspectorBody.icons(art, presentation);
            inspectorBody.onAbout(() -> {
                review.toggleAbout();
                refreshInspector();
                if (review.about()) inspectorBody.revealAbout();
            });
            inspectorBody.onStep(index -> {
                review.toggle(index);
                refreshInspector();
            });
        }
        sizeInspectorBody();
        sheetWidget(inspectorBody);
        sheetWidget(researchButton);
        updateResearchButton();
        refreshInspector();
        if (focused && inspectorBody.visible) setFocused(inspectorBody);
    }

    private void sizeInspectorBody() {
        int bottom = readOnly() && !map.listFailed() ? panel.bottom() : researchButton.getY();
        inspectorBody.bounds(new ResearchTreeScreenLayout.Rect(panel.x() + 10, panel.y() + 42,
                panel.width() - 20, Math.max(1, bottom - panel.y() - 48)));
    }

    private void syncPanel(boolean rebuildWidgets) {
        var next = selection.selected().isPresent() && !layout.tiles().isEmpty()
                ? TechTreeToolbar.panel(width, height) : null;
        sheetWidth = next == null ? width : next.sheetWidth(width);
        if (java.util.Objects.equals(panel, next)) return;
        if (next != null && panel == null) originalView = camera.snapshot();
        panel = next;
        if (!rebuildWidgets) return;
        cancelGesture();
        boolean restore = panel == null && originalView != null && camera.snapshot().equals(dockedView);
        bindCamera();
        if (restore) camera.restore(originalView);
        dockedView = panel == null ? null : camera.snapshot();
        buildWidgets();
    }

    private void dismissInspector() {
        clearDomainSelection();
        syncPanel(true);
    }

    private void toggleOptions() {
        cancelGesture();
        cancelHold(false);
        legendOpen = false;
        optionsOpen = !optionsOpen;
        buildWidgets();
    }

    private void option(int x, int y, String key, Runnable action) {
        var button = sheetWidget(UiButton.secondary(x,y,232,17,Component.translatable(VIEW + key), ignored -> {
            action.run();
            buildWidgets();
        }));
        button.setTooltip(Tooltip.create(Component.translatable(VIEW + key + ".tooltip")));
    }

    private void buildOptions() {
        int x = (width - 232) / 2, y = (height - 204) / 2 + 21;
        var config = com.gamergaming.taczweaponblueprints.init.ModConfigs.RESEARCH_TREE_CLIENT;
        boolean branches = arrangement == TechTreeSheetLayout.Arrangement.BRANCHES;
        option(x,y,branches ? "branches" : "types", () -> {
            arrangement = branches ? TechTreeSheetLayout.Arrangement.FAMILIES : TechTreeSheetLayout.Arrangement.BRANCHES;
            config.chooseTechTreeLanes(branches ? TechTreeLaneMode.TYPES : TechTreeLaneMode.BRANCHES);
            originalView = null;
            rebuild(true);
        });
        option(x,y+20,focusedLinks ? "focused" : "all", () -> {
            config.toggleSheetOption(config.focusedLinks);
            focusedLinks = config.focusedLinks.get();
        });
        option(x,y+40,roomySpacing ? "roomy" : "compact", () -> {
            config.toggleSheetOption(config.roomySpacing);
            roomySpacing = config.roomySpacing.get();
            originalView = null;
            rebuild(true);
        });
        option(x,y+60,showGrid ? "grid" : "plain", () -> {
            config.toggleSheetOption(config.showBackgroundGrid);
            showGrid = config.showBackgroundGrid.get();
        });
        option(x,y+80,scrollToPan ? "pan" : "zoom", () -> {
            config.toggleSheetOption(config.scrollToPan);
            scrollToPan = config.scrollToPan.get();
        });
        option(x,y+100,config.reduceMotion.get() ? "reduced" : "smooth", () -> {
            config.toggleSheetOption(config.reduceMotion);
            camera.animated(!config.reduceMotion.get());
        });
        zoomOut = optionCamera(x,y+124,"−","zoom_out", () -> camera.zoom(-1));
        zoomIn = optionCamera(x+59,y+124,"+","zoom_in", () -> camera.zoom(1));
        fitButton = optionCamera(x+118,y+124,Component.translatable(SHEET+"fit").getString(),"overview",camera::toggleFit);
        actualButton = optionCamera(x+177,y+124,"1:1","actual",camera::actualSize);
        updateCameraButtons();
        sheetWidget(UiButton.secondary(x,y+149,232,18,Component.translatable("gui.done"), ignored -> toggleOptions()));
    }

    private UiButton optionCamera(int x, int y, String text, String key, Runnable action) {
        var button = cameraButton(x,55,Component.literal(text),key,() -> { action.run(); toggleOptions(); });
        button.setY(y);
        return button;
    }

    private Component categoryName(Domain target) {
        return domains.stream().filter(view -> view.domain() == target).findFirst()
                .map(view -> title(view.translationKey(), view.title()))
                .orElseGet(() -> Component.translatable(SHEET + "domain." + target.name().toLowerCase(Locale.ROOT)));
    }

    private Component categoryLabel(TechTreeCategory tab, boolean compact) {
        Component name = compact
                ? Component.translatable(TREE + "domain." + tab.domain().name().toLowerCase(Locale.ROOT) + ".short")
                : categoryName(tab.domain());
        return tab.browsable() ? name : Component.translatable(SHEET + "category.help", name);
    }

    private Component categorySummary(TechTreeCategory tab) {
        Component name = categoryName(tab.domain());
        return switch (tab.state()) {
            case LOADING -> Component.translatable(SHEET + "category.loading", name);
            case VISIBLE -> Component.translatable(TREE + (domain == tab.domain()
                    ? "domain.selected" : "domain.available"), name);
            case EMPTY -> Component.translatable(TREE + "domain.tooltip.unavailable", name);
            case ALL_DISABLED -> Component.translatable(SHEET + "category.off", name);
            case SERVER_DISABLED -> Component.translatable(TREE + "domain.tooltip.server_disabled", name);
            case PROFILE_DISABLED -> Component.translatable(TREE + "domain.tooltip.profile_disabled", name);
            case PROFILE_UNAVAILABLE -> Component.translatable(TREE + "domain.tooltip.profile_unavailable", name);
        };
    }

    private Component categoryAdvice(TechTreeCategory tab) {
        boolean operator = minecraft.player != null && minecraft.player.hasPermissions(2);
        String key = switch (tab.state()) {
            case LOADING -> "wait";
            case EMPTY -> "empty";
            case PROFILE_UNAVAILABLE -> operator ? "profile" : "ask_profile";
            case ALL_DISABLED -> operator ? "settings" : "ask_settings";
            case SERVER_DISABLED, PROFILE_DISABLED -> tab.domain() == Domain.WEAPONS
                    ? (operator ? "profile" : "ask_profile") : (operator ? "enable" : "ask");
            case VISIBLE -> "empty";
        };
        if (!key.equals("enable") && !key.equals("ask")) return Component.translatable(SHEET + "category." + key);
        Component setting = Component.translatable("config.taczweaponblueprints.blueprint."
                + (tab.domain() == Domain.AMMO ? "ammoResearch" : "attachmentResearch"));
        return Component.translatable(SHEET + "category." + key, setting);
    }

    private void activateCategory(Domain target) {
        if (ClientResearchState.publication().generation() != builtGeneration) {
            rebuild(false);
            buildWidgets();
        }
        var source = domainButtons.get(target);
        if (source == null) return;
        var tab = categories.stream().filter(item -> item.domain() == target).findFirst().orElseThrow();
        closeCategoryHelp();
        if (tab.browsable()) {
            showDomain(tab.domain());
            return;
        }
        cancelHold(false);
        categoryHelp = new CategoryHelp(source, source.getTooltip(),
                categorySummary(tab).copy().append("\n").append(categoryAdvice(tab)));
        source.setTooltip(null);
        triggerImmediateNarration(true);
    }

    private void closeCategoryHelp() {
        if (categoryHelp != null) categoryHelp.button().setTooltip(categoryHelp.tooltip());
        categoryHelp = null;
    }

    private void renderCategoryHelp(GuiGraphics graphics) {
        int w = Math.min(248, width - 12);
        int x = Math.min(categoryHelp.button().getX(), width - w - 6);
        var lines = font.split(categoryHelp.text(), w - 16);
        var close = font.split(Component.translatable(SHEET + "category.dismiss"), w - 16);
        int step = font.lineHeight + 1;
        graphics.pose().pushPose();
        graphics.pose().translate(0, 0, 350);
        UiDraw.raisedPanel(graphics, x, BAR_HEIGHT, w, 20 + (lines.size() + close.size()) * step);
        int y = BAR_HEIGHT + 8;
        for (var line : lines) {
            graphics.drawString(font, line, x + 8, y, UiTheme.TEXT, false);
            y += step;
        }
        for (var line : close) {
            graphics.drawString(font, line, x + 8, y + 4, UiTheme.MANILA, false);
            y += step;
        }
        graphics.pose().popPose();
    }

    // ---- hold to confirm ----

    private boolean holdRequired() {
        return com.gamergaming.taczweaponblueprints.init.ModConfigs.RESEARCH_TREE_CLIENT.holdToResearchEnabled();
    }

    @Override
    public void setFocused(net.minecraft.client.gui.components.events.GuiEventListener next) {
        if (next != getFocused() && confirmation != null && confirmation.pressed() && confirmation.byKey())
            confirmation.cancel();
        super.setFocused(next);
    }

    private void beginHold(boolean byKey) {
        if (mixed) {
            if (currentMap() && researchButton.active) selection.selected().ifPresent(id ->
                    confirmation.beginToken(id, map.token(), byKey, net.minecraft.Util.getMillis(), Math.max(1,
                            com.gamergaming.taczweaponblueprints.init.ModConfigs.RESEARCH_TREE_CLIENT.holdDurationMillis())));
            return;
        }
        if (researchButton.active && !selection.failed()) {
            confirmation.begin(currentPreview(), byKey, net.minecraft.Util.getMillis(), Math.max(1,
                    com.gamergaming.taczweaponblueprints.init.ModConfigs.RESEARCH_TREE_CLIENT.holdDurationMillis()));
        }
    }

    private void cancelHold(boolean released) {
        boolean early = confirmation.holding(net.minecraft.Util.getMillis());
        if (released) confirmation.release(); else confirmation.cancel();
        if (released && early) showFeedback(Component.translatable(SHEET + "hold.keep_holding"),
                UiTheme.TEXT_MUTED, FEEDBACK_TICKS);
    }

    private ResearchSelectionPreview currentPreview() {
        return selection.selected().flatMap(graph::node).flatMap(this::previewFor).orElse(ResearchSelectionPreview.EMPTY);
    }

    private void updateHold(GuiGraphics graphics, int mouseX, int mouseY) {
        if (!confirmation.pressed()) return;
        if (!minecraft.isWindowActive()) { confirmation.cancel(); return; }
        long window = minecraft.getWindow().getWindow();
        boolean down = confirmation.byKey()
                ? com.mojang.blaze3d.platform.InputConstants.isKeyDown(window, confirmation.activationKey())
                : org.lwjgl.glfw.GLFW.glfwGetMouseButton(window, 0) == org.lwjgl.glfw.GLFW.GLFW_PRESS;
        if (!down) { confirmation.release(); return; }
        if (legendOpen || categoryHelp != null || !researchButton.active
                || confirmation.byKey() && getFocused() != null && getFocused() != researchButton
                || !confirmation.byKey() && !researchButton.isMouseOver(mouseX, mouseY)) {
            confirmation.cancel(); return;
        }
        long now = net.minecraft.Util.getMillis();
        if (mixed) {
            if (currentMap() && confirmation.advanceToken(map.token(), now)) requestResearch();
        } else confirmation.advance(currentPreview(), now).ifPresent(this::requestResearch);
        float progress = confirmation.progress(now);
        if (progress < 0) return;
        int left = researchButton.getX() + 2, bottom = researchButton.getY() + researchButton.getHeight() - 3;
        int filled = Math.round((researchButton.getWidth() - 4) * progress);
        graphics.fill(left, bottom - 2, left + filled, bottom, UiTheme.AMBER_TEXT);
    }

    // ---- guidance ----

    /** Re-reads what the player can do, in reading order, and picks the one line worth showing. */
    private void refreshGuidance() {
        if (mixed) {
            guideEntries = List.of();
            advice = TechTreeGuidance.advise(guideEntries);
            if (nextButton != null) nextButton.visible = false;
            return;
        }
        var evidence = ClientResearchAffordabilityState.snapshot();
        var quote = currentPreview();
        if (guidanceEvidence == evidence && guidanceLayout == layout && guidanceQuote == quote
                && guidanceButton == nextButton && selection.selected().equals(guidanceSelection)
                && guidanceTier == benchLevel() && guidanceMode == menu.routeGuidanceAvailable()
                && guidanceFailed == selection.failed()) return;
        guidanceEvidence = evidence;
        guidanceLayout = layout;
        guidanceQuote = quote;
        guidanceButton = nextButton;
        guidanceSelection = selection.selected();
        guidanceTier = benchLevel();
        guidanceMode = menu.routeGuidanceAvailable();
        guidanceFailed = selection.failed();
        List<TechTreeGuidance.Entry> entries = new ArrayList<>();
        for (var tile : readingOrder) {
            if (selection.failed() && selection.selected().filter(tile.nodeId()::equals).isPresent()) continue;
            graph.node(tile.nodeId()).ifPresent(node -> {
                var ready = readiness(node);
                int tier = previewFor(node).flatMap(p -> p.accessSummary().requiredTier())
                        .map(com.gamergaming.taczweaponblueprints.progression.workbench.ResearchWorkbenchTier::level)
                        .orElse(node.benchTier());
                entries.add(new TechTreeGuidance.Entry(node.blueprintId(), ready.tile(),
                        ready.message() == ResearchTreeSelectedNodePresenter.Message.WORKBENCH_TIER_REQUIRED,
                        ready.quotedCost(), tier, ready.message()));
            });
        }
        guideEntries = entries;
        advice = TechTreeGuidance.advise(entries);
        if (nextButton != null) {
            nextButton.visible = panel == null && adviceIsActionable() && advice.target().isPresent();
        }
    }

    private void jumpToNextReady() {
        if (mixed || researchOff() || advice.readyCount() == 0) return;
        TechTreeGuidance.next(guideEntries, selection.selected()).ifPresent(id -> {
            setFocused(null);
            select(id);
            layout.tile(id).ifPresent(camera::reveal);
        });
    }

    private Component receiptText(ResearchMapSession.Receipt receipt) {
        Component result = ResearchMapPublication.label(receipt.status().key());
        return receipt.paid() == 0 ? result : Component.translatable(BUY+"paid",result,receipt.paid(),
                com.gamergaming.taczweaponblueprints.progression.currency.ResearchCurrencyText.name(ClientResearchCurrency.policy()));
    }

    private void showOtherReceipt(String title, Component result) {
        otherReceipt = title.isBlank() ? result : Component.literal(title + " · ").append(result);
        otherReceiptTicks = FEEDBACK_TICKS;
        minecraft.getNarrator().sayNow(otherReceipt);
    }

    private Component adviceText() {
        if (!mixed && feedbackTicks > 0) return feedback;
        if (mixed) {
            if (!feedback.getString().isEmpty()) return feedback;
            if (researchOff()) return Component.translatable(SHEET+"category.browse");
            return ResearchMapPublication.label(map.paying() ? "submitting" : "search_hint");
        }
        if (researchOff()) return Component.translatable(SHEET + "category.browse");
        String targetName = advice.target().flatMap(graph::node).map(this::name).orElse("");
        return switch (advice.kind()) {
            case START -> advice.cost() < 0 ? Component.translatable(SHEET + "guide.start_check", targetName)
                    : advice.cost() > 0
                    ? ClientResearchCurrency.text(SHEET + "guide.start", targetName, advice.cost())
                    : Component.translatable(SHEET + "guide.start_free", targetName);
            case READY -> advice.readyCount() == 1
                    ? Component.translatable(SHEET + "guide.ready_one", targetName)
                    : Component.translatable(SHEET + "guide.ready", advice.readyCount());
            case SHORT -> advice.cost() < 0 ? Component.translatable(SHEET + "guide.short_check", targetName)
                    : ClientResearchCurrency.text(SHEET + "guide.short", targetName, advice.cost(),
                    currencyBalance());
            case BENCH -> Component.translatable(SHEET + "guide.bench", benchName(advice.benchTier()));
            case WAITING -> Component.translatable(SHEET + "guide.waiting");
            case COMPLETE -> Component.translatable(SHEET + "guide.complete");
            case CHECKING -> Component.translatable(SHEET + "guide.checking", targetName);
            case BLOCKED -> Component.translatable(SHEET + "guide.blocked", targetName);
        };
    }

    private boolean discoveryHint() {
        var config = com.gamergaming.taczweaponblueprints.init.ModConfigs.BLUEPRINT.progressionSnapshot();
        return config.discoveryTrackingEnabled() && !config.maximumUndiscoveredVisibility().revealsExactPolicy();
    }

    private boolean researchOff() {
        return !categories.isEmpty() && categories.get(0).state() == TechTreeCategory.State.ALL_DISABLED;
    }

    private boolean adviceIsActionable() {
        if (readOnly() || mixed || panel != null || researchOff()) return false;
        return advice.kind() == TechTreeGuidance.Kind.START || advice.kind() == TechTreeGuidance.Kind.READY;
    }

    private Component guideMessage() {
        if (mixed && map.listFailed()) return ResearchMapPublication.label("list_failed");
        if (otherReceipt != null) return otherReceipt;
        if (readOnly()) return feedbackTicks > 0 ? feedback : journalHelp();
        if (searchOpen && !searchText.isBlank() && hits.isEmpty() && discoveryHint())
            return ResearchMapPublication.label("discover");
        if (showNavigationHint && !searchOpen && selection.selected().isEmpty() && !researchOff()
                && feedbackTicks == 0 && otherReceipt == null
                && (mixed ? !map.paying() && !map.listFailed() : advice.kind()==TechTreeGuidance.Kind.WAITING))
            return Component.translatable(SHEET + "navigation_hint");
        return adviceText();
    }

    private void renderGuide(GuiGraphics graphics) {
        int y = height - GUIDE_HEIGHT;
        graphics.fill(sheetX, y, sheetX + sheetWidth, height, UiTheme.STEEL);
        graphics.fill(sheetX, y, sheetX + sheetWidth, y + 1, UiTheme.STEEL_DARKEST);
        if (layout.tiles().isEmpty()) {
            return;
        }
        if (panel != null && otherReceipt == null) {
            var hint = review.open() ? Component.translatable(BUY+"back")
                    : readOnly() ? ResearchMapPublication.label("read_only") : balanceInBar ? Component.translatable(VIEW + "dismiss")
                    : ClientResearchCurrency.text(TREE+"balance",currencyBalance());
            graphics.drawString(font,clip(hint.getString(),sheetWidth-16),8,y+6,UiTheme.TEXT_MUTED,false);
            return;
        }
        boolean actionable = feedbackTicks == 0 && adviceIsActionable();
        graphics.fill(sheetX + 8, y + 8, sheetX + 12, y + 12, actionable ? UiTheme.AMBER : UiTheme.TEXT_MUTED);
        int right = nextButton != null && nextButton.visible ? nextButton.getX() - 6 : sheetX + sheetWidth - 6;
        String text = guideMessage().getString();
        Component balance = ClientResearchCurrency.text(TREE + "balance",
                currencyBalance());
        // The advice comes first: the balance only joins it here when the bar had no room and both fit.
        if (!balanceInBar && sheetX + 18 + font.width(text) + 8 + font.width(balance) <= right) {
            right -= font.width(balance);
            graphics.drawString(font, balance, right, y + 6, UiTheme.MANILA, false);
            right -= 8;
        }
        graphics.drawString(font, clip(text, right - (sheetX + 18)), sheetX + 18, y + 6,
                actionable ? UiTheme.TEXT : UiTheme.TEXT_MUTED, false);
    }

    // ---- legend ----

    private static final String[] LEGEND_ROWS = {
        "ready", "open", "learned", "locked", "required", "either", "gate"
    };

    private static final String[] INDEPENDENT_ROWS = { "ready", "open", "learned", "gate" };

    private static boolean earlierResearchRequired() {
        return com.gamergaming.taczweaponblueprints.init.ModConfigs.BLUEPRINT
                .progressionSnapshot().requireEarlierResearch();
    }

    private static Component optionalResearchHint() {
        return Component.translatable("gui.taczweaponblueprints.research.earlier_optional");
    }

    private record Shortcut(Component key, Component action) {
        Shortcut(String key, String action) {
            this(Component.translatable(SHEET + "legend." + key), Component.translatable(SHEET + "legend." + action));
        }
    }

    private List<Shortcut> shortcuts() {
        var controls = new ArrayList<Shortcut>();
        boolean mac = net.minecraft.client.Minecraft.ON_OSX;
        if (!camera.fitted()) {
            controls.add(new Shortcut("drag", "pan"));
            if (scrollToPan) controls.add(new Shortcut("scroll", "pan"));
        }
        if (!scrollToPan) controls.add(new Shortcut("scroll", "zoom"));
        if (scrollToPan) controls.add(new Shortcut(mac ? "cmd_scroll" : "ctrl_scroll", "zoom"));
        controls.add(new Shortcut("f", camera.fitted() ? "return" : "fit"));
        controls.add(new Shortcut(mac ? "cmd_f" : "ctrl_f", "search"));
        controls.add(new Shortcut("esc", "close"));
        return controls;
    }

    private void renderLegend(GuiGraphics graphics) {
        boolean required = earlierResearchRequired();
        String[] rows = required ? LEGEND_ROWS : INDEPENDENT_ROWS;
        Component heading = required ? Component.translatable(SHEET + "legend.title") : optionalResearchHint();
        var keys = shortcuts();
        int rowHeight = sheetHeight < 210 ? 12 : 13;
        int keyWidth = 0;
        int actionWidth = 0;
        for (var shortcut : keys) {
            keyWidth = Math.max(keyWidth, font.width(shortcut.key()));
            actionWidth = Math.max(actionWidth, font.width(shortcut.action()));
        }
        int textWidth = Math.max(font.width(heading), keyWidth + 12 + actionWidth);
        for (String row : rows) {
            textWidth = Math.max(textWidth, 24 + font.width(Component.translatable(SHEET + "legend." + row)));
        }
        legendWidth = Math.min(sheetWidth - 8, Math.max(150, textWidth + 16));
        int inner = legendWidth - 16;
        int keyStep = font.lineHeight + 1;
        legendHeight = 8 + font.lineHeight + 5 + rows.length * rowHeight + 6 + keys.size() * keyStep + 7;
        legendX = sheetX + sheetWidth - legendWidth - 4;
        legendY = Math.max(sheetY, Math.min(sheetY + TechTreeSheetLayout.HEADER_HEIGHT + 4,
                sheetY + sheetHeight - legendHeight - 2));
        graphics.pose().pushPose();
        graphics.pose().translate(0.0F, 0.0F, 300.0F);
        UiDraw.raisedPanel(graphics, legendX, legendY, legendWidth, legendHeight);
        int left = legendX + 8;
        int line = legendY + 8;
        graphics.drawString(font, clip(heading.getString(), inner), left, line, UiTheme.MANILA, false);
        line += font.lineHeight + 5;
        for (String row : rows) {
            // Each sample sits on a scrap of sheet so it looks the way it does on the tree.
            graphics.fill(left, line - 1, left + 20, line + 11, UiTheme.SHEET);
            int midY = line + 5;
            switch (row) {
                case "ready", "open", "learned", "locked" -> {
                    var state = UiSheet.TileState.valueOf(row.toUpperCase(Locale.ROOT));
                    UiSheet.tile(graphics,left+3,line,14,10,state,false,false);
                    ResearchSheetTiles.mark(graphics,left+3,line,14,10,state,false);
                }
                case "required" -> UiSheet.wire(graphics, left + 2, midY, left + 17, midY, UiTheme.INK);
                case "either" -> UiSheet.dashedWire(graphics, left + 2, midY, left + 17, midY, UiTheme.INK);
                default -> UiSheet.padlock(graphics, left + 6, line + 1);
            }
            graphics.drawString(font, clip(Component.translatable(SHEET + "legend." + row).getString(), inner - 24),
                    left + 24, line + 1, UiTheme.TEXT, false);
            line += rowHeight;
        }
        line += 1;
        UiDraw.rule(graphics, left, line, inner);
        line += 5;
        int actionX = Math.min(keyWidth + 12, inner / 2 + 8);
        for (var shortcut : keys) {
            graphics.drawString(font, clip(shortcut.key().getString(), actionX - 5), left, line, UiTheme.MANILA, false);
            graphics.drawString(font, clip(shortcut.action().getString(), inner - actionX),
                    left + actionX, line, UiTheme.TEXT, false);
            line += keyStep;
        }
        graphics.pose().popPose();
    }

    private boolean overLegend(double x, double y) {
        return legendOpen && x >= legendX && x < legendX + legendWidth && y >= legendY && y < legendY + legendHeight;
    }

    private Component tierLabel() {
        return Component.translatable(BENCH + "workbench_tier", menu.workbenchTier().level());
    }

    /** Reads the current published tree. The view only moves when the domain or the selection asks it to. */
    private void rebuild(boolean recenter) {
        var publication = ClientResearchState.publication();
        if (!categories.isEmpty() && waitingForPublication()) return;
        announced = ResearchMapPublication.announced();
        boolean useMap = ResearchMapPublication.enabled();
        if (mixed != useMap || builtGeneration != publication.generation()) {
            cancelHold(false);
            inspectorContentKey = List.of();
            if (mixed != useMap) {
                if (mixed) map.suspend();
                clearDomainSelection();
                inspectAfterLoad = false;
                otherReceipt = null;
            }
        }
        mixed = useMap;
        if (mixed && map.generation() != publication.generation()) {
            if (!map.compatible(ResearchMapPublication.disclosure())) otherReceipt = null;
            map.reset(publication.generation(), ResearchMapPublication.disclosure());
            inspectAfterLoad = selection.selected().isPresent();
        }
        mapRevision = map.revision();
        boolean assetsChanged = language != net.minecraft.locale.Language.getInstance()
                || artGeneration != ResearchTreeNodeArt.reloadGeneration();
        language = net.minecraft.locale.Language.getInstance();
        artGeneration = ResearchTreeNodeArt.reloadGeneration();
        if (mixed && (assetsChanged || builtGeneration != publication.generation()))
            presentation.reload();
        builtGeneration = publication.generation();
        graph = publication.graph();
        domains = publication.techTree().domains();
        domainIndex.clear();
        domains.forEach(view -> view.lanes().forEach(lane -> lane.members().forEach(member ->
                domainIndex.put(member.nodeId(), view.domain()))));
        if (mixed) map.catalog().values().forEach(tile ->
                domainIndex.put(ResourceLocation.tryParse(tile.id()),tile.domain()));
        categories = TechTreeCategory.tabs(builtGeneration, java.util.Set.copyOf(domainIndex.values()),
                publication.domainAvailability());
        names.clear();
        var disclosure = ResearchMapPublication.disclosure();
        if (scope != null && !scope.equals(disclosure)) {
            navigation.clearHistory();
            matchedReward = null;
            searchText = "";
            if (searchBox != null) searchBox.setValue("");
        }
        scope = disclosure;
        rebuildIndex(announced && (!mixed || map.loaded()));
        if (selection.selected().isEmpty() && announced && (!mixed || map.loaded()) && !navigation.bound())
            navigation.lastDomain(activeProfile(), arrangement, mixed).filter(domainIndex::containsValue)
                    .ifPresent(value -> domain = value);
        if (recenter || inspectAfterLoad) selection.selected().map(domainIndex::get).ifPresent(value -> domain = value);
        if (!domainIndex.containsValue(domain) && !domainIndex.isEmpty()) {
            domain = categories.stream().filter(TechTreeCategory::browsable).map(TechTreeCategory::domain)
                    .findFirst().orElse(domain);
        }
        var view = domains.stream().filter(candidate -> candidate.domain() == domain).findFirst();
        var old = layout;
        boolean visible = announced && (!mixed || map.loaded());
        layout = !visible ? TechTreeSheetLayout.EMPTY : ResearchSheetGeometry.resolve(domain, arrangement, view,
                publication.techTree().bands(), graph, mixed, mixed ? map.catalog().values() : List.of(), roomySpacing,
                () -> mixed ? TechTreeSheetLayout.mixed(domain,view,graph,arrangement,map.catalog(),roomySpacing)
                        : view.map(value -> TechTreeSheetLayout.build(value, publication.techTree().bands(), graph,
                                arrangement,roomySpacing)).orElse(TechTreeSheetLayout.EMPTY));
        guidanceLayout = null;
        viewportDirty = true;
        if (layout != old) {
            readingOrder = layout.tiles().stream().sorted(java.util.Comparator.comparingInt(TechTreeSheetLayout.Tile::y)
                    .thenComparingInt(TechTreeSheetLayout.Tile::x)).toList();
        }
        learnedByLane = new int[layout.lanes().size()];
        learnedByTier = new int[layout.tiers().size()];
        for (var tile : layout.tiles()) if (learned(tile.nodeId())) {
            learnedByLane[tile.lane()]++;
            learnedByTier[tile.tier()]++;
        }
        if (selection.selected().filter(id -> layout.tile(id).isEmpty()).isPresent()
                && builtGeneration != Long.MIN_VALUE && announced && (!mixed || map.loaded())) {
            clearDomainSelection();
        }
        // An empty tree has nothing to inspect. Reclaim the whole sheet for the explanation.
        syncPanel(false);
        rowsAreBenchTiers = layout.tiers().stream().anyMatch(tier -> tier.benchTier() != TechTreeSheetLayout.BAND_ROW);
        // Only this domain's blueprints: weapon art lookups would fail for ammo and attachments.
        if (layout != old || assetsChanged) art.prepare(domain, graph.inducedSubgraph(layout.tiles().stream()
                .map(TechTreeSheetLayout.Tile::nodeId).filter(id -> graph.node(id).isPresent())
                .collect(java.util.stream.Collectors.toSet())));
        resumeInspection();
        refreshGuidance();
        if (old != layout) cancelGesture();
        bindCamera();
    }

    private void resumeInspection() {
        if (!inspectAfterLoad || !currentMap() || !map.loaded() || map.waiting()
                || map.listFailed()) return;
        inspectAfterLoad = false;
        if (selectDelay == 0) selection.selected().filter(id -> map.tile(id) != null && !map.selected(id))
                .ifPresent(this::inspectOwner);
    }

    private void clearDomainSelection() {
        resetReview();
        cancelHold(false);
        if (mixed) map.deselect();
        selection.clear();
        matchedReward = null;
        revealReward = false;
        selectDelay = 0;
        materialPage = null;
        savedInspectorScroll = -1;
        inspectorScroll = 0;
        if (inspectorBody != null) inspectorBody.reset();
        feedback = Component.empty();
        feedbackTicks = 0;
    }

    private void showDomain(Domain next) {
        if (next == domain) {
            return;
        }
        clearDomainSelection();
        domain = next;
        rebuild(false);
        buildWidgets();
    }

    @Override
    protected void containerTick() {
        if (readOnly() && spectatorMapBlocked(minecraft)) {
            onClose();
            return;
        }
        if (!readOnly()) super.containerTick();
        if (!minecraft.isWindowActive()) {
            cancelGesture();
            cancelHold(false);
        }
        if (waitingForPublication()) {
            publicationWait++;
            if (map.paying()) map.tick();
            return;
        }
        publicationWait = 0;
        if (refreshMapNeeded()) refreshPublication();
        if (otherReceipt != null && --otherReceiptTicks <= 0) otherReceipt = null;
        if (mixed || map.paying()) map.tick();
        var receipt = map.takeReceipt();
        if (receipt != null) {
            if (mixed) {
                if (receipt.refresh() && selection.selected().filter(map::selected).isEmpty())
                    inspectAfterLoad = selection.selected().isPresent();
                resumeInspection();
            }
            if (mixed && receipt.belongsTo(selection)) {
                otherReceipt = null;
                showFeedback(receiptText(receipt),
                        receipt.status().receipt() ? UiTheme.GREEN : UiTheme.RED, FEEDBACK_TICKS);
            } else if (mixed) {
                // An earlier purchase must not overwrite the new inspector, focus, or hold.
                var owner = map.tile(receipt.target());
                showOtherReceipt(owner == null ? "" : presentation.title(owner), receiptText(receipt));
            } else {
                minecraft.getNarrator().sayNow(ResearchMapPublication.label(receipt.status().key()));
            }
        }
        if (currentMap() && !map.paying() && selectDelay == 0 && selection.selected().filter(map::selected).isPresent()
                && !retryMap() && resourcesChanged()) {
            // Cancel any hold on the former offer. Only repeat the inspection, never the purchase.
            cancelHold(false);
            map.deselect();
            selectDelay = 4;
        }
        // Classic replies can trail a profile switch. Expire them independently of the new map.
        if (mixed && selection.researching()) selection.expire(false);
        if (!mixed && announced) {
            if (selection.expire(previewForSelection())) {
                cancelHold(false);
                showFeedback(Component.translatable(SHEET + "selection.retry_hint"), UiTheme.RED, FEEDBACK_TICKS);
            }
            refreshAffordability();
        }
        if (materialPage != null && (--materialPageTicks <= 0
                || materialPage.generation() != ClientResearchState.publication().generation())) materialPage = null;
        if (feedbackTicks > 0 && --feedbackTicks == 0) {
            feedback = Component.empty();
        }
        if (selectDelay > 0 && --selectDelay == 0) {
            sendSelection();
        }
        updateResearchButton();
        refreshGuidance();
        refreshInspector();
    }

    @Override
    public void removed() {
        navigation.save(camera);
        cancelGesture();
        confirmation.release();
        ClientResearchAffordabilityState.setEnabled(false, graph, builtGeneration);
        if (!readOnly()) super.removed();
    }

    private boolean previewForSelection() {
        return selection.selected().isPresent() && selection.selected().equals(menu.preview().blueprintId());
    }

    private List<ResourceLocation> candidates() {
        var ids = new java.util.LinkedHashSet<ResourceLocation>();
        for (var tile : visibleSheet().tiles()) {
            if (!camera.visible(tile)) continue;
            graph.node(tile.nodeId()).filter(n -> !n.learned() && n.visibility().allowsServerSelection()
                    && !benchTooLow(n)).ifPresent(n -> ids.add(n.blueprintId()));
            if (ids.size() >= 7) break;
        }
        advice.target().flatMap(graph::node).filter(n -> !n.learned() && n.visibility().allowsServerSelection()
                && !benchTooLow(n)).ifPresent(n -> ids.add(n.blueprintId()));
        return List.copyOf(ids);
    }

    private void refreshAffordability() {
        if (readOnly()) return;
        var publication = ClientResearchState.publication();
        boolean mode = menu.routeGuidanceAvailable();
        int balance = currencyBalance();
        boolean changed = !affordabilityInitialized || !ResearchSheetResources.same(affordabilityInventory, inventory.items)
                || balance != affordabilityBalance || creative() != affordabilityCreative
                || mode != affordabilityMode || publication.generation() != affordabilityGeneration
                || !ClientResearchCurrency.policy().equals(affordabilityCurrency);
        ClientResearchAffordabilityState.setFocused(mode && publication.generation() != Long.MIN_VALUE,
                publication.graph(), publication.generation());
        if (changed) {
            ClientResearchAffordabilityState.invalidateResources(publication.graph(), publication.generation());
            affordabilityInventory = inventory.items.stream().map(net.minecraft.world.item.ItemStack::copy).toList();
            viewportDirty = true;
            affordabilityBalance = balance;
            affordabilityCreative = creative();
            affordabilityMode = mode;
            affordabilityCurrency = ClientResearchCurrency.policy();
            affordabilityGeneration = publication.generation();
            affordabilityInitialized = true;
            affordabilityDelay = 3;
        }
        if (!mode) return;
        var current = camera.snapshot();
        if (!current.equals(previousView)) {
            previousView = current;
            viewportDirty = true;
            affordabilityDelay = Math.max(affordabilityDelay, 4);
        }
        var timeout = ClientResearchAffordabilityState.expirePending(net.minecraft.Util.getMillis(), 60_000L);
        if (timeout == ClientResearchAffordabilityState.ResponseOutcome.RETRY) affordabilityDelay = 20;
        if (affordabilityDelay > 0) { affordabilityDelay--; return; }
        if (selection.checking() || selection.researching() || selectDelay > 0 || gesture.active()) return;
        if (viewportDirty && !ClientResearchAffordabilityState.snapshot().pending()) {
            ClientResearchAffordabilityState.focus(candidates());
            viewportDirty = false;
        }
        ClientResearchAffordabilityState.beginNext(publication.graph(), publication.generation())
                .ifPresent(request -> NetworkHandler.INSTANCE.sendToServer(
                        new com.gamergaming.taczweaponblueprints.network.ResearchAffordabilityRequestPacket(
                                menu.containerId, request.requestId(), request.publicationGeneration(), request.targetIds())));
    }

    @Override public void refreshAuthoritativeAffordability() { refreshGuidance(); }
    @Override public void scheduleAffordabilityRetry() { affordabilityDelay = 20; refreshGuidance(); }

    @Override
    public void acceptPreview(ResearchSelectionPreview preview) {
        if (mixed) return;
        menu.acceptPreview(preview);
        if (preview.blueprintId().isEmpty()) {
            selection.clearedPreview();
            syncPanel(true);
        }
        if (materialPage != null && preview.blueprintId().filter(materialPage.target()::equals).isPresent()
                && preview.ingredientOffset() == materialPage.offset()) materialPage = null;
        confirmation.validate(currentPreview());
        updateResearchButton();
        refreshInspector();
        refreshGuidance();
    }

    // ---- search ----

    private void toggleSearch() {
        cancelHold(false);
        cancelGesture();
        legendOpen = false;
        searchOpen = !searchOpen;
        bindCamera();
        if (!searchOpen) {
            resumeSearch = false;
            searchText = "";
            hitIndex = 0;
            filter = ResearchSheetSearch.Filter.ALL;
        }
        buildWidgets();
        if (searchOpen && searchBox != null) {
            setFocused(searchBox);
        }
    }

    private ResearchSheetSearch index = new ResearchSheetSearch(List.of());
    private ResearchSheetSearch.Filter filter = ResearchSheetSearch.Filter.ALL;
    private List<ResearchSheetSearch.Hit> hits = List.of();
    private int hitIndex;
    private UiButton resultButton, previousHit, nextHit, filterButton;
    private UnlockKey matchedReward;
    private boolean revealReward;
    private Object indexKey;
    private java.util.UUID scope;

    private void rebuildIndex(boolean visible) {
        var key = List.of(visible, mixed, builtGeneration, mapRevision, language, artGeneration);
        if (key.equals(indexKey)) return;
        indexKey = key;
        var entries = new ArrayList<ResearchSheetSearch.Entry>();
        var disclosed = new java.util.HashSet<ResourceLocation>();
        var allowed = categories.stream().filter(tab -> tab.state()==TechTreeCategory.State.VISIBLE
                || tab.state()==TechTreeCategory.State.ALL_DISABLED).map(TechTreeCategory::domain).toList();
        var types = new HashMap<ResourceLocation,String>();
        if (visible && mixed) for (var entry : ClientBlueprintJournal.snapshot().entries()) {
            if (entry.visibility().revealsIdentity())
                entry.blueprintId().ifPresent(id -> entry.itemType().ifPresent(type -> types.put(id,type)));
        }
        if (visible && mixed) for (var t : map.catalog().values()) {
            if (!allowed.contains(t.domain())) continue;
            var id = ResourceLocation.tryParse(t.id());
            var rewards = new ArrayList<ResearchSheetSearch.Term>();
            boolean melee = false;
            for (var r : t.rewards()) {
                melee |= r.melee().isPresent();
                var output = r.display().id();
                String type = r.key().type()==UnlockKey.Type.BLUEPRINT ? types.getOrDefault(r.key().id(),"") : "";
                rewards.add(new ResearchSheetSearch.Term(presentation.rewardName(r),r.key(),
                        type,type.isBlank() ? "" : BlueprintJournalScreen.categoryName(type).getString(),
                        r.key().id().toString(),r.key().id().getPath(),output.map(Object::toString).orElse(""),
                        output.map(ResourceLocation::getPath).orElse(""),
                        r.melee().isPresent() ? ResearchMapPublication.label("melee").getString() : ""));
            }
            entries.add(new ResearchSheetSearch.Entry(id,new ResearchSheetSearch.Term(presentation.title(t),null,
                    t.id(),id.getPath(),categoryName(t.domain()).getString(),t.domain().name()),rewards,
                    t.state()==ProjectProgress.Status.PARTIAL,melee));
            disclosed.add(id);
        }
        if (visible) domainIndex.forEach((id,category) -> {
            if (disclosed.contains(id) || !allowed.contains(category)) return;
            graph.node(id).filter(node -> node.visibility().revealsName()).ifPresent(node -> {
                String full = ClientResearchCurrency.text(node.nameKey()).getString();
                String plain = switch (category) {
                    case WEAPONS -> ItemNameFilterHelper.filterGunName(full);
                    case AMMO -> ItemNameFilterHelper.filterAmmoName(full);
                    case ATTACHMENTS -> full;
                };
                boolean identity = node.visibility().revealsIdentity();
                entries.add(new ResearchSheetSearch.Entry(id,new ResearchSheetSearch.Term(plain,null,full,
                        identity ? id.toString() : "",identity ? id.getPath() : "",
                        identity ? node.itemType() : "",
                        identity ? BlueprintJournalScreen.categoryName(node.itemType()).getString() : "",
                        categoryName(category).getString(),category.name()),List.of(),false,false));
            });
        });
        var replacement = new ResearchSheetSearch(entries);
        if (!mixed && index.losesDisclosure(replacement)) {
            navigation.clearHistory();
            searchText = "";
            if (searchBox != null) searchBox.setValue("");
        }
        index = replacement;
        if (!index.filters.contains(filter)) filter = ResearchSheetSearch.Filter.ALL;
    }

    private void buildResults() {
        int y = sheetY + TechTreeSheetLayout.HEADER_HEIGHT;
        resultButton = sheetWidget(UiButton.secondary(sheetX+24,y+25,sheetWidth-48,16,Component.empty(),
                ignored -> jumpToNextMatch()));
        previousHit = sheetWidget(UiButton.secondary(sheetX+4,y+25,18,16,Component.literal("<"),ignored -> cycleHit(-1)));
        nextHit = sheetWidget(UiButton.secondary(sheetX+sheetWidth-22,y+25,18,16,Component.literal(">"),ignored -> cycleHit(1)));
        filterButton = sheetWidget(UiButton.secondary(sheetX+sheetWidth-64,y+5,60,16,Component.empty(),ignored -> {
            filter = index.filters.get((index.filters.indexOf(filter)+1)%index.filters.size());
            hitIndex = 0;
            refreshMatches();
        }));
    }

    private void refreshMatches() {
        hits = index.find(searchText,filter);
        matches = hits.stream().map(ResearchSheetSearch.Hit::id).collect(java.util.stream.Collectors.toSet());
        if (hitIndex >= hits.size()) hitIndex = 0;
        if (searchBox == null || resultButton == null) return;
        filterButton.visible = index.filters.size()>1;
        filterButton.setMessage(ResearchMapPublication.label(filter.name().toLowerCase(Locale.ROOT)));
        previousHit.active = nextHit.active = hits.size()>1;
        resultButton.active = !hits.isEmpty() || filter != ResearchSheetSearch.Filter.ALL;
        var label = hits.isEmpty() ? ResearchMapPublication.label(resultButton.active ? "clear_filter"
                : searchText.isBlank() ? "search" : "no_matches")
                : Component.literal((hitIndex+1)+"/"+hits.size()+"  "+hits.get(hitIndex).label());
        resultButton.setMessage(label);
        resultButton.setTooltip(Tooltip.create(label));
    }

    private void cycleHit(int direction) {
        if (hits.isEmpty()) return;
        hitIndex = Math.floorMod(hitIndex+direction,hits.size());
        refreshMatches();
    }

    private void jumpToNextMatch() {
        if (hits.isEmpty()) {
            filter = ResearchSheetSearch.Filter.ALL;
            refreshMatches();
            return;
        }
        var hit = hits.get(hitIndex);
        followRequirement(hit.id(),hit.reward());
    }

    private ResearchSheetSearch.Context searchContext() {
        return new ResearchSheetSearch.Context(searchOpen,searchText,filter,
                searchBox == null ? savedSearchCursor : searchBox.getCursorPosition(),hitIndex,
                searchBox != null && searchBox.isFocused() || resumeSearch,matchedReward,inspectorScroll);
    }

    // ---- view ----

    private int canvasTop() {
        return sheetY + TechTreeSheetLayout.HEADER_HEIGHT + (searchOpen ? SEARCH_HEIGHT : 0);
    }

    private ResourceLocation activeProfile() {
        return com.gamergaming.taczweaponblueprints.init.ModConfigs.BLUEPRINT.progressionSnapshot().activeProfileId();
    }

    private void bindCamera() {
        if (layout.tiles().isEmpty()) return;
        navigation.bind(camera, new ResearchSheetNavigation.Key(activeProfile(), domain, arrangement, mixed), layout,
                new ResearchSheetNavigation.Bounds(sheetX, canvasTop(), sheetWidth, sheetY + sheetHeight - canvasTop()),
                selection.selected(), this::startingTile);
    }

    private TechTreeSheetLayout.Tile startingTile() {
        if (!mixed) {
            var suggested = advice.target().flatMap(layout::tile);
            if (suggested.isPresent()) return suggested.get();
        }
        for (var tile : readingOrder) {
            if (mixed) {
                var entry = map.tile(tile.nodeId());
                if (entry == null) continue;
                var state = ownerState(entry);
                if (state == UiSheet.TileState.READY || state == UiSheet.TileState.OPEN) return tile;
            } else if (graph.node(tile.nodeId()).filter(node -> !node.learned()
                    && node.visibility().allowsServerSelection() && !benchTooLow(node)).isPresent()) return tile;
        }
        return readingOrder.get(0);
    }

    private UiButton cameraButton(int x, int w, Component label, String key, Runnable action) {
        var button = UiButton.secondary(x, 4, w, 16, label, ignored -> action.run());
        button.setTooltip(Tooltip.create(Component.translatable(SHEET + key + ".tooltip")));
        return sheetWidget(button);
    }

    private void updateCameraButtons() {
        boolean enabled = !layout.tiles().isEmpty();
        if (backButton != null) backButton.active = enabled && navigation.canReturn();
        if (zoomIn == null) return;
        zoomIn.active = enabled && camera.canZoom(1);
        zoomOut.active = enabled && camera.canZoom(-1);
        fitButton.active = actualButton.active = enabled;
        fitButton.setSelected(enabled && camera.fitted());
    }

    private void goBack() {
        if (layout.tiles().isEmpty()) return;
        var previous = navigation.pop();
        if (previous == null) return;
        var context = previous.context();
        if (context != null) {
            searchOpen = context.open();
            searchText = context.text();
            hitIndex = context.index();
            filter = index.filters.contains(context.filter()) ? context.filter() : ResearchSheetSearch.Filter.ALL;
            savedSearchCursor = context.cursor();
            resumeSearch = context.typing();
            setFocused(null);
            bindCamera();
            buildWidgets();
        }
        if (domainIndex.containsValue(previous.domain())) showDomain(previous.domain());
        var id = previous.selection().filter(value -> layout.tile(value).isPresent());
        if (id.isPresent()) {
            select(id.get(),context == null ? null : context.reward());
            if (context != null) {
                inspectorScroll = context.scroll();
                if (map.waiting()) savedInspectorScroll = inspectorScroll;
                if (inspectorBody != null) inspectorBody.scrollTo(inspectorScroll);
            }
        }
        else dismissInspector();
        if (!navigation.restore(camera, previous.bookmark()) && !layout.tiles().isEmpty())
            camera.reveal(id.flatMap(layout::tile).orElseGet(this::startingTile));
        updateResearchButton();
        refreshInspector();
    }

    private int sx(int x) { return camera.x(x); }
    private int sy(int y) { return camera.y(y); }

    private boolean overSheet(double x, double y) {
        return !optionsOpen && !modal() && !layout.tiles().isEmpty() && camera.contains(x, y) && !overLegend(x, y);
    }

    private Optional<TechTreeSheetLayout.Tile> tileUnder(double x, double y) {
        if (!overSheet(x, y)) return Optional.empty();
        return layout.tileAt(camera.worldX(x), camera.worldY(y));
    }

    // ---- drawing ----

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        if (waitingForPublication()) {
            graphics.fill(0, 0, width, height, UiTheme.STEEL_DARKEST);
            if (mixed && ResearchMapPublication.retainsDrawing(map)) renderSheet(graphics, mouseX, mouseY);
            graphics.drawWordWrap(font, ResearchMapPublication.waitingMessage(publicationWait), 8, 7,
                    Math.max(1, width-16), UiTheme.TEXT);
            return;
        }
        if (refreshMapNeeded()) refreshPublication();
        if (!minecraft.isWindowActive()) {
            cancelGesture();
            fitKeyDown = backKeyDown = false;
        }
        long now = net.minecraft.Util.getMillis();
        camera.advance(Math.max(0L, now - lastFrame) / 1000.0);
        lastFrame = now;
        updateCameraButtons();
        gateTooltip = null;
        super.render(graphics, mouseX, mouseY, partialTick);
        if (optionsOpen || modal()) {
            graphics.pose().pushPose();
            try {
                graphics.pose().translate(0,0,240);
                graphics.fill(0,0,width,height,0xA0000000);
                if (optionsOpen) {
                    UiDraw.raisedPanel(graphics,(width-252)/2,(height-204)/2,252,204);
                    graphics.drawCenteredString(font,Component.translatable(VIEW+"options"),width/2,(height-204)/2+8,UiTheme.TEXT);
                } else {
                    renderInspector(graphics);
                    if (otherReceipt != null) {
                        graphics.fill(0,0,width,12,UiTheme.STEEL);
                        graphics.drawString(font,clip(otherReceipt.getString(),width-12),6,2,UiTheme.MANILA,false);
                    }
                }
                for (var child : children()) if (child instanceof net.minecraft.client.gui.components.Renderable widget)
                    widget.render(graphics,mouseX,mouseY,partialTick);
                if (!optionsOpen) updateHold(graphics,mouseX,mouseY);
                else if (confirmation.pressed()) confirmation.release();
            } finally {
                graphics.pose().popPose();
            }
            return;
        }
        updateHold(graphics, mouseX, mouseY);
        if (categoryHelp != null) {
            renderCategoryHelp(graphics);
            return;
        }
        if (!gesture.dragging() && gateTooltip != null && !overLegend(mouseX, mouseY)) {
            graphics.renderTooltip(font, gateTooltip, mouseX, mouseY);
            return;
        }
        if (!gesture.dragging()) {
            if (mixed && !overLegend(mouseX, mouseY)) {
                var entry = tileUnder(mouseX,mouseY).map(t -> map.tile(t.nodeId())).orElse(null);
                if (entry != null) {
                    var name = Component.literal(clip(presentation.title(entry), sheetWidth - 24));
                    var detail = presentation.hover(entry,ownerState(entry),benchLevel(),sheetWidth-24,font::width);
                    if (font.width(detail)>sheetWidth-24) detail = Component.literal(clip(detail.getString(),sheetWidth-24));
                    int tipWidth = Math.max(font.width(name),font.width(detail)) + 10;
                    UiDraw.tooltip(graphics,font,name,detail,tileTooltipX(mouseX,tipWidth),
                            Math.min(mouseY+12,height-32));
                    return;
                }
            }
            tileUnder(mouseX, mouseY).filter(tile -> !overLegend(mouseX, mouseY))
                    .flatMap(tile -> graph.node(tile.nodeId())).ifPresent(node -> {
                Component name = Component.literal(clip(name(node),sheetWidth-24));
                Component detail = Component.literal(clip(hoverReason(node).getString(),sheetWidth-24));
                int tipWidth = Math.max(font.width(name), font.width(detail)) + 10;
                UiDraw.tooltip(graphics, font, name, detail,
                        tileTooltipX(mouseX,tipWidth), Math.min(mouseY + 12, height - 32));
            });
        }
    }

    private int tileTooltipX(int mouseX, int tipWidth) {
        int right = sheetX + sheetWidth - tipWidth - 2;
        return mouseX + 10 <= right ? mouseX + 10 : Math.max(sheetX + 2, mouseX - tipWidth - 10);
    }

    @Override
    protected void renderLabels(GuiGraphics graphics, int mouseX, int mouseY) {
        // The bar and inspector draw their own text.
    }

    @Override
    protected void renderBg(GuiGraphics graphics, float partialTick, int mouseX, int mouseY) {
        renderSheet(graphics,mouseX,mouseY);
        renderBar(graphics);
        renderGuide(graphics);
        if (legendOpen && !layout.tiles().isEmpty()) {
            renderLegend(graphics);
        }
        if (!optionsOpen && panel != null && !modal()) renderInspector(graphics);
    }

    private record Window(TechTreeSheetLayout layout, int left, int top, int right, int bottom) {}
    private Window window;
    private TechTreeSheetLayout.View visible;
    private List<ProjectPage.Detail> quoted = List.of();
    private TechTreeSheetLayout quotedLayout;
    private List<TechTreeSheetLayout.Wire> selectedWires = List.of();
    private final Map<ResourceLocation,Integer> pathNumbers = new HashMap<>();
    private final Map<ResourceLocation,Long> highlightedPorts = new HashMap<>();

    private static long portBit(TechTreeSheetLayout.Wire wire) {
        return 1L << (wire.port()+TechTreeSheetLayout.TILE_WIDTH/2);
    }

    private TechTreeSheetLayout.View visibleSheet() {
        // Keep a small overscan for borders and rounding at fractional scale.
        int left = (int)Math.floor(camera.worldX(sheetX - 4));
        int top = (int)Math.floor(camera.worldY(canvasTop() - 4));
        int right = (int)Math.ceil(camera.worldX(sheetX + sheetWidth + 4));
        int bottom = (int)Math.ceil(camera.worldY(sheetY + sheetHeight + 4));
        var next = new Window(layout,left,top,right,bottom);
        if (!next.equals(window)) {
            visible = layout.visible(left,top,right,bottom);
            window = next;
        }
        return visible;
    }

    private void renderSheet(GuiGraphics graphics, int mouseX, int mouseY) {
        if (!showGrid) graphics.fill(sheetX,sheetY,sheetX+sheetWidth,sheetY+sheetHeight,UiTheme.SHEET);
        else UiSheet.paper(graphics, sheetX, sheetY, sheetWidth, sheetHeight, sheetX - sx(0), canvasTop() - sy(TechTreeSheetLayout.HEADER_HEIGHT));
        if (layout.tiles().isEmpty()) {
            var tab = categories.stream().filter(item -> item.domain() == domain).findFirst().orElseThrow();
            if (!announced || mixed && (!map.loaded() || "discover".equals(map.status()))) {
                graphics.drawWordWrap(font,ResearchMapPublication.label(mixed ? map.status() : "loading"),
                        sheetX+10,sheetY+24,Math.max(1,sheetWidth-20),UiTheme.INK);
                return;
            }
            var lines = font.split(categorySummary(tab).copy().append("\n").append(categoryAdvice(tab)),
                    Math.max(1, sheetWidth - 20));
            int y = sheetY + Math.max(4, (sheetHeight - lines.size() * (font.lineHeight + 1)) / 2);
            for (var line : lines) {
                if (y + font.lineHeight > sheetY + sheetHeight) break;
                graphics.drawString(font, line, sheetX + (sheetWidth - font.width(line)) / 2, y, UiTheme.INK_DIM, false);
                y += font.lineHeight + 1;
            }
            return;
        }
        graphics.enableScissor(sheetX, canvasTop(), sheetX + sheetWidth, sheetY + sheetHeight);
        var view = visibleSheet();
        // Fit can be exactly 1:1 on small trees. Keep the readable labels and marks in that case.
        boolean miniature = camera.scale() < 1.0;
        boolean tiny = camera.tiny();
        for (var lane : layout.lanes()) {
            int divider = sx(lane.x()-TechTreeSheetLayout.LANE_GAP/2);
            if (divider <= sheetX || divider >= sheetX+sheetWidth || lane == layout.lanes().get(0)) continue;
            graphics.fill(divider-1,sheetY,divider+2,sheetY+sheetHeight,UiTheme.SHEET_GATE);
        }
        var classic = mixed ? null : route.snapshot().orElse(null);
        if (quoted != map.details() || quotedLayout != layout || classic != quotedClassic) {
            quotedClassic = classic;
            quoted = map.details();
            quotedLayout = layout;
            selectedWires = mixed ? layout.quotedWires(quoted) : classic == null ? List.of() : layout.chosenWires(classic);
            pathNumbers.clear();
            if (mixed) {
                for (var detail : quoted) if (detail.type() == ProjectPage.Line.STEP)
                    pathNumbers.put(ResourceLocation.tryParse(detail.text()), pathNumbers.size() + 1);
            } else if (classic != null) {
                for (var id : classic.purchaseIds()) pathNumbers.put(id, pathNumbers.size() + 1);
            }
            highlightedPorts.clear();
            // Alternatives in one group share a port. An unchosen sibling must not paint over it.
            for (var wire : selectedWires) highlightedPorts.merge(wire.to(),portBit(wire),(a,b) -> a | b);
        }
        boolean showWires = mixed || earlierResearchRequired();
        if (showWires && !focusedLinks) {
            for (var wire : view.wires()) if (!wire.crossLane()) drawWire(graphics,wire,wireColor(wire));
            for (var wire : view.wires()) if (wire.crossLane()) drawWire(graphics,wire,wireColor(wire));
        }
        for (var tier : layout.tiers()) {
            int y = sy(tier.gateY());
            if (y + TechTreeSheetLayout.GATE_HEIGHT < canvasTop() || y > sheetY + sheetHeight) {
                continue;
            }
            boolean shut = gateShut(tier);
            if (miniature) {
                // At overview scale a full bar would cover the tiles, so the gate is a line with its name on it.
                graphics.fill(sheetX, y, sheetX + sheetWidth, y + 1, shut ? UiTheme.INK_DIM : UiTheme.PENCIL);
                if (tiny) continue;
                Component name = tierName(tier);
                graphics.fill(sheetX + 4, y - 4, sheetX + 10 + font.width(name), y + 6, UiTheme.SHEET_GATE);
                graphics.drawString(font, name, sheetX + 7, y - 3, shut ? UiTheme.INK : UiTheme.INK_DIM, false);
                continue;
            }
            Component count = Component.translatable(SHEET + "progress", learnedByTier[tier.index()], tier.total());
            Component label = tierName(tier);
            Component requirement = tier.benchTier() > 1 ? Component.translatable(
                    SHEET + (shut ? "gate.needs" : "gate.open"), benchName(tier.benchTier())) : Component.empty();
            int room = UiSheet.gateTextWidth(sheetWidth, font.width(count), shut);
            boolean compact = font.width(label) + 8 + font.width(requirement) > room;
            Component visible = compact && tier.benchTier() > 1 ? Component.translatable(
                    SHEET + (shut ? "gate.needs_short" : "gate.open_short"), tier.benchTier()) : requirement;
            UiSheet.gateBar(graphics, font, sheetX, y, sheetWidth, TechTreeSheetLayout.GATE_HEIGHT,
                    sheetX + 8, label, visible, shut, sheetX + sheetWidth - 8, count);
            if (compact && mouseX >= sheetX && mouseX < sheetX + sheetWidth
                    && mouseY >= Math.max(canvasTop(), y) && mouseY < Math.min(sheetY + sheetHeight, y + TechTreeSheetLayout.GATE_HEIGHT)) {
                gateTooltip = label.copy().append("  ").append(requirement);
            }
        }
        Optional<ResourceLocation> hovered = gesture.dragging() ? Optional.empty()
                : tileUnder(mouseX, mouseY).map(TechTreeSheetLayout.Tile::nodeId);
        if (mixed || classic != null) {
            for (var wire : selectedWires) drawWire(graphics,wire,UiTheme.AMBER_HIGHLIGHT);
        } else if (showWires && !review.open() && selection.selected().isPresent()) {
            // The Classic fingerprint contains no alternative index. Highlight only definite prerequisites.
            for (var wire : layout.wiresInto(selection.selected().orElseThrow()))
                if (!wire.alternative()) drawWire(graphics,wire,UiTheme.INK);
        }
        for (var tile : view.tiles()) {
            int x = sx(tile.x()), y = sy(tile.y());
            int tileWidth = Math.max(1, sx(tile.x() + TechTreeSheetLayout.TILE_WIDTH) - x);
            int tileHeight = Math.max(1, sy(tile.y() + TechTreeSheetLayout.TILE_HEIGHT) - y);
            boolean isSelected = selection.selected().filter(tile.nodeId()::equals).isPresent();
            boolean isHovered = hovered.filter(tile.nodeId()::equals).isPresent();
            var entry = mixed ? map.tile(tile.nodeId()) : null;
            var node = graph.node(tile.nodeId()).orElse(null);
            boolean owner = entry != null && (entry.kind()!=ProjectPage.Kind.CLASSIC || node == null);
            if (!owner && node == null) continue;
            var state = entry == null ? readiness(node).tile() : ownerState(entry);
            if (miniature) {
                graphics.fill(x, y, x + tileWidth, y + tileHeight, isHovered ? UiTheme.SHEET_LEARNED : UiSheet.tileFill(state));
                if (tileHeight > 2) graphics.renderOutline(x, y, tileWidth, tileHeight, UiSheet.tileBorder(state));
                if (isSelected) graphics.renderOutline(x - 1, y - 1, tileWidth + 2, tileHeight + 2, UiTheme.INK);
                if (tileHeight >= 8) {
                    if (owner) ResearchSheetTiles.owner(graphics,font,art,presentation,entry,state,x,y,tileWidth,tileHeight,true);
                    else if (state != UiSheet.TileState.HIDDEN)
                        art.render(graphics,node,new ResearchTreeScene.Bounds(x+1,y+2,tileWidth-3,tileHeight-4));
                }
                if (!tiny) ResearchSheetTiles.mark(graphics,x,y,tileWidth,tileHeight,state,
                        entry != null && ResearchSheetTiles.confirmation(entry));
            } else {
                int w = TechTreeSheetLayout.TILE_WIDTH, h = TechTreeSheetLayout.TILE_HEIGHT;
                graphics.pose().pushPose();
                graphics.pose().translate(x, y, 0);
                graphics.pose().scale((float)tileWidth / w, (float)tileHeight / h, 1);
                UiSheet.tile(graphics,0,0,w,h,state,isSelected,isHovered);
                if (owner) ResearchSheetTiles.owner(graphics,font,art,presentation,entry,state,0,0,w,h,false);
                else {
                    drawTile(graphics,node,0,0,state);
                    if (advice.kind()==TechTreeGuidance.Kind.START && advice.target().filter(tile.nodeId()::equals).isPresent()
                            && !isSelected) UiSheet.marker(graphics,0,0,w,h,UiTheme.AMBER_HIGHLIGHT);
                }
                ResearchSheetTiles.mark(graphics,0,0,w,h,state,entry != null && ResearchSheetTiles.confirmation(entry));
                graphics.pose().popPose();
            }
            if (showWires && !tiny) {
                for (var wire : layout.wiresInto(tile.nodeId())) {
                    if (!wire.remote()) continue;
                    int mid = sx(tile.centerX()+wire.port());
                    boolean active = (highlightedPorts.getOrDefault(tile.nodeId(),0L) & portBit(wire))!=0;
                    if (!active && focusedLinks) continue;
                    int color = active ? UiTheme.AMBER_HIGHLIGHT : UiTheme.INK;
                    graphics.fill(mid-2,y-2,mid+3,y-1,color);
                    graphics.fill(mid-1,y-1,mid+2,y,color);
                }
            }
            Integer number = pathNumbers.size() > 1 ? pathNumbers.get(tile.nodeId()) : null;
            if (number != null) {
                graphics.renderOutline(x-1, y-1, tileWidth+2, tileHeight+2, UiTheme.AMBER_HIGHLIGHT);
                String badge = Integer.toString(number);
                int badgeWidth = font.width(badge)+3;
                if (tileHeight >= 14 && tileWidth >= badgeWidth + 10) {
                    graphics.fill(x, y, x+badgeWidth, y+10, 0xFF172331);
                    graphics.drawString(font, badge, x+2, y+1, UiTheme.AMBER_HIGHLIGHT, false);
                }
            } else if (pathNumbers.size() > 1 && !isHovered && !isSelected)
                graphics.fill(x, y, x+tileWidth, y+tileHeight, 0x48112233);
            if (number == null && (!searchText.isBlank() || filter != ResearchSheetSearch.Filter.ALL) && !matches.contains(tile.nodeId()) && !isSelected)
                UiSheet.dim(graphics,x,y,tileWidth,tileHeight);
        }
        graphics.disableScissor();
        graphics.enableScissor(sheetX, sheetY, sheetX + sheetWidth, canvasTop());
        // Lane names stay pinned to the top of the sheet while the tiers scroll under them.
        graphics.fill(sheetX, sheetY, sheetX + sheetWidth, sheetY + TechTreeSheetLayout.HEADER_HEIGHT, UiTheme.SHEET_GATE);
        graphics.fill(sheetX, sheetY + TechTreeSheetLayout.HEADER_HEIGHT - 1, sheetX + sheetWidth,
                sheetY + TechTreeSheetLayout.HEADER_HEIGHT, UiTheme.GRID_MAJOR);
        for (int i = 0; i < layout.lanes().size(); i++) {
            var lane = layout.lanes().get(i);
            int left = Math.max(sheetX, sx(lane.x()));
            int right = Math.min(sheetX + sheetWidth, sx(lane.x() + lane.width()));
            int laneWidth = right - left;
            if (laneWidth < 1) continue;
            var name = laneName(lane);
            Component count = Component.translatable(SHEET + "progress", learnedByLane[i], lane.total());
            boolean showCount = font.width(name) + 5 + font.width(count) <= laneWidth;
            if (!showCount && mouseX >= left && mouseX < right && mouseY >= sheetY
                    && mouseY < sheetY + TechTreeSheetLayout.HEADER_HEIGHT)
                gateTooltip = name.copy().append("  ").append(count);
            String label = name.getString();
            if (font.width(label) > laneWidth) {
                // Keep small lanes distinguishable instead of repeating an ellipsis at every divider.
                label = laneWidth < 25 ? font.plainSubstrByWidth(label, laneWidth) : clip(label, laneWidth);
            }
            int total = font.width(label) + (showCount ? 5 + font.width(count) : 0);
            int x = left + (laneWidth - total) / 2;
            graphics.drawString(font, label, x, sheetY + 4, UiTheme.INK, false);
            if (showCount) graphics.drawString(font, count, x + font.width(label) + 5, sheetY + 4, UiTheme.INK_DIM, false);
        }
        graphics.disableScissor();
        if (searchOpen) {
            int fieldY = sheetY + TechTreeSheetLayout.HEADER_HEIGHT + 4;
            graphics.fill(sheetX, fieldY - 4, sheetX + sheetWidth, canvasTop(), UiTheme.STEEL);
            UiDraw.field(graphics, sheetX + 8, fieldY + 2, 114, 16);
        }
    }

    private UiSheet.TileState ownerState(ProjectPage.Tile tile) {
        var id = ResourceLocation.tryParse(tile.id());
        boolean blocked = map.selected(id) && switch (map.status()) {
            case "tier", "blocked", "prerequisite", "unavailable", "external", "capacity", "output" -> true;
            default -> false;
        };
        return ResearchSheetTiles.state(tile,map.canPay(id),benchLevel(),blocked);
    }

    private void drawWire(GuiGraphics graphics, TechTreeSheetLayout.Wire wire, int color) {
        for (var segment : wire.segments()) {
            if (!segment.intersects(window.left(),window.top(),window.right(),window.bottom())) continue;
            // Even a selected line crossing thousands of nodes should draw only visible dashes.
            int left = Math.max(sheetX,sx(Math.min(segment.x1(),segment.x2())));
            int top = Math.max(sheetY,sy(Math.min(segment.y1(),segment.y2())));
            int right = Math.min(sheetX+sheetWidth-1,sx(Math.max(segment.x1(),segment.x2())));
            int bottom = Math.min(sheetY+sheetHeight-1,sy(Math.max(segment.y1(),segment.y2())));
            if (right<left || bottom<top) continue;
            if (wire.alternative()) UiSheet.dashedWire(graphics,left,top,right,bottom,color);
            else UiSheet.wire(graphics,left,top,right,bottom,color);
        }
        if (camera.scale() < 0.5 || wire.remote()) return;
        var last = wire.segments().get(wire.segments().size()-1);
        int x = sx(last.x2()), y = sy(last.y2()) - 6;
        int ink = color | 0xFF000000;
        graphics.fill(x-2,y+3,x+3,y+4,ink);
        graphics.fill(x-1,y+4,x+2,y+5,ink);
        if (camera.scale() < 1.0) return;
        if (wire.gate()) {
            graphics.fill(x-4,y-1,x+5,y,ink);
            graphics.fill(x-4,y+1,x+5,y+2,ink);
        } else if (wire.member()) {
            graphics.fill(x-3,y,x+4,y+1,ink);
            graphics.fill(x-2,y-1,x+3,y+2,ink);
            graphics.fill(x-1,y-2,x+2,y+3,ink);
            graphics.fill(x-1,y-1,x+2,y+2,UiTheme.SHEET);
        } else if (wire.alternative() && camera.scale() >= 1.25) {
            var or = Component.translatable(BUY+"either");
            int half = font.width(or)/2;
            graphics.fill(x-half-1,y-6,x+half+2,y+3,UiTheme.SHEET_GATE);
            graphics.drawString(font, or, x-half, y-6, ink, false);
        }
    }

    private int wireColor(TechTreeSheetLayout.Wire wire) {
        if (!wire.alternative() && learned(wire.from()) && learned(wire.to())) {
            return UiTheme.INK;
        }
        return wire.crossLane() ? UiTheme.WIRE_CROSS : UiTheme.WIRE;
    }

    private static Component laneName(TechTreeSheetLayout.Lane lane) {
        if (lane.nameKeys().isEmpty()) {
            return title(lane.translationKey(), lane.title());
        }
        MutableComponent name = Component.empty();
        for (int index = 0; index < lane.nameKeys().size(); index++) {
            if (index > 0) {
                name.append(" · ");
            }
            name.append(Component.translatable(lane.nameKeys().get(index)));
        }
        return name;
    }

    private void drawTile(GuiGraphics graphics, ResearchTreeGraph.Node node, int x, int y, UiSheet.TileState state) {
        if (state == UiSheet.TileState.HIDDEN) {
            graphics.drawString(font, "?", x + (TechTreeSheetLayout.TILE_WIDTH - font.width("?")) / 2, y + 10,
                    UiTheme.PENCIL, false);
        } else {
            art.render(graphics, node, new ResearchTreeScene.Bounds(x+5,y+4,TechTreeSheetLayout.TILE_WIDTH-10,21));
        }
        if (node.benchTier() > 0 && !rowsAreBenchTiers) {
            // Rows follow depth here, so each tile says which bench it needs; brighter when that bench is missing.
            graphics.drawString(font, Component.translatable(TREE + "tier", node.benchTier()), x + 3, y + 3,
                    node.benchTier() > benchLevel() ? UiTheme.INK : UiTheme.PENCIL, false);
        }
        String label = clip(name(node), TechTreeSheetLayout.TILE_WIDTH - 6);
        graphics.drawString(font, label, x + (TechTreeSheetLayout.TILE_WIDTH - font.width(label)) / 2,
                y + TechTreeSheetLayout.TILE_HEIGHT - 11, UiSheet.tileText(state), false);
    }

    private void renderBar(GuiGraphics graphics) {
        graphics.fill(0, 0, width, BAR_HEIGHT, UiTheme.STEEL);
        graphics.fill(0, BAR_HEIGHT - 1, width, BAR_HEIGHT, UiTheme.STEEL_DARKEST);
        graphics.fill(0, BAR_HEIGHT - 2, width, BAR_HEIGHT - 1, UiTheme.RULE);
        if (showTitle) {
            graphics.drawString(font, title, 8, 8, UiTheme.TEXT, false);
        }
        if (showTag) {
            UiDraw.tag(graphics, font, tierLabel(), 8 + (showTitle ? font.width(title) + 8 : 0), 7);
        }
        Component balance = ClientResearchCurrency.text(TREE + "balance",
                currencyBalance());
        int right = barRight - 8;
        balanceInBar = right - font.width(balance) >= domainsRight;
        if (balanceInBar) {
            graphics.drawString(font, balance, right - font.width(balance), 8, UiTheme.MANILA, false);
        }
    }

    private String inspectorTitle() {
        if (mixed) {
            var owner = selection.selected().map(map::tile);
            if (owner.isPresent()) return presentation.title(owner.orElseThrow());
        }
        // Preview names follow the graph's disclosure rules even without an owner quote.
        return selection.selected().flatMap(graph::node).map(this::name).orElse("");
    }

    private Status inspectorStatus() {
        if (mixed && map.listFailed()) return new Status(ResearchMapPublication.label("list_failed"), UiTheme.RED);
        if (readOnly()) return new Status(journalHelp(),UiTheme.MANILA);
        if (routeFailed()) return new Status(Component.translatable(BUY+"unavailable"),UiTheme.RED);
        if (review.open() && !mixed && currentPreview().pathPurchase() && !routeReady())
            return new Status(Component.translatable(BUY+"checking"),UiTheme.TEXT_MUTED);
        if (review.fullPath()) return new Status(Component.translatable(BUY+"question"),UiTheme.AMBER_HIGHLIGHT);
        if (!feedback.getString().isEmpty()) return new Status(feedback,feedbackColor);
        if (!mixed && !menu.routeGuidanceAvailable() && currentPreview().researchable())
            return new Status(Component.translatable(BUY+"ready_print"),UiTheme.AMBER_HIGHLIGHT);
        if (!mixed) return selection.selected().flatMap(graph::node).map(this::status)
                .orElseGet(() -> new Status(Component.empty(),UiTheme.TEXT));
        var id = selection.selected().orElseThrow();
        var tile = map.tile(id);
        if (tile == null && !map.readingList())
            return graph.node(id).map(this::status)
                    .orElseGet(() -> new Status(ResearchMapPublication.label("not_visible"), UiTheme.TEXT_MUTED));
        if (tile == null || !map.selected(id) || map.waiting()) {
            if (tile != null && tile.state()==ProjectProgress.Status.COMPLETE)
                return new Status(presentation.summary(tile),UiTheme.GREEN);
            return new Status(ResearchMapPublication.label(map.paying() ? "submitting" : "checking"),UiTheme.TEXT_MUTED);
        }
        if ("payment".equals(map.status()))
            return new Status(Component.translatable(BUY + (shortOnResources() ? "gather" : "space")),UiTheme.MANILA);
        if ("print".equals(map.status()) || "copy".equals(map.status()))
            return new Status(Component.translatable(BUY+"ready_print"),UiTheme.AMBER_HIGHLIGHT);
        if ("tier".equals(map.status()))
            return new Status(ResearchSheetHover.tier(tile.tier(), benchLevel()), UiTheme.TEXT);
        String state = switch (map.status()) {
            case "learn" -> "ready_now";
            case "confirm" -> "confirm_state";
            default -> map.status();
        };
        return new Status(ResearchMapPublication.label(state),map.canPay(id) ? UiTheme.AMBER_HIGHLIGHT
                : "complete".equals(state) ? UiTheme.GREEN : UiTheme.TEXT);
    }

    private void renderInspector(GuiGraphics graphics) {
        int x = panel.x(), y = panel.y(), w = panel.width();
        UiDraw.raisedPanel(graphics,x+2,y+2,w-4,panel.bottom()-y-4);
        graphics.drawString(font,clip(inspectorTitle(),w-38),x+10,y+9,UiTheme.MANILA,false);
        var status = inspectorStatus();
        var lines = font.split(status.text(),w-20);
        for (int i=0; i<Math.min(2,lines.size()); i++)
            graphics.drawString(font,lines.get(i),x+10,y+21+i*10,status.color(),false);
    }

    private static int currencyBalance() {
        return ClientResearchCurrency.current().map(com.gamergaming.taczweaponblueprints.network.SyncResearchCurrencyPacket::available)
                .orElseGet(() -> ClientResearchState.publication().journal().researchPoints());
    }

    private Optional<Domain> domainOf(ResourceLocation id) { return Optional.ofNullable(domainIndex.get(id)); }

    private void followRequirement(ResourceLocation id) { followRequirement(id,null); }

    private void followRequirement(ResourceLocation id, UnlockKey reward) {
        domainOf(id).ifPresent(next -> {
            if (selection.selected().filter(id::equals).isEmpty()) navigation.push(camera, selection.selected(),searchContext());
            showDomain(next);
            layout.tile(id).ifPresent(tile -> {
                select(id,reward);
                camera.reveal(tile);
            });
        });
    }

    private void refreshInspector() {
        if (inspectorBody == null || panel == null || optionsOpen) return;
        if (readOnly()) sizeInspectorBody();
        var selectedOwner = mixed ? selection.selected().map(map::tile).orElse(null) : null;
        if (selectedOwner != null) {
            inspectorBody.visible = true;
            var key = List.<Object>of(selectedOwner, map.status(), map.details(), map.token(), feedback,
                    language, ClientResearchCurrency.policy(), ClientResearchPointPresentationState.help(), mapRevision, review.revision(), panel, Optional.ofNullable(matchedReward));
            if (!key.equals(inspectorContentKey)) {
                inspectorContentKey = key;
                if (savedInspectorScroll < 0 && (map.waiting() || selectDelay > 0))
                    savedInspectorScroll = inspectorScroll;
                boolean settled = !map.waiting() && selectDelay == 0;
                inspectorBody.content(withOverflow(presentation.rows(selectedOwner,review,this::categoryName,matchedReward)),
                        settled && savedInspectorScroll >= 0 ? savedInspectorScroll : inspectorScroll);
                if (revealReward) {
                    inspectorBody.revealMatch();
                    savedInspectorScroll = inspectorScroll;
                    if (settled) revealReward = false;
                }
                if (settled) savedInspectorScroll = -1;
            }
            return;
        }
        var node = selection.selected().flatMap(graph::node);
        inspectorBody.visible = node.isPresent();
        if (node.isEmpty()) { inspectorBody.content(List.of(), 0); inspectorContentKey = List.of(); return; }
        var value = node.orElseThrow();
        var status = readOnly() ? inspectorStatus() : status(value);
        boolean earlierRequired = earlierResearchRequired();
        var key = List.<Object>of(value, currentPreview(), status, graph, materialPage != null, earlierRequired,
                net.minecraft.locale.Language.getInstance(), ClientResearchCurrency.policy(), ClientResearchPointPresentationState.help(), review.revision(), route.revision(), panel);
        if (key.equals(inspectorContentKey)) { inspectorBody.scrollTo(inspectorScroll); return; }
        inspectorContentKey = key;
        var rows = new ArrayList<ResearchTreeInspectorRow>();
        if (!readOnly() && !value.learned() && !menu.routeGuidanceAvailable())
            rows.add(ResearchTreeInspectorRow.text(ResearchTreeInspectorRow.Kind.EXPLANATION,
                    Component.translatable(BUY+"print_effect"), UiTheme.MANILA));
        if (value.benchTier() > 0) rows.add(ResearchTreeInspectorRow.text(ResearchTreeInspectorRow.Kind.SECTION,
                Component.translatable(SHEET + "bench_tier", value.benchTier()), UiTheme.MANILA));
        if (!earlierRequired && !value.learned()) {
            rows.add(ResearchTreeInspectorRow.text(ResearchTreeInspectorRow.Kind.EXPLANATION,
                    optionalResearchHint(), UiTheme.TEXT_MUTED));
        }
        var about = new ArrayList<ResearchTreeInspectorRow>();
        var quote = previewFor(value);
        boolean hasPath = quote.filter(ResearchSelectionPreview::pathPurchase).isPresent()
                && routeOffer != null && routeOffer.equals(offer()) && routeReady();
        if (hasPath && !review.open()) appendRoute(rows);
        if (quote.isPresent() && !value.learned()) {
            var preview = quote.orElseThrow();
            var details = ResearchTreeSelectedNodePresenter.present(new ResearchTreeSelectedNodePresenter.Input(
                    value, false, preview.blueprintId(), preview, graph.requirementGroupsOf(value.blueprintId()).size(),
                    0, preview.costMode()));
            var costs = ResearchTreeInspectorCosts.rows(details, preview, com.gamergaming.taczweaponblueprints.progression.currency.ResearchCurrencyText.name(ClientResearchCurrency.policy()),
                    this::ingredientName, UiTheme.TEXT, UiTheme.TEXT_MUTED, UiTheme.GREEN, UiTheme.RED);
            if (details.pointsEnabled() && !details.costBypassed() && details.pointBalance()<details.pointCost())
                ResearchMapPresentation.earningHint(about);
            for (var row : costs) {
                rows.add(materialPage != null && row.materialPageDirection() != 0
                        ? ResearchTreeInspectorRow.text(ResearchTreeInspectorRow.Kind.EXPLANATION, row.text(), UiTheme.TEXT_DISABLED)
                        : row);
            }
        }
        if (hasPath && review.open()) appendRoute(rows);
        if ((!hasPath || route.snapshot().isEmpty()) && !value.learned() && earlierRequired && !graph.requirementGroupsOf(value.blueprintId()).isEmpty()) {
            rows.add(ResearchTreeInspectorRow.text(ResearchTreeInspectorRow.Kind.SECTION,
                    Component.translatable(SHEET + "requires"), UiTheme.MANILA));
            rows.addAll(ResearchTreeInspectorRequirements.rows(graph, value.blueprintId(), n -> Component.literal(name(n)),
                    this::domainOf, d -> domains.stream().filter(v -> v.domain() == d).findFirst()
                            .map(v -> title(v.translationKey(), v.title())).orElse(Component.empty()),
                    id -> domainOf(id).isPresent() && graph.node(id).filter(n -> n.visibility().allowsServerSelection()).isPresent(),
                    UiTheme.TEXT, UiTheme.MANILA, UiTheme.TEXT_MUTED, UiTheme.GREEN));
        }
        if (!review.open()) ResearchMapPresentation.addAbout(rows, about, review);
        inspectorBody.content(withOverflow(rows), inspectorScroll);
    }

    private List<ResearchTreeInspectorRow> withOverflow(List<ResearchTreeInspectorRow> body) {
        var rows = new ArrayList<ResearchTreeInspectorRow>();
        if (font.width(inspectorTitle()) > panel.width()-38)
            rows.add(ResearchTreeInspectorRow.text(ResearchTreeInspectorRow.Kind.SECTION,Component.literal(inspectorTitle()),UiTheme.TEXT));
        var status = inspectorStatus();
        if (font.split(status.text(),panel.width()-20).size() > 2)
            rows.add(ResearchTreeInspectorRow.text(ResearchTreeInspectorRow.Kind.EXPLANATION,status.text(),status.color()));
        rows.addAll(body);
        return rows;
    }

    private void appendRoute(List<ResearchTreeInspectorRow> rows) {
        var snapshot = route.snapshot().orElse(null);
        if (route.status() == ResearchTreeRouteReviewState.Status.SUMMARY) {
            rows.add(ResearchTreeInspectorRow.text(ResearchTreeInspectorRow.Kind.EXPLANATION,
                    Component.translatable(BUY+"summary"),UiTheme.MANILA));
            return;
        }
        if (snapshot == null) return;
        var ids = snapshot.purchaseIds();
        rows.add(ResearchTreeInspectorRow.text(ResearchTreeInspectorRow.Kind.SECTION,
                Component.translatable(BUY+"path",ids.size()),UiTheme.MANILA));
        for (int i=0; i<ids.size(); i++) {
            var id = ids.get(i);
            var node = graph.node(id).orElseThrow();
            if (!review.open()) {
                var line = Component.translatable(BUY+"numbered",i+1,name(node));
                rows.add(selection.selected().filter(id::equals).isPresent()
                        ? ResearchTreeInspectorRow.text(ResearchTreeInspectorRow.Kind.EXPLANATION,line,UiTheme.AMBER_HIGHLIGHT)
                        : new ResearchTreeInspectorRow(ResearchTreeInspectorRow.Kind.PREREQUISITE,line,UiTheme.MANILA,Optional.of(id)));
                continue;
            }
            boolean expanded = review.expanded(i);
            rows.add(ResearchTreeInspectorRow.step(Component.translatable(BUY+(expanded ? "collapse" : "expand"),
                    i+1,name(node)),i,UiTheme.MANILA));
            if (!expanded) continue;
            if (node.benchTier() > 0) rows.add(ResearchTreeInspectorRow.text(ResearchTreeInspectorRow.Kind.EXPLANATION,
                    Component.translatable(SHEET+"bench_tier",node.benchTier()),UiTheme.TEXT_MUTED));
            if (i < route.steps().size()) {
                var step = route.steps().get(i);
                if (step.points() > 0) rows.add(ResearchTreeInspectorRow.text(ResearchTreeInspectorRow.Kind.MATERIAL,
                        ResearchMapPresentation.label("item",step.points(),com.gamergaming.taczweaponblueprints.progression.currency.ResearchCurrencyText.name(
                                ClientResearchCurrency.policy())),UiTheme.TEXT));
                for (var part : step.materials()) {
                    int index = part.index();
                    var p = currentPreview();
                    Component item;
                    if (index < snapshot.materials().size()) {
                        var material = snapshot.materials().get(index);
                        item = material.tag().<Component>map(tag -> Component.literal("#"+tag)).orElseGet(() ->
                                ResearchMapPresentation.alternatives(material.items().stream().map(Object::toString).toList()));
                    } else if (index >= p.ingredientOffset() && index < p.ingredientOffset()+p.ingredients().size())
                        item = ingredientName(p.ingredients().get(index-p.ingredientOffset()));
                    else item = Component.translatable(BUY+"index",index+1);
                    rows.add(ResearchTreeInspectorRow.text(ResearchTreeInspectorRow.Kind.MATERIAL,
                            ResearchMapPresentation.label("item",part.units(),item),UiTheme.TEXT));
                }
            }
            for (var choice : snapshot.selectedRequirements()) if (choice.dependentId().equals(id)) {
                var parent = choice.prerequisiteId();
                graph.node(parent).ifPresent(n -> rows.add(new ResearchTreeInspectorRow(ResearchTreeInspectorRow.Kind.PREREQUISITE,
                        Component.translatable(BUY + (ids.contains(parent) ? "included" : "known"),name(n)),UiTheme.MANILA,Optional.of(parent))));
            }
            if (selection.selected().filter(id::equals).isEmpty()) rows.add(new ResearchTreeInspectorRow(
                    ResearchTreeInspectorRow.Kind.PREREQUISITE,Component.translatable(BUY+"visit",name(node)),UiTheme.MANILA,Optional.of(id)));
        }
    }

    private void requestMaterialPage(int direction) {
        if (readOnly()) return;
        var preview = currentPreview();
        int to = preview.ingredientOffset() + direction
                * com.gamergaming.taczweaponblueprints.resource.research.BlueprintResearchCost.MAX_INGREDIENT_TYPES;
        if (materialPage != null || selection.selected().isEmpty()
                || !preview.acceptsMaterialPage(selection.selected().orElseThrow(), preview.ingredientOffset(), to)) return;
        materialPage = new PendingMaterialPage(selection.selected().orElseThrow(), to, builtGeneration);
        materialPageTicks = 100;
        NetworkHandler.INSTANCE.sendToServer(new com.gamergaming.taczweaponblueprints.network.ResearchMaterialPageRequestPacket(
                menu.containerId, builtGeneration, materialPage.target(), preview.ingredientOffset(), to));
        refreshInspector();
    }

    private String clip(String text, int room) {
        if (font.width(text) <= room) {
            return text;
        }
        return font.plainSubstrByWidth(text, Math.max(0, room - font.width("…"))) + "…";
    }

    // ---- what each blueprint says ----

    private record Status(Component text, int color) { }

    private boolean learned(ResourceLocation id) {
        if (mixed && map.tile(id)!=null) return map.tile(id).state()==ProjectProgress.Status.COMPLETE;
        return graph.node(id).map(ResearchTreeGraph.Node::learned).orElse(false);
    }

    private ResearchSheetReadiness.Result readiness(ResearchTreeGraph.Node node) {
        var cache = ClientResearchAffordabilityState.snapshot();
        boolean rejected = selection.failed() && selection.selected().filter(node.blueprintId()::equals).isPresent();
        var evidence = !rejected && cache.enabled() && cache.publicationGeneration() == builtGeneration
                ? Optional.ofNullable(cache.results().get(node.blueprintId()))
                : Optional.<com.gamergaming.taczweaponblueprints.progression.ResearchAffordabilitySnapshot.Entry>empty();
        return ResearchSheetReadiness.evaluate(node, previewFor(node), evidence, benchTooLow(node), menu.routeGuidanceAvailable());
    }

    private boolean benchTooLow(ResearchTreeGraph.Node node) {
        return node.benchTier() > benchLevel();
    }

    private boolean creative() {
        return minecraft != null && minecraft.player != null && minecraft.player.isCreative();
    }

    /** Apply the synced access rules without changing the tier used for placement or the bench title. */
    private int benchLevel() {
        var rules = com.gamergaming.taczweaponblueprints.init.ModConfigs.BLUEPRINT.researchFeatureSnapshot();
        return ResearchSheetTiles.accessLevel(menu.workbenchTier().level(), rules.enforceResearchTiers(),
                creative(), rules.creativeBypassesWorkbenchTiers());
    }

    private String name(ResearchTreeGraph.Node node) {
        return names.computeIfAbsent(node.blueprintId(), ignored -> {
            if (!node.visibility().revealsName()) {
                return Component.translatable(ResearchTreeGraph.REDACTED_NAME_KEY).getString();
            }
            String plain = ChatFormatting.stripFormatting(ClientResearchCurrency.text(node.nameKey()).getString());
            if (plain == null) {
                return "";
            }
            return switch (domain) {
                case WEAPONS -> ItemNameFilterHelper.filterGunName(plain);
                case AMMO -> ItemNameFilterHelper.filterAmmoName(plain);
                case ATTACHMENTS -> plain;
            };
        });
    }

    private static Component tierName(TechTreeSheetLayout.Tier tier) {
        if (tier.benchTier() == TechTreeSheetLayout.UNKNOWN_ROW) {
            return Component.translatable("gui.taczweaponblueprints.journal.category.undisclosed");
        }
        return tier.benchTier() > 0 ? Component.translatable(SHEET + "bench_tier", tier.benchTier())
                : title(tier.translationKey(), tier.title());
    }

    private static Component benchName(int benchTier) {
        return Component.translatable("block.taczweaponblueprints." + switch (benchTier) {
            case 2 -> "advanced_research_bench";
            case 3 -> "experimental_research_bench";
            default -> "research_bench";
        });
    }

    /** A tier's gate is shut while the bench in use is below the tier it needs. */
    private boolean gateShut(TechTreeSheetLayout.Tier tier) {
        return tier.benchTier() > benchLevel();
    }

    private static Component title(Optional<String> translationKey, String fallback) {
        return translationKey.<Component>map(key -> Component.translatableWithFallback(key, fallback))
                .orElseGet(() -> Component.literal(fallback));
    }

    private Component hoverReason(ResearchTreeGraph.Node node) {
        var ready = readiness(node);
        if (ready.message() == ResearchTreeSelectedNodePresenter.Message.READY) {
            return ready.quotedCost() < 0 ? Component.translatable(SHEET + "hover.ready_check")
                    : ready.quotedCost() > 0 ? ClientResearchCurrency.text(SHEET + "hover.ready", ready.quotedCost())
                    : Component.translatable(SHEET + "hover.ready_free");
        }
        switch (ready.message()) {
            case CHECKING_REQUIREMENTS -> {
                if (!ResearchSheetReadiness.checking(selection.checking(), selection.selected(), node.blueprintId()))
                    return Component.empty();
            }
            case WORKBENCH_TIER_REQUIRED -> {
                return ResearchSheetHover.tier(requiredTier(node), benchLevel());
            }
            case PREREQUISITES_REQUIRED, LOCKED -> {
                if (earlierResearchRequired() && node.visibility().revealsExactPolicy()
                        && node.hiddenPrerequisiteCount() == 0) {
                    var hint = ResearchSheetHover.prerequisites(graph.requirementGroupsOf(node.blueprintId()),
                            id -> graph.node(id).filter(n -> n.visibility().revealsName()).map(this::name));
                    if (hint.isPresent()) return hint.orElseThrow();
                }
            }
            default -> { }
        }
        return message(node, ready.message());
    }

    /** The server's preview, but only once it describes the blueprint the player is looking at. */
    private Optional<ResearchSelectionPreview> previewFor(ResearchTreeGraph.Node node) {
        if (!selection.confirmed() || selection.selected().filter(node.blueprintId()::equals).isEmpty()) return Optional.empty();
        ResearchSelectionPreview preview = menu.preview();
        return preview.blueprintId().filter(node.blueprintId()::equals).isPresent()
                ? Optional.of(preview) : Optional.empty();
    }

    private Status status(ResearchTreeGraph.Node node) {
        if (!feedback.getString().isEmpty()) return new Status(feedback, feedbackColor);
        if (readOnly()) return new Status(journalHelp(), UiTheme.TEXT_MUTED);
        if (mixed && map.tile(node.blueprintId()) == null)
            return new Status(node.visibility().revealsExactPolicy()
                    ? ResearchMapPublication.label(discoveryHint() ? "discover" : "not_visible")
                    : Component.translatable(TREE + "selection.discovery_required"), UiTheme.TEXT_MUTED);
        if (selection.failed()) return new Status(Component.translatable(SHEET + "selection.retry_hint"), UiTheme.RED);
        var ready = readiness(node);
        return new Status(message(node, ready.message()), ready.tile() == UiSheet.TileState.READY
                ? UiTheme.AMBER_HIGHLIGHT : ready.tile() == UiSheet.TileState.LEARNED ? UiTheme.GREEN : UiTheme.TEXT);
    }

    private int requiredTier(ResearchTreeGraph.Node node) {
        return previewFor(node).flatMap(p -> p.accessSummary().requiredTier())
                .map(com.gamergaming.taczweaponblueprints.progression.workbench.ResearchWorkbenchTier::level)
                .orElse(node.benchTier());
    }

    private Component message(ResearchTreeGraph.Node node, ResearchTreeSelectedNodePresenter.Message reason) {
        var preview = previewFor(node);
        if (reason == ResearchTreeSelectedNodePresenter.Message.WORKBENCH_TIER_REQUIRED) {
            return ResearchSheetHover.tier(requiredTier(node), benchLevel());
        }
        if (reason == ResearchTreeSelectedNodePresenter.Message.PROGRESSION_GATE_REQUIRED) {
            return preview.flatMap(p -> p.accessSummary().messageKey()).<Component>map(key ->
                    Component.translatableWithFallback(key, Component.translatable(TREE + "selection.progression_gate_required").getString()))
                    .orElseGet(() -> Component.translatable(TREE + "selection.progression_gate_required"));
        }
        if (reason == ResearchTreeSelectedNodePresenter.Message.CHECKING_REQUIREMENTS) {
            boolean checking = ResearchSheetReadiness.checking(selection.checking(),
                    selection.selected(), node.blueprintId());
            return checking ? ResearchMapPublication.label("checking") : Component.translatable(SHEET + "inspect_cost");
        }
        return ClientResearchCurrency.text(TREE + "selection." + reason.name().toLowerCase(Locale.ROOT));
    }

    private Component ingredientName(ResearchSelectionPreview.IngredientPreview ingredient) {
        if (ingredient.tag().isPresent()) return Component.literal("#" + ingredient.tag().orElseThrow());
        return ResearchMapPresentation.alternatives(ingredient.items().stream().map(Object::toString).toList());
    }

    // ---- actions ----

    // Keep paging out of the key. Page changes do not modify the purchase.
    private record ClassicTerms(Object fingerprint, int balance, int price, int materialTypes,
            boolean covered, boolean capacity, boolean bypass, boolean ready) {}

    private boolean shortOnResources() {
        if (mixed) return map.quote().shortOnResources();
        var p = currentPreview();
        return !p.creativeBypass() && (!p.ingredientsSatisfied() || p.pointCost() > p.pointBalance());
    }

    private ResearchSheetReview.Offer offer() {
        if (readOnly()) return null;
        if (staleInput() || panel == null || (!mixed && selection.researching()) || map.paying()) return null;
        var id = selection.selected().orElse(null);
        if (id == null) return null;
        if (mixed) {
            if (!currentMap() || !map.selected(id) || map.waiting()) return null;
            int stepCount = map.quote().steps().size();
            if (!map.canPay(id) && stepCount <= 1) return null;
            return new ResearchSheetReview.Offer(id,builtGeneration,map.canPay(id) ? map.token() : map.details(),stepCount);
        }
        var p = currentPreview();
        if (!p.pathPurchase() && !p.researchable()) return null;
        return p.routeFingerprint().map(key ->
                new ResearchSheetReview.Offer(id,builtGeneration,new ClassicTerms(key,p.pointBalance(),p.pointCost(),
                        p.ingredientTypeCount(),p.ingredientsSatisfied(),p.transactionCapacityAvailable(),
                        p.creativeBypass(),p.researchable()),p.unlockCount())).orElse(null);
    }

    private boolean payable(ResearchSheetReview.Offer offer) {
        return offer != null && (mixed ? map.canPay(offer.target()) : currentPreview().researchable());
    }

    private boolean routeReady() {
        return route.status()==ResearchTreeRouteReviewState.Status.SUMMARY
                || route.snapshot().isPresent() && !route.steps().isEmpty();
    }

    private void resetReview() {
        review.reset();
        route.clear();
        routeOffer = null;
    }

    private boolean routeFailed() {
        return route.status()==ResearchTreeRouteReviewState.Status.UNAVAILABLE;
    }

    private void readRoute(ResearchSheetReview.Offer offer) {
        if (readOnly()) return;
        if (!java.util.Objects.equals(offer,routeOffer)) {
            route.clear();
            routeOffer = offer;
            route.bind(new ResearchTreeRouteReviewState.Binding(menu.containerId,builtGeneration,
                    offer.target(),currentPreview(),offer.quote()));
        }
        route.request(net.minecraft.Util.getMillis()).ifPresent(packet -> NetworkHandler.INSTANCE.sendToServer(packet));
    }

    public void acceptRouteReview(com.gamergaming.taczweaponblueprints.network.ResearchRouteReviewResultPacket packet) {
        if (mixed || routeOffer == null || !routeOffer.equals(offer())) return;
        if (route.accept(packet,graph,net.minecraft.Util.getMillis())) {
            updateResearchButton();
            refreshInspector();
        }
    }

    private boolean canCommit(ResearchSheetReview.Offer offer) {
        return payable(offer) && review.canConfirm(offer) && (mixed ? !resourcesChanged() : offer.steps() <= 1
                || routeReady() && offer.equals(routeOffer));
    }

    private void primaryAction(boolean keyboard) {
        if (staleInput() || optionsOpen || panel == null || !researchButton.active) return;
        if (mixed && map.listFailed()) {
            refreshMap();
            return;
        }
        if (selection.failed() || retryMap()) {
            feedback = Component.empty();
            sendSelection();
            return;
        }
        var current = offer();
        if (current == null || review.open() && !review.canConfirm(current)) {
            cancelHold(false);
            updateResearchButton();
            refreshInspector();
            return;
        }
        if (!review.canConfirm(current) || routeFailed()) {
            if (routeFailed()) {
                resetReview();
            } else {
                review.inspect(current);
            }
            inspectorScroll = 0;
            updateResearchButton();
            refreshInspector();
            triggerImmediateNarration(true);
        } else if (canCommit(current)) {
            if (!holdRequired()) requestResearch();
            else if (keyboard) beginHold(true);
        }
    }

    private void updateResearchButton() {
        if (researchButton == null) return;
        if (mixed && map.listFailed() && !optionsOpen && panel != null) {
            researchButton.visible = true;
            researchButton.active = !staleInput();
            researchButton.setMessage(ResearchMapPublication.label("retry"));
            researchButton.setTooltip(null);
            return;
        }
        var current = offer();
        if (review.invalidateIfChanged(current)) {
            // Return to the current details and cancel the old confirmation.
            savedInspectorScroll = -1;
            inspectorScroll = 0;
            if (inspectorBody != null) inspectorBody.reset();
            route.clear();
            routeOffer = null;
            cancelHold(false);
        }
        // The quote supplies a path for inspection, never consent to spend it.
        if (!mixed && current != null && current.steps() > 1) readRoute(current);
        else if (routeOffer != null) {
            route.clear();
            routeOffer = null;
        }
        boolean retry = mixed ? retryMap() && selection.selected().filter(map::selected).isPresent() : selection.failed();
        boolean paying = mixed ? map.paying() : selection.researching();

        boolean needsReview = current != null && !review.canConfirm(current);
        boolean waiting = current != null && !mixed && current.steps() > 1
                && !routeFailed() && !routeReady();
        boolean blocked = !retry && !paying && !routeFailed() && !waiting && !payable(current)
                && (current != null || (mixed ? "payment".equals(map.status()) && !map.waiting()
                        : currentPreview().blueprintId().isPresent() && shortOnResources()));
        researchButton.visible = !readOnly() && !optionsOpen && panel != null
                && (blocked || retry || paying || needsReview || waiting || routeFailed() || payable(current));
        researchButton.active = researchButton.visible && !blocked && !paying && !waiting && !staleInput();
        if (!researchButton.visible) return;
        boolean hold = false;
        Component action;
        if (retry || routeFailed()) action = Component.translatable(SHEET+"selection.retry");
        else if (paying) action = ResearchMapPublication.label("submitting");
        else if (waiting) action = Component.translatable(BUY+"checking");
        else if (blocked) action = Component.translatable(BUY + (shortOnResources() ? "short" : "blocked"));
        else if (needsReview) action = Component.translatable(BUY + (review.changed() ? "recheck" : "review"));
        else {
            if (current.steps()>1) action = Component.translatable(BUY+"confirm");
            else if (!mixed) action = Component.translatable(BUY+(menu.routeGuidanceAvailable() ? "learn" : "print"));
            else if (map.tile(current.target()).kind()==ProjectPage.Kind.MILESTONE)
                action = Component.translatable(BUY+"milestone");
            else action = ResearchMapPublication.label(map.status());
            hold = holdRequired();
            if (hold) action = Component.translatable(BUY+"hold",action);
        }
        researchButton.setMessage(action);
        researchButton.setTooltip(hold ? Tooltip.create(Component.translatable(SHEET+"hold.tooltip")) : null);
    }

    private void select(ResourceLocation id) { select(id,null); }

    private void select(ResourceLocation id, UnlockKey reward) {
        choose(id,reward,0);
    }

    /** Defer only the inspection while an arrow key is held. */
    private void selectSoon(ResourceLocation id) {
        choose(id,null,4);
    }

    private void choose(ResourceLocation id, UnlockKey reward, int delay) {
        cancelHold(false);
        if (mixed) map.deselect();
        resetReview();
        matchedReward = reward;
        revealReward = reward != null;
        showNavigationHint = false;
        selection.choose(id);
        materialPage = null;
        savedInspectorScroll = -1;
        inspectorScroll = 0;
        if (inspectorBody != null) inspectorBody.reset();
        inspectorContentKey = List.of();
        feedback = Component.empty();
        selectDelay = delay;
        // Building a new panel also lays out the reward. Reset its old scroll before that happens.
        syncPanel(true);
        if (delay == 0) sendSelection();
        else updateResearchButton();
        triggerImmediateNarration(true);
    }

    private void sendSelection() {
        if (readOnly()) { updateResearchButton(); refreshInspector(); return; }
        if (selection.selected().isEmpty() || !announced) return;
        if (mixed) {
            if (currentMap()) inspectOwner(selection.selected().orElseThrow());
            updateResearchButton();
            refreshInspector();
            return;
        }
        int request = menu.nextClientActionRequestId();
        selection.sentSelection(request);
        if (feedbackColor != UiTheme.GREEN || feedbackTicks <= 0) feedback = Component.empty();
        NetworkHandler.INSTANCE.sendToServer(new ResearchBenchActionPacket(menu.containerId, request,
                ResearchBenchResearchAction.SELECT, selection.selected()));
        updateResearchButton();
        refreshInspector();
    }

    private void requestResearch() {
        if (readOnly()) return;
        if (optionsOpen || !canCommit(offer())) return;
        if (mixed) {
            resetReview();
            if (currentMap()) selection.selected().ifPresent(id -> map.confirm(id,selection.revision()));
            updateResearchButton();
            refreshInspector();
            return;
        }
        ResearchPurchaseConfirmation.Intent.from(currentPreview()).ifPresent(this::requestResearch);
    }

    private void requestResearch(ResearchPurchaseConfirmation.Intent intent) {
        if (readOnly()) return;
        if (optionsOpen || mixed || !canCommit(offer()) || !intent.matches(currentPreview())) return;
        resetReview();
        int request = menu.nextClientActionRequestId();
        classicPrint = !menu.routeGuidanceAvailable();
        selection.sentResearch(request);
        showFeedback(Component.translatable(TREE + "selection.research_pending"), UiTheme.TEXT_MUTED, 0);
        NetworkHandler.INSTANCE.sendToServer(new ResearchBenchActionPacket(menu.containerId, request,
                ResearchBenchResearchAction.RESEARCH, Optional.of(intent.target()), Optional.of(intent.quote())));
        updateResearchButton();
    }

    private void showFeedback(Component text, int color, int ticks) {
        feedback = text;
        feedbackColor = color;
        feedbackTicks = ticks;
        triggerImmediateNarration(true);
    }

    @Override
    public void acceptActionResult(int requestId, ResearchBenchMenu.ActionResult result) {
        if (result == null) return;
        if (result.action() == ResearchBenchResearchAction.SELECT) {
            if (mixed) return;
            if (selection.acceptSelection(requestId, result.blueprintId(), result.successful())) {
                if (!result.successful()) showFeedback(Component.translatable(SHEET + "selection.retry_hint"), UiTheme.RED, FEEDBACK_TICKS);
                updateResearchButton(); refreshInspector(); refreshGuidance();
            }
            return;
        }
        var completed = selection.acceptResearch(requestId, result.blueprintId(), result.successful());
        if (completed.isEmpty()) return;
        Component message = result.successful() ? Component.translatable(classicPrint
                ? BUY+"printed" : TREE + "selection.research_success")
                : ClientResearchCurrency.text(TREE + "selection." + failureKey(result.code()));
        if (!mixed && completed.orElseThrow()) {
            confirmation.cancel();
            otherReceipt = null;
            if (result.successful()) result.blueprintId().filter(id ->
                    layout.tile(id).isPresent()).ifPresent(selection::choose);
            syncPanel(true);
            showFeedback(message, result.successful() ? UiTheme.GREEN : UiTheme.RED, FEEDBACK_TICKS);
        } else {
            // Do not replace a newer selection, its feedback, or a hold on the new map.
            var title = result.blueprintId().flatMap(graph::node).map(this::name).orElse("");
            showOtherReceipt(title, message);
        }
        if (!mixed && result.successful()) {
            if (classicPrint && completed.orElseThrow()) selectDelay = 4;
            ClientResearchAffordabilityState.invalidateResources(graph, builtGeneration);
            viewportDirty = true;
            affordabilityDelay = 3;
        }
        minecraft.getSoundManager().play(result.successful()
                ? SimpleSoundInstance.forUI(SoundEvents.EXPERIENCE_ORB_PICKUP, 1.15F)
                : SimpleSoundInstance.forUI(SoundEvents.NOTE_BLOCK_BASS, 0.75F));
        updateResearchButton(); refreshInspector(); refreshGuidance();
    }

    /** Maps a refusal to wording the player can act on. Anything unexpected asks them to try again. */
    static String failureKey(ResearchBenchMenu.ActionResultCode code) {
        return switch (code) {
            case ALREADY_LEARNED -> "learned";
            case DISCOVERY_REQUIRED -> "discovery_required";
            case PREREQUISITES_REQUIRED -> "prerequisites_required";
            case POINTS_REQUIRED -> "points_required";
            case INGREDIENTS_REQUIRED -> "materials_required";
            case OUTPUT_FULL -> "inventory_space_required";
            case PROGRESSION_CAPACITY_EXHAUSTED -> "progression_capacity_exhausted";
            case WORKBENCH_TIER_REQUIRED -> "workbench_tier_required";
            case PROGRESSION_GATE_REQUIRED -> "progression_gate_required";
            case RESEARCH_DISABLED -> "research_disabled";
            case CONTENT_UNAVAILABLE -> "content_unavailable";
            case PATH_TOO_LARGE -> "path_too_large";
            case ROUTE_TOO_COMPLEX -> "route_too_complex";
            case TECH_TREE_UNAVAILABLE -> "tech_tree_unavailable";
            case UNSATISFIABLE -> "unsatisfiable";
            default -> "requirements_unavailable";
        };
    }

    // ---- input ----

    private void cancelGesture() {
        gesture.cancel();
        setDragging(false);
        if (inspectorBody != null) inspectorBody.cancelDrag();
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (confirmation.pressed() && confirmation.byKey()) confirmation.cancel();
        if (button == 0 && showNavigationHint && !readOnly() && !optionsOpen && !modal()
                && mouseY >= height-GUIDE_HEIGHT && !adviceIsActionable()) {
            showNavigationHint = false;
            return true;
        }
        if (staleInput() || gesture.active() || inspectorBody != null && inspectorBody.draggingScrollbar()
                || confirmation.pressed() && !confirmation.byKey()) return true;
        if (categoryHelp != null) {
            boolean dismiss = mouseY >= BAR_HEIGHT || categoryHelp.button().isMouseOver(mouseX, mouseY);
            closeCategoryHelp();
            if (dismiss) return true;
        }
        if (!optionsOpen && button == 0 && researchButton != null && holdRequired() && researchButton.visible
                && researchButton.active && canCommit(offer())
                && researchButton.isMouseOver(mouseX, mouseY)) {
            setFocused(null);
            beginHold(false);
            return true;
        }
        // The container screen claims every click for item slots, and this menu has none. Give the
        // click to the buttons and the search box first, then to the sheet.
        for (var child : children()) {
            if (child.mouseClicked(mouseX, mouseY, button)) {
                // Next hands focus back to the sheet so Enter researches the blueprint it just selected.
                // A callback can replace the toolbar and focus a newly created search field.
                if (children().contains(child)) {
                    setFocused(child == nextButton ? null : child);
                    if (button == 0) setDragging(true);
                }
                return true;
            }
        }
        if (optionsOpen || modal()) return true;
        if (overLegend(mouseX, mouseY)) {
            legendOpen = false;
            buildWidgets();
            return true;
        }
        if (!isDragging() && overSheet(mouseX, mouseY) && gesture.press(mouseX, mouseY, button,
                tileUnder(mouseX, mouseY).map(TechTreeSheetLayout.Tile::nodeId).orElse(null))) {
            setFocused(null);
            camera.interrupt();
            dragFromX = mouseX;
            dragFromY = mouseY;
            return true;
        }
        return false;
    }

    private void moveGesture(double x, double y) {
        if (gesture.move(x, y) != ResearchTreeGestureTracker.Movement.NONE) {
            camera.pan(x - dragFromX, y - dragFromY);
            dragFromX = x;
            dragFromY = y;
        }
    }

    @Override
    public boolean mouseDragged(double mouseX, double mouseY, int button, double dragX, double dragY) {
        if (staleInput() || categoryHelp != null) return true;
        if (gesture.active()) {
            if (gesture.ownsButton(button)) moveGesture(mouseX, mouseY);
            return true;
        }
        if (inspectorBody != null && inspectorBody.draggingScrollbar())
            return inspectorBody.mouseDragged(mouseX, mouseY, button, dragX, dragY);
        return super.mouseDragged(mouseX, mouseY, button, dragX, dragY);
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        if (button == 0) setDragging(false);
        if (staleInput() || minecraft != null && !minecraft.isWindowActive()) {
            cancelGesture();
            if (button == 0 && !confirmation.byKey()) confirmation.release();
            return true;
        }
        if (button == 0 && confirmation.pressed() && !confirmation.byKey()) {
            cancelHold(true);
            return true;
        }
        if (gesture.active()) {
            if (!gesture.ownsButton(button)) return true;
            moveGesture(mouseX, mouseY);
            var outcome = gesture.release(mouseX, mouseY, button);
            if (button == 0 && outcome.type() != ResearchTreeGestureTracker.Type.PAN_END && overSheet(mouseX, mouseY)) {
                if (camera.tiny()) {
                    camera.center(new ResearchSheetCamera.Pose(camera.worldX(mouseX), camera.worldY(mouseY), 1));
                } else {
                    outcome.nodeId().filter(id -> tileUnder(mouseX, mouseY).filter(t -> id.equals(t.nodeId())).isPresent())
                            .ifPresent(this::select);
                }
            }
            return true;
        }
        if (inspectorBody != null && inspectorBody.draggingScrollbar())
            return inspectorBody.mouseReleased(mouseX, mouseY, button);
        return super.mouseReleased(mouseX, mouseY, button);
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        boolean freshPress = confirmation.keyPressed(keyCode);
        if (optionsOpen) {
            if (keyCode == 256) toggleOptions();
            else if (freshPress && (keyCode == 258 || keyCode == 257 || keyCode == 335 || keyCode == 32))
                super.keyPressed(keyCode,scanCode,modifiers);
            return true;
        }
        if (staleInput()) {
            if (keyCode == 256) onClose();
            return true;
        }
        if (categoryHelp != null) {
            if (keyCode == 256 || keyCode == 258) closeCategoryHelp();
            if (keyCode != 258) return true; // Tab continues to the next control.
        }
        // F5 must also work inside a compact inspector or a focused search field.
        if (keyCode == 294 && mixed) {
            refreshMap();
            return true;
        }
        if (!freshPress && (getFocused() == inspectorBody || getFocused() == researchButton)) return true;
        if (inspectorBody != null && inspectorBody.visible && inspectorBody.isFocused()
                && inspectorBody.keyPressed(keyCode, scanCode, modifiers)) return true;
        boolean typing = searchBox != null && searchBox.isFocused();
        if (keyCode == 256 && legendOpen) {
            legendOpen = false;
            buildWidgets();
            return true;
        }
        if (keyCode == 256 && review.open() && !typing) {
            cancelHold(false);
            review.reset();
            inspectorScroll = 0;
            updateResearchButton();
            refreshInspector();
            return true;
        }
        if (keyCode == 256 && panel != null && (!searchOpen || modal())) {
            dismissInspector();
            return true;
        }
        if (modal() && keyCode != 257 && keyCode != 335 && keyCode != 32 && keyCode != 258) {
            if (keyCode == 259 && !backKeyDown) { goBack(); backKeyDown = true; }
            else if (keyCode >= 264 && keyCode <= 269) {
                setFocused(inspectorBody);
                inspectorBody.keyPressed(keyCode,scanCode,modifiers);
            }
            return true;
        }
        if (keyCode == 256 && searchOpen) {
            toggleSearch();
            return true;
        }
        if (typing) {
            if (keyCode == 264 || keyCode == 265) { cycleHit(keyCode == 264 ? 1 : -1); return true; }
            if (keyCode == 257 || keyCode == 335) {
                if (freshPress) jumpToNextMatch();
                return true;
            }
            // While typing, letters must not trigger the inventory key and close the bench.
            return searchBox.keyPressed(keyCode, scanCode, modifiers) || searchBox.canConsumeInput();
        }
        if (panel != null && keyCode >= 266 && keyCode <= 269) {
            setFocused(inspectorBody);
            return inspectorBody.keyPressed(keyCode,scanCode,modifiers);
        }
        if (gesture.active() && keyCode != 256) return true;
        if (keyCode == 70 && ((modifiers & 2) != 0 || minecraft != null && hasControlDown())) {
            if (!searchOpen) {
                toggleSearch();
            } else {
                setFocused(searchBox);
            }
            return true;
        }
        if (legendOpen && keyCode != 258) return true;
        if (!layout.tiles().isEmpty()) {
            switch (keyCode) {
                case 70 -> {
                    if (!fitKeyDown) camera.toggleFit();
                    fitKeyDown = true;
                    return true;
                }
                case 61, 334 -> { camera.zoom(1); return true; }
                case 45, 333 -> { camera.zoom(-1); return true; }
                case 48, 320 -> { camera.actualSize(); return true; }
                case 259 -> {
                    if (!backKeyDown) goBack();
                    backKeyDown = true;
                    return true;
                }
            }
        }
        if (keyCode == 78) {
            jumpToNextReady();
            return true;
        }
        int dx = keyCode == 262 ? 1 : keyCode == 263 ? -1 : 0;
        int dy = keyCode == 264 ? 1 : keyCode == 265 ? -1 : 0;
        if (dx != 0 || dy != 0) {
            layout.neighbor(selection.selected().orElse(null), dx, dy).ifPresent(tile -> {
                setFocused(null);
                selectSoon(tile.nodeId());
                camera.reveal(tile);
            });
            return true;
        }
        // Also cover Space routed through a focused button by the parent screen.
        if (!freshPress && (getFocused() == null || getFocused() == researchButton)) return true;
        if ((keyCode == 257 || keyCode == 335 || keyCode == 32 && getFocused() == researchButton)
                && researchButton.active && (getFocused() == null || getFocused() == researchButton)) {
            primaryAction(true);
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    @Override
    public boolean keyReleased(int keyCode, int scanCode, int modifiers) {
        confirmation.keyReleased(keyCode);
        if (keyCode == 70) fitKeyDown = false;
        if (keyCode == 259) backKeyDown = false;
        if ((keyCode == 257 || keyCode == 335 || keyCode == 32) && confirmation.pressed() && confirmation.byKey()) {
            cancelHold(true);
            return true;
        }
        return super.keyReleased(keyCode, scanCode, modifiers);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double vertical) {
        if (optionsOpen || staleInput() || categoryHelp != null || gesture.active() || isDragging() || overLegend(mouseX, mouseY)) return true;
        if (inspectorBody != null && inspectorBody.visible && (modal() || inspectorBody.isMouseOver(mouseX, mouseY))) {
            inspectorBody.wheel(vertical);
            return true;
        }
        if (overSheet(mouseX, mouseY) && (inspectorBody == null || !inspectorBody.draggingScrollbar())) {
            camera.wheel(0, vertical, mouseX, mouseY, scrollToPan,
                    minecraft != null && hasControlDown(), minecraft != null && hasShiftDown());
        }
        return true;
    }

    @Override
    protected void updateNarrationState(NarrationElementOutput output) {
        if (staleInput()) {
            output.add(NarratedElementType.HINT, ResearchMapPublication.waitingMessage(publicationWait));
            return;
        }
        super.updateNarrationState(output);
        if (optionsOpen) {
            output.add(NarratedElementType.HINT,Component.translatable(VIEW+"options"));
            return;
        }
        if (categoryHelp != null) {
            output.add(NarratedElementType.HINT, categoryHelp.text());
            output.add(NarratedElementType.USAGE, Component.translatable(SHEET + "category.dismiss"));
            return;
        }
        if (legendOpen && !layout.tiles().isEmpty()) {
            var help = Component.translatable(SHEET + "legend.title");
            for (var shortcut : shortcuts()) {
                help.append(". ").append(shortcut.key()).append(" ").append(shortcut.action());
            }
            if (!camera.fitted()) help.append(". ").append(Component.translatable(SHEET + "legend.sideways"));
            help.append(". ").append(Component.translatable(SHEET + "legend.extra"));
            output.add(NarratedElementType.USAGE, help);
            return;
        }
        if (layout.tiles().isEmpty() && !categories.isEmpty()) {
            var tab = categories.stream().filter(item -> item.domain() == domain).findFirst().orElseThrow();
            output.add(NarratedElementType.HINT, categorySummary(tab));
            output.add(NarratedElementType.USAGE, categoryAdvice(tab));
            return;
        }
        if (searchBox != null && searchBox.isFocused() && resultButton != null && !searchText.isBlank()) {
            output.add(NarratedElementType.HINT,resultButton.getMessage());
            return;
        }
        if (panel != null) {
            output.add(NarratedElementType.HINT,Component.literal(inspectorTitle()).append(". ").append(inspectorStatus().text()));
            return;
        }
        if (!layout.tiles().isEmpty()) {
            output.add(NarratedElementType.USAGE, guideMessage());
        }
    }
}
