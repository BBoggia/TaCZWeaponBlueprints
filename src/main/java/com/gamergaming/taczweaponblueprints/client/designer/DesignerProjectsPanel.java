package com.gamergaming.taczweaponblueprints.client.designer;

import com.gamergaming.taczweaponblueprints.progression.TreeResearchResultMode;
import com.gamergaming.taczweaponblueprints.research.designer.*;
import com.google.gson.*;
import com.gamergaming.taczweaponblueprints.progression.project.ProjectKnowledge;
import com.gamergaming.taczweaponblueprints.research.catalog.RecipeBinding;
import com.gamergaming.taczweaponblueprints.research.catalog.ResearchUnlockDefinition;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.*;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import java.util.*;
import java.util.concurrent.Callable;
import java.util.function.Consumer;

/** Stages one node at a time. Only a reviewed, current proposal can change the document. */
final class DesignerProjectsPanel extends Screen {
    private enum Page { GRID, ICON, MATERIAL, LIST, DETAILS, REWARDS, RULES, LINKS, TEST, REVIEW, REPORT, DISCARD }
    private final ResearchDesignerWorkspaceScreen host;
    private final ResearchDesignerProject source;
    private final ResearchDesignerCapture capture;
    private final Map<String,String> names = new LinkedHashMap<>();
    private final List<JsonObject> saved;
    private final List<String> items;
    private final List<DesignerMelee.Choice> melee;
    private final Map<String, JsonObject> blueprintProjects = new HashMap<>();
    private final Map<String, JsonObject> permissionProjects = new HashMap<>();
    private final List<Runnable> rows = new ArrayList<>();
    private final Map<Integer,String> labels = new LinkedHashMap<>();
    private Page page = Page.LIST, previous;
    private int start, x, w, y, capacity;
    private JsonObject node, original, options;
    private final Map<String, String> gridRows = new TreeMap<>();

    private void openGrid() {
        if (gridRows.isEmpty()) {
            var facts = capture.json().getAsJsonObject("registry_facts");
            var permissions = facts.getAsJsonObject("grid_permissions");
            var grid = facts.getAsJsonObject("crafting_grid");
            if (grid != null) grid.entrySet().forEach(entry -> {
                String recipe = entry.getKey();
                String permission = permissions != null && permissions.has(recipe)
                        ? permissions.get(recipe).getAsString() : "No restriction";
                gridRows.put(recipe, entry.getValue().getAsString() + " · " + recipe + " · " + permission);
            });
        }
        show(Page.GRID);
    }

    private String query = "", heading, error = "", fragments = "0";
    private boolean busy, known, supplied = true, profileReview;
    private int bench = 3;
    private TreeResearchResultMode mode;
    private ResearchDesignerStructure.Proposal proposal;
    private List<String> report = List.of();
    private DesignerProjectSimulation.Input continued;
    private DesignerWorkQueue.Handle work;

    DesignerProjectsPanel(ResearchDesignerWorkspaceScreen host) {
        super(Component.literal("Research projects"));
        this.host = host;
        source = host.editingSession().project();
        capture = host.editingCapture().orElseThrow();
        melee = DesignerMelee.choices(source, capture);
        saved = source.draft().projects().stream().map(DesignerJson.ObjectValue::json).toList();
        items = capture.json().getAsJsonObject("registry_facts").getAsJsonObject("items").keySet().stream().sorted().toList();
        for (var existing : saved) for (var grant : existing.getAsJsonArray("grants")) {
            var g = grant.getAsJsonObject();
            var assignments = "blueprint".equals(g.get("type").getAsString()) ? blueprintProjects : permissionProjects;
            assignments.putIfAbsent(id(g), existing);
        }
        for (var n : source.draft().nodes()) n.blueprintId().ifPresent(id -> names.put(id, host.editingName(id)));
        mode = host.simulationState().resultMode();
    }

    private void show(Page next) {
        page = next;
        start = 0;
        query = error = "";
        rebuildWidgets();
    }
    private Button button(int left, int top, int width, String label, Runnable action) {
        var text = Component.literal(label);
        var b = Button.builder(Component.literal(font.plainSubstrByWidth(label, width - 8)), ignored -> {
            if (busy && top != 6) return;
            try { error = ""; action.run(); }
            catch (RuntimeException e) { fail(e); }
        }).bounds(left, top, width, 20).build();
        b.setTooltip(Tooltip.create(text));
        return addRenderableWidget(b);
    }
    private void fail(Exception e) {
        busy = false;
        error = Objects.toString(e.getMessage(), "Could not validate this change.");
        rebuildWidgets();
    }
    private void assigned(String title, JsonObject project) {
        row(DesignerText.tr("build.assignment", title, name(project)), () -> {
            throw new IllegalArgumentException(DesignerText.tr("build.edit_assignment"));
        });
    }

    private void row(String title, Runnable action) {
        rows.add(() -> button(x, y, w, title, action));
    }
    private void field(String title, String value, int max, Consumer<String> setter) {
        rows.add(() -> {
            int width = Math.min(125, w / 3);
            labels.put(y, title);
            var box = new EditBox(font, x + width, y, w - width, 19, Component.literal(title));
            box.setMaxLength(max);
            box.setValue(value);
            box.setResponder(setter);
            addRenderableWidget(box);
        });
    }
    private void text(JsonObject object, String key, String label, int max) {
        field(label, object.has(key) ? object.get(key).getAsString() : "", max, s -> object.addProperty(key, s));
    }
    private void number(JsonObject object, String key, String label, int max) {
        field(label, object.has(key) ? object.get(key).getAsString() : "", 10, s -> {
            if (s.isBlank()) { object.remove(key); return; }
            if (object == options) node.add("options", options);
            try {
                int v = Integer.parseInt(s);
                if (v < 0 || v > max) throw new NumberFormatException();
                object.addProperty(key, v);
            } catch (NumberFormatException ex) { object.addProperty(key, s); }
        });
    }
    private void toggle(JsonObject obj, String key, String title, boolean fallback) {
        boolean value = obj.has(key) ? obj.get(key).getAsBoolean() : fallback;
        row(title + (value ? " · On" : " · Off"), () -> {
            if (obj == options) node.add("options", options);
            obj.addProperty(key, !value);
            rebuildWidgets();
        });
    }
    private void cycle(String field, String title, String... choices) {
        String value = node.has(field) ? node.get(field).getAsString() : choices[0];
        row(title + " · " + value.replace('_',' '), () -> {
            if ("shares".equals(field) && "weighted".equals(value))
                for (var grant : grants()) grant.getAsJsonObject().remove("weight");
            node.addProperty(field, choices[(Arrays.asList(choices).indexOf(value) + 1) % choices.length]);
            rebuildWidgets();
        });
    }
    private static String name(JsonObject item) { return item.getAsJsonObject("display").get("name").getAsString(); }
    private static String id(JsonObject item) { return item.get("id").getAsString(); }
    private JsonArray grants() { return node.getAsJsonArray("grants"); }
    private boolean milestone() { return "milestone".equals(node.get("kind").getAsString()); }
    private void edit(JsonObject value, boolean existing) {
        profileReview = false;
        original = existing ? value : null;
        node = value.deepCopy();
        continued = null;
        show(Page.DETAILS);
    }
    private void create(String kind) {
        var fresh = DesignerProjects.create(source, kind, host.editingDomain());
        var selection = host.editingSelection();
        if (!kind.equals("milestone")) for (var n : source.draft().nodes()) {
            if (!selection.contains(n.id()) || n.blueprintId().isEmpty()) continue;
            if (fresh.getAsJsonArray("grants").isEmpty()) {
                var place = fresh.getAsJsonObject("placement");
                n.branchId().ifPresent(b -> place.addProperty("branch", b));
                if (n.placement().json().has("rank")) place.add("rank", n.placement().json().get("rank"));
            }
            fresh.getAsJsonArray("grants").add(DesignerProjects.reference("blueprint", n.blueprintId().get()));
            if (kind.equals("individual")) break;
        }
        edit(fresh, false);
    }
    private void details() {
        var display = node.getAsJsonObject("display");
        text(display, "name", "Name", 128);
        if (!milestone()) row("Choose rewards (" + grants().size() + ")", () -> show(Page.REWARDS));
        text(display, "description", "Description", 512);
        row("Choose icon · " + display.get("icon").getAsString(), () -> show(Page.ICON));
        text(display, "icon", "Icon item ID", 256);
        row("Placement · " + node.getAsJsonObject("placement").get("category").getAsString(), () -> show(Page.RULES));
        int tier = node.has("tier") ? node.get("tier").getAsInt() : 0;
        row("Research tier · " + (tier == 0 ? "Automatic" : tier), () -> {
            if (tier == 3) node.remove("tier"); else node.addProperty("tier", tier + 1);
            rebuildWidgets();
        });
        if (node.has("cost")) {
            number(node.getAsJsonObject("cost"), "points", "Base price", 1_000_000_000);
            if (!milestone()) row("Use automatic cost (clears materials)", () -> { node.remove("cost"); rebuildWidgets(); });
        } else row("Cost · Automatic (currency only)", () -> {
            var cost = new JsonObject();
            cost.addProperty("points", 1);
            cost.add("ingredients", new JsonArray());
            node.add("cost", cost);
            rebuildWidgets();
        });
        row("Prerequisites (" + (node.has("requirements") ? node.getAsJsonArray("requirements").size() : 0) + ")", () -> show(Page.LINKS));
        row("Advanced", () -> show(Page.RULES));
        if (original != null) row(milestone() ? "Review removal" : "Review split into individual entries", () -> review(true));
    }
    private void rules() {
        var place = node.getAsJsonObject("placement");
        text(place, "branch", "Branch ID", 256);
        number(place, "rank", "Rank", 1_000_000);
        if (original == null) text(node, "id", "Stable ID", 256);
        else row("Stable ID · " + id(node), () -> minecraft.keyboardHandler.setClipboard(id(node)));
        if (!milestone()) {
            cycle("completion", "Completion", "automatic","manual");
            cycle("acquisition", "Acquisition", "standard","research_only","blueprint_only");
            cycle("shares", "Price for partial progress", "proportional","fixed","weighted");
            if (node.has("shares") && "weighted".equals(node.get("shares").getAsString()))
                for (var grant : grants()) number(grant.getAsJsonObject(), "weight", "Weight " + id(grant.getAsJsonObject()), 1_000_000);
        } else toggle(node, "mandatory", "Mandatory milestone", false);
        cycle("visibility", "Visibility", "full","preview","name","silhouette","hidden");
        toggle(node, "enabled", "Enabled", true);
        options = node.has("options") ? node.getAsJsonObject("options") : new JsonObject();
        number(options, "percent", "Price %", 10_000);
        toggle(options, "proportional_materials", "Scale materials with progress", false);
        toggle(options, "transferable", "Allow document transfers", true);
        toggle(options, "require_study_prerequisites", "Check prerequisites when studying", true);
        if ("project".equals(node.get("kind").getAsString())) {
            boolean reproduce = options.has("reproduce") && options.get("reproduce").getAsBoolean();
            row("Allow reprinting · " + (reproduce ? "On" : "Off"), () -> {
                DesignerProjects.setReproduction(options, !reproduce);
                node.add("options", options);
                rebuildWidgets();
            });
            if (reproduce)
                number(options, "copy_percent", "Copy %", 10_000);
        }
        number(options, "revision", "Revision", Integer.MAX_VALUE);
        toggle(options, "free", "Free research (requires zero cost)", false);
        toggle(options, "allow_free_print", "Allow free printing", false);
        if (node.has("cost")) {
            var cost = node.getAsJsonObject("cost");
            var parts = cost.has("ingredients") ? cost.getAsJsonArray("ingredients") : new JsonArray();
            for (var part : parts) {
                var ingredient = part.getAsJsonObject();
                if (ingredient.has("items") && ingredient.getAsJsonArray("items").size() == 1)
                    field("Material ID", ingredient.getAsJsonArray("items").get(0).getAsString(), 256,
                            s -> ingredient.getAsJsonArray("items").set(0, new JsonPrimitive(s)));
                number(ingredient, "count", "Amount", 1_000_000);
                row("Remove " + ingredient, () -> { parts.remove(part); rebuildWidgets(); });
            }
            row("Add a material", () -> show(Page.MATERIAL));
        }
    }
    private void pickItem() {
        for (var item : items) if (matches(item)) row(item, () -> {
            if (page == Page.ICON) {
                node.getAsJsonObject("display").addProperty("icon", item);
                show(Page.DETAILS);
            } else {
                var ingredient = new JsonObject();
                var ids = new JsonArray();
                ids.add(item);
                ingredient.add("items", ids);
                ingredient.addProperty("count", 1);
                var cost = node.getAsJsonObject("cost");
                if (!cost.has("ingredients")) cost.add("ingredients", new JsonArray());
                cost.getAsJsonArray("ingredients").add(ingredient);
                show(Page.RULES);
            }
        });
    }
    private void pick(boolean links) {
        var groups = node.has("requirements") ? node.getAsJsonArray("requirements") : new JsonArray();
        if (links) {
            for (var group : groups) row("Remove requirement " + group, () -> { groups.remove(group); rebuildWidgets(); });
            for (var other : saved) if (!id(other).equals(id(node)) && matches(name(other) + id(other))) {
                String type = other.has("mandatory") && other.get("mandatory").getAsBoolean() ? "gate" : "node";
                row("+ Require " + name(other), () -> require(type, id(other)));
            }
        }
        if (!links && "weapons".equals(node.getAsJsonObject("placement").get("category").getAsString())) {
            for (var grant : grants()) {
                var reward = grant.getAsJsonObject();
                if ("permission".equals(reward.get("type").getAsString())
                        && id(reward).startsWith(source.namespace() + ":designer/melee/")
                        && melee.stream().noneMatch(choice -> choice.permission().equals(id(reward))))
                    row("Remove missing melee reward · " + id(reward), () -> { grants().remove(grant); rebuildWidgets(); });
            }
            for (var choice : melee) {
                String id = choice.permission();
                String label = "Melee · " + choice.weapon().replace('_', ' ');
                if (!matches(label + " " + choice.weapon())) continue;
                var selectedGrant = grants().asList().stream().filter(g -> isPermission(g, id)).findFirst();
                var owner = permissionProjects.get(id);
                if (selectedGrant.isEmpty() && owner != null && !id(owner).equals(id(node))) {
                    assigned(label, owner);
                    continue;
                }
                row((selectedGrant.isPresent() ? "✓ " : "+ ") + label, () -> {
                    if (selectedGrant.isPresent()) grants().remove(selectedGrant.get());
                    else {
                        if ("individual".equals(node.get("kind").getAsString())) node.add("grants", new JsonArray());
                        if (grants().size() >= 64) throw new IllegalArgumentException("A project can have up to 64 rewards.");
                        grants().add(DesignerProjects.reference("permission", id));
                        if (!node.has("cost")) {
                            var cost = new JsonObject();
                            cost.addProperty("points", 1);
                            node.add("cost", cost);
                        }
                    }
                    rebuildWidgets();
                });
            }
        }
        var selected = new HashMap<String,JsonElement>();
        for (var grant : grants()) if (grant.getAsJsonObject().get("type").getAsString().equals("blueprint"))
            selected.put(id(grant.getAsJsonObject()), grant);
        names.forEach((id, title) -> {
            if (!matches(title + " " + id)) return;
            if (links) {
                if (!selected.containsKey(id)) row("+ Require blueprint · " + title, () -> require("blueprint", id));
            } else if (!selected.containsKey(id) && blueprintProjects.containsKey(id)
                    && (original == null || original.getAsJsonArray("grants").asList().stream().noneMatch(g -> id(g.getAsJsonObject()).equals(id)))) {
                assigned(title, blueprintProjects.get(id));
            } else row((selected.containsKey(id) ? "✓ " : "+ ") + title + " · " + id, () -> {
                if (selected.containsKey(id)) grants().remove(selected.get(id));
                else {
                    if ("individual".equals(node.get("kind").getAsString())) node.add("grants", new JsonArray());
                    if (grants().size() >= 64) throw new IllegalArgumentException("A project can have up to 64 rewards.");
                    grants().add(DesignerProjects.reference("blueprint", id));
                }
                rebuildWidgets();
            });
        });
    }
    private static boolean isPermission(JsonElement grant, String permission) {
        var value = grant.getAsJsonObject();
        return "permission".equals(value.get("type").getAsString()) && permission.equals(id(value));
    }

    private void require(String type, String id) {
        var group = new JsonArray();
        group.add(DesignerProjects.reference(type, id));
        if (!node.has("requirements")) node.add("requirements", new JsonArray());
        var groups = node.getAsJsonArray("requirements");
        if (!groups.contains(group)) groups.add(group);
        rebuildWidgets();
    }
    private boolean matches(String text) { return text.toLowerCase(Locale.ROOT).contains(query.toLowerCase(Locale.ROOT)); }

    private <T> void run(Callable<T> task, Consumer<T> success) {
        busy = true;
        rebuildWidgets();
        work = DesignerClientWork.submit(task, result -> {
            if (!host.isDetail(this)) return;
            busy = false;
            success.accept(result);
        }, e -> { if (host.isDetail(this)) fail(e); });
    }
    private void review(boolean split) {
        if (split && !node.equals(original)) throw new IllegalArgumentException("Discard or apply your edits before splitting.");
        var staged = split ? original : node.deepCopy();
        var savedNode = Optional.ofNullable(original);
        run(() -> DesignerProjects.review(source, capture, staged, split, savedNode), value -> {
            proposal = value;
            report = value.changes();
            show(Page.REVIEW);
        });
    }
    private void test(boolean resume) {
        var state = host.simulationState();
        String target = id(original);
        var seed = new LinkedHashSet<>(state.learned());
        var permissions = new HashMap<>(state.projects().permissions());
        var archive = new HashMap<String,Integer>();
        for (var grant : original.getAsJsonArray("grants")) {
            var entry = grant.getAsJsonObject();
            boolean firstKnown = known && grant == original.getAsJsonArray("grants").get(0);
            if (!"blueprint".equals(entry.get("type").getAsString())) {
                if (firstKnown) melee.stream().filter(choice -> isPermission(grant, choice.permission())).findFirst()
                        .ifPresent(choice -> permissions.put(ResourceLocation.tryParse(choice.permission()),
                                new RecipeBinding.Output(ResearchUnlockDefinition.MELEE, ResourceLocation.tryParse(choice.weapon()))));
                continue;
            }
            if (firstKnown) seed.add(id(entry));
            else if (Integer.parseInt(fragments) > 0) archive.put(id(entry), Integer.parseInt(fragments));
        }
        var knowledge = new ProjectKnowledge(permissions, state.projects().confirmations(), state.projects().recent());
        var base = new DesignerSimulation.State(seed, state.discovered(), state.exempt(),
                supplied ? DesignerSimulation.testSupplies(source, capture) : state.inventory(),
                supplied ? 100000 : state.points(), bench, state.creative(), mode, state.outputs(), knowledge);
        var input = resume ? continued : new DesignerProjectSimulation.Input(base, archive, knowledge);
        run(() -> DesignerProjectSimulation.test(source, capture, target, input), result -> {
            continued = result.after().orElse(null);
            report = result.notes();
            show(Page.REPORT);
        });
    }
    private void back() {
        if (busy) { if (work != null) work.cancel(); busy = false; rebuildWidgets(); return; }
        switch (page) {
            case GRID -> show(Page.LIST);
            case LIST -> host.closeDetail();
            case DETAILS -> {
                if (node.equals(original)) show(Page.LIST);
                else { previous = page; show(Page.DISCARD); }
            }
            case DISCARD -> show(previous);
            case MATERIAL -> show(Page.RULES);
            case REPORT -> show(Page.TEST);
            case REVIEW -> show(profileReview ? Page.LIST : Page.DETAILS);
            default -> show(Page.DETAILS);
        }
    }
    @Override public void onClose() { back(); }
    @Override public void removed() { if (work != null) work.cancel(); }
    @Override protected void init() {
        rows.clear();
        labels.clear();
        w = Math.min(width - 16, 560);
        x = (width - w) / 2;
        heading = "Projects · " + page.name().toLowerCase(Locale.ROOT);
        button(x, 6, 56, "Back", this::back);
        if (busy) { heading = "Checking project…"; return; }
        y = 32;
        if (page == Page.GRID || page == Page.ICON || page == Page.MATERIAL || page == Page.REWARDS || page == Page.LINKS || page == Page.LIST && source.supportsProjects()) {
            var box = new EditBox(font, x, y, w, 18, Component.literal("Search names or IDs"));
            box.setHint(Component.literal("Search names or IDs"));
            box.setMaxLength(256);
            box.setValue(query);
            box.setResponder(value -> {
                query = value; start = 0;
                minecraft.execute(() -> {
                    if (!host.isDetail(this) || busy) return;
                    rebuildWidgets();
                    children().stream().filter(EditBox.class::isInstance).findFirst().ifPresent(this::setFocused);
                });
            });
            addRenderableWidget(box);
            y += 24;
        }
        switch (page) {
            case GRID -> {
                heading = DesignerText.tr("build.grid_recipes");
                gridRows.forEach((id, label) -> {
                    if (matches(label)) rows.add(() -> {
                        var copy = button(x, y, w, label, () -> {
                            minecraft.keyboardHandler.setClipboard(id);
                            heading = DesignerText.tr("build.copied_id", id);
                        });
                        copy.setTooltip(Tooltip.create(Component.literal(label + "\n" + DesignerText.tr("build.copy_id"))));
                    });
                });
                if (gridRows.isEmpty()) row("Capture the server again to list grid recipes.", this::back);
            }
            case LIST -> {
                button(x + w - 94, 6, 94, "Grid recipes", () -> openGrid());
                if (!source.supportsProjects()) {
                    row("Upgrade a copy to edit research projects", () -> host.saveCopy(true));
                    row("Your original stays in the old format.", this::back);
                    break;
                }
                int cell = (w - 6) / 3;
                button(x, y, cell, "Add individual", () -> create("individual"));
                button(x + cell + 3, y, cell, "Add project", () -> create("project"));
                button(x + cell * 2 + 6, y, cell, "Add milestone", () -> create("milestone"));
                y += 24;
                if (DesignerProjects.needsProfileAccess(source))
                    row("Projects may be hidden · Review profile access", () -> {
                        proposal = DesignerProjects.profileAccess(source);
                        profileReview = true;
                        report = proposal.changes();
                        show(Page.REVIEW);
                    });
                if (!melee.isEmpty()) row("Add melee research", () -> {
                    var fresh = DesignerProjects.create(source, "project", "weapons");
                    fresh.getAsJsonObject("display").addProperty("icon", "minecraft:iron_sword");
                    edit(fresh, false);
                    show(Page.REWARDS);
                });
                for (var item : saved) if (matches(name(item) + id(item) + item.get("grants")))
                    row(name(item) + " · " + item.get("kind").getAsString() + " · " + item.getAsJsonArray("grants").size(),
                            () -> edit(item, true));
                if (rows.isEmpty()) row("Shift-click entries on the tree or choose rewards here.", () -> create("project"));
            }
            case DETAILS -> {
                details();
                button(x + w - 68, 6, 68, "Review", () -> review(false));
                if (original != null) button(x + w - 120, 6, 48, "Test", () -> {
                    if (!original.equals(node)) throw new IllegalArgumentException("Review and apply edits before testing.");
                    show(Page.TEST);
                });
            }
            case ICON, MATERIAL -> pickItem();
            case LINKS, REWARDS -> pick(page == Page.LINKS);
            case RULES -> rules();
            case TEST -> {
                row("Result · " + (mode.learnsDirectly() ? "Learn" : "Print"), () -> {
                    mode = mode.learnsDirectly() ? TreeResearchResultMode.CREATE_BLUEPRINT : TreeResearchResultMode.DIRECT_LEARN;
                    rebuildWidgets();
                });
                row("Research Bench · " + bench, () -> { bench = bench % 3 + 1; rebuildWidgets(); });
                row("First reward known · " + known, () -> { known = !known; rebuildWidgets(); });
                row(supplied ? "Sample supplies" : "Use Test inventory", () -> { supplied = !supplied; rebuildWidgets(); });
                if (original.getAsJsonArray("grants").asList().stream()
                        .anyMatch(g -> "blueprint".equals(g.getAsJsonObject().get("type").getAsString())))
                    field("Fragments each", fragments, 9, value -> fragments = value);
                row("Run test", () -> test(false));
            }
            case REVIEW, REPORT -> {
                if (page == Page.REVIEW) button(x + w - 70, 6, 70, "Apply", () -> host.applyEditing(proposal));
                else if (continued != null) button(x + w - 70, 6, 70, "Repeat", () -> test(true));
                for (String message : report) for (var line : font.getSplitter().splitLines(message, w - 12, net.minecraft.network.chat.Style.EMPTY))
                    rows.add(() -> labels.put(y, line.getString()));
            }
            case DISCARD -> row("Discard staged changes", () -> show(Page.LIST));
        }
        capacity = Math.max(1, (height - y - 47) / 23);
        start = Math.max(0, Math.min(start, Math.max(0, rows.size() - 1) / capacity * capacity));
        for (int i = start; i < Math.min(start + capacity, rows.size()); i++, y += 23) rows.get(i).run();
        button(x, height - 25, 65, "Previous", () -> { start -= capacity; rebuildWidgets(); }).active = start > 0;
        button(x + w - 65, height - 25, 65, "Next", () -> { start += capacity; rebuildWidgets(); }).active = start + capacity < rows.size();
    }
    @Override public void renderBackground(GuiGraphics g,int mx,int my,float dt) {
        g.fill(0, 0, width, height, 0xFF101C27);
    }
    @Override public void render(GuiGraphics g, int mx, int my, float dt) {
        super.render(g, mx, my, dt);
        g.drawString(font, font.plainSubstrByWidth(heading, w - (page == Page.DETAILS ? 190 : page == Page.LIST ? 162 : page == Page.GRID ? 64 : 140)), x + 62, 12, 0x70D8CD);
        labels.forEach((top, text) -> {
            int room = page == Page.REPORT || page == Page.REVIEW ? w : Math.min(125, w / 3) - 4;
            g.drawString(font, font.plainSubstrByWidth(text, room), x, top + 5, 0xDAE8EF);
            if (my >= top && my < top + 19 && mx >= x && mx < x + room && font.width(text) > room)
                g.renderTooltip(font, font.split(Component.literal(text), w), mx, my);
        });
        if (!busy && !rows.isEmpty()) g.drawCenteredString(font, (start + 1) + "–" + Math.min(rows.size(), start + capacity) + " / " + rows.size(), width / 2, height - 19, 0xAEC3CC);
        if (!error.isEmpty()) {
            g.drawString(font, font.plainSubstrByWidth(error, w), x, height - 41, 0xFFBB77);
            if (my >= height - 46) g.renderTooltip(font, font.split(Component.literal(error), w - 12), mx, my);
        }
    }
}
