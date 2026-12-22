package com.gamergaming.taczweaponblueprints.client;

import java.util.*;
import com.gamergaming.taczweaponblueprints.client.ui.UiTheme;
import com.gamergaming.taczweaponblueprints.client.ui.UiSheet;
import com.gamergaming.taczweaponblueprints.network.ProjectPage.*;
import com.gamergaming.taczweaponblueprints.progression.currency.ResearchCurrencyText;
import com.gamergaming.taczweaponblueprints.progression.project.ProjectProgress;
import com.gamergaming.taczweaponblueprints.research.catalog.NodeRequirement;
import com.gamergaming.taczweaponblueprints.research.catalog.UnlockKey;
import com.gamergaming.taczweaponblueprints.research.tree.ResearchTechTreeContract.Domain;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** Presentation of disclosed owners. A reward can match a search without becoming a second purchase. */
final class ResearchMapPresentation {
    private static final String KEY = "gui.taczweaponblueprints.projects.";
    private final ResearchMapSession session;
    private final Map<String,String> names = new HashMap<>();
    private final Map<String,ItemStack> icons = new HashMap<>();

    ResearchMapPresentation(ResearchMapSession session) { this.session = session; }

    void reload() {
        icons.clear();
        names.clear();
        for (var entry : ClientBlueprintJournal.snapshot().entries()) {
            if (!entry.visibility().revealsIdentity()) continue;
            entry.blueprintId().ifPresent(id -> {
                var name = BlueprintJournalScreen.displayName(entry);
                names.put(id.toString(),name.isBlank() ? id.getPath() : name);
            });
        }
    }

    static Component label(String key, Object... args) { return Component.translatable(KEY + key, args); }

    String title(Tile t) {
        return t.kind() == Kind.CLASSIC ? names.getOrDefault(t.id(), t.id()) : t.title();
    }

    String rewardName(Reward r) {
        if (r.melee().isPresent()) {
            var stack = fallback(r);
            return stack.is(Items.PAPER) ? r.melee().get().getPath().replace('_',' ') : stack.getHoverName().getString();
        }
        if (r.display().id().isPresent()) {
            var id = r.display().id().get();
            if (r.display().kind()==OutputKind.TAG) {
                String key = "tag.item."+id.getNamespace()+"."+id.getPath().replace('/','.');
                return net.minecraft.locale.Language.getInstance().getOrDefault(key,"#"+id);
            }
            String suffix = "";
            if (r.display().kind()==OutputKind.VARIANT) {
                int slash = id.getPath().lastIndexOf('/');
                if (slash <= 0) return id.toString();
                suffix = " · "+id.getPath().substring(slash+1);
                id = ResourceLocation.tryParse(id.getNamespace()+":"+id.getPath().substring(0,slash));
            }
            return (BuiltInRegistries.ITEM.containsKey(id) ? BuiltInRegistries.ITEM.get(id).getDescription().getString()
                    : id.toString()) + suffix;
        }
        String id = r.key().id().toString();
        return r.key().type()==UnlockKey.Type.PERMISSION ? id : names.getOrDefault(id,id);
    }

    private String name(Reward r) {
        String value = rewardName(r);
        if (r.key().type()!=UnlockKey.Type.PERMISSION) return value;
        return label(r.melee().isPresent() ? "melee" : "permission").getString() + " · " + value;
    }

    ItemStack materialIcon(ResourceLocation id) {
        return icons.computeIfAbsent("material/" + id, ignored -> BuiltInRegistries.ITEM.containsKey(id)
                ? new ItemStack(BuiltInRegistries.ITEM.get(id)) : ItemStack.EMPTY);
    }

    ItemStack authored(Tile tile) {
        return icons.computeIfAbsent(tile.icon(), id -> {
            var key = ResourceLocation.tryParse(id);
            if (key == null || !BuiltInRegistries.ITEM.containsKey(key) || id.equals("minecraft:paper"))
                return ItemStack.EMPTY;
            return new ItemStack(BuiltInRegistries.ITEM.get(key));
        });
    }

    ItemStack fallback(Reward reward) {
        return icons.computeIfAbsent("reward/" + reward.key(), ignored -> {
            if (reward.display().kind() == OutputKind.ITEM && reward.display().id().isPresent()) {
                var id = reward.display().id().get();
                if (BuiltInRegistries.ITEM.containsKey(id)) return new ItemStack(BuiltInRegistries.ITEM.get(id));
            }
            if (reward.melee().isPresent()) {
                var stack = com.gamergaming.taczweaponblueprints.compat.LesRaisinsMelee.icon(reward.melee().get());
                if (!stack.isEmpty()) return stack;
            }
            return new ItemStack(Items.PAPER);
        });
    }

    static String count(Tile t) {
        return t.rewards().isEmpty() ? "" : t.rewards().stream().filter(Reward::known).count() + "/" + t.rewards().size();
    }

    Component hover(Tile t, UiSheet.TileState state, int bench,
            int room, java.util.function.ToIntFunction<Component> width) {
        var detail = summary(t);
        var id = ResourceLocation.tryParse(t.id());
        if (session.canPay(id)) {
            detail = label(session.status().equals("learn") ? "ready_now" : session.status());
            for (var line : session.details()) if (line.type()==Line.PRICE && line.number()>0) {
                var price = label("total",line.number(),ResearchCurrencyText.name(ClientResearchCurrency.policy()));
                var priced = detail.copy().append(" · ").append(price);
                if (width.applyAsInt(priced)<=room) detail = priced;
                break;
            }
        } else if (state==UiSheet.TileState.LOCKED) {
            var gate = ResearchSheetTiles.missingGate(t);
            if (gate != null) {
                detail = ResearchSheetHover.requires(title(session.catalog().get(gate.parent())),
                        ResearchSheetHover.missingGates(t));
            } else if (t.state()!=ProjectProgress.Status.EXTERNAL && t.state()!=ProjectProgress.Status.UNAVAILABLE) {
                String reason = session.selected(id) && !session.waiting() ? session.status() : "";
                detail = switch (reason) {
                    case "blocked", "prerequisite", "unavailable", "external", "capacity", "output" -> label(reason);
                    default -> ResearchSheetHover.tier(t.tier(), bench);
                };
            }
        }
        if (t.kind()==Kind.PROJECT || t.kind()==Kind.MILESTONE) {
            var kind = t.kind()==Kind.PROJECT ? label("project").copy().append(" "+count(t)) : label("milestone").copy();
            if (state==UiSheet.TileState.OPEN && !ResearchSheetTiles.confirmation(t)) {
                if (t.kind()==Kind.MILESTONE) return kind;
                // On an unquoted project, use the spare space to identify its actual unlocks.
                var preview = kind.copy();
                for (int i=0; i<Math.min(2,t.rewards().size()); i++) {
                    var next = preview.copy().append((i==0 ? " · " : ", ")+name(t.rewards().get(i)));
                    if (width.applyAsInt(next)>room) break;
                    preview = next;
                }
                return preview;
            }
            var full = kind.append(" · ").append(detail);
            if (width.applyAsInt(full)<=room) return full;
        }
        return detail;
    }

    Component summary(Tile t) {
        if (t.state() == ProjectProgress.Status.COMPLETE) return label("complete");
        if (t.state() == ProjectProgress.Status.EXTERNAL) return label("external");
        if (ResearchSheetTiles.confirmation(t)) return label("confirm_needed");
        if (t.state() == ProjectProgress.Status.UNAVAILABLE) return label("unavailable");
        if (t.kind() == Kind.PROJECT) return label("progress",count(t));
        return t.kind() == Kind.MILESTONE ? label("milestone") : Component.empty();
    }

    private static ResearchTreeInspectorRow text(Component label, int color) {
        return ResearchTreeInspectorRow.text(ResearchTreeInspectorRow.Kind.EXPLANATION,label,color);
    }

    private static ResearchTreeInspectorRow link(Tile tile, Component label) {
        return new ResearchTreeInspectorRow(ResearchTreeInspectorRow.Kind.PREREQUISITE, label, UiTheme.MANILA,
                Optional.of(ResourceLocation.tryParse(tile.id())));
    }

    static Component item(String value) {
        if (value.startsWith("#")) return Component.literal(value);
        var key = ResourceLocation.tryParse(value);
        if (key == null || !BuiltInRegistries.ITEM.containsKey(key)) return Component.literal(value);
        return BuiltInRegistries.ITEM.get(key).getDescription();
    }

    private String destination(Tile owner, Tile target, java.util.function.Function<Domain,Component> category) {
        return owner.domain()==target.domain() ? title(owner)
                : category.apply(owner.domain()).getString() + " · " + title(owner);
    }

    static Component purchase(String key, Object... args) {
        return Component.translatable("gui.taczweaponblueprints.tech_tree.purchase." + key, args);
    }

    static Component alternatives(List<String> values) {
        var result = Component.empty();
        for (int i = 0; i < values.size(); i++) {
            if (i != 0) result.append(purchase("or"));
            result.append(item(values.get(i)));
        }
        return result;
    }

    private static ResearchTreeInspectorRow section(Component title) {
        return ResearchTreeInspectorRow.text(ResearchTreeInspectorRow.Kind.SECTION, title, UiTheme.MANILA);
    }

    private void rewards(List<ResearchTreeInspectorRow> rows, Tile tile, UnlockKey match) {
        for (var reward : tile.rewards()) {
            boolean matched = reward.key().equals(match);
            var line = Component.literal((matched ? "› " : "") + name(reward));
            if (reward.known() || reward.external())
                line.append(" · ").append(label(reward.known() ? "known" : "external_state"));
            rows.add(ResearchTreeInspectorRow.reward(reward, line, matched ? UiTheme.AMBER_HIGHLIGHT
                    : reward.known() ? UiTheme.GREEN : UiTheme.TEXT, matched));
        }
    }

    private static void cost(List<ResearchTreeInspectorRow> rows, Component name, int have, int need,
            Optional<ResourceLocation> icon) {
        ResearchTreeInspectorCosts.add(rows,name,have,need,false,icon,UiTheme.TEXT,UiTheme.TEXT_MUTED,UiTheme.GREEN,UiTheme.RED);
    }

    private void path(List<ResearchTreeInspectorRow> rows, Tile target, ResearchSheetQuote quote,
            ResearchSheetReview review, java.util.function.Function<Domain,Component> category, UnlockKey match) {
        long count = quote.steps().stream().map(step -> session.catalog().get(step.owner().text()))
                .flatMap(tile -> tile.rewards().stream()).filter(r -> !r.known() && !r.external())
                .map(Reward::key).distinct().count();
        rows.add(section(purchase(count == 1 ? "path_one" : "path", count)));
        for (int i = 0; i < quote.steps().size(); i++) {
            var step = quote.steps().get(i);
            var owner = session.catalog().get(step.owner().text());
            String name = destination(owner, target, category);
            boolean selected = owner.id().equals(target.id());
            if (!review.open()) {
                var numbered = purchase("numbered", i + 1, name);
                rows.add(selected ? text(numbered, UiTheme.AMBER_HIGHLIGHT) : link(owner, numbered));
            } else {
                rows.add(ResearchTreeInspectorRow.step(purchase(review.expanded(i) ? "collapse" : "expand",
                        i + 1, name), i, UiTheme.MANILA));
            }
            if ((!selected || review.open()) && owner.kind() != Kind.CLASSIC) rewards(rows, owner, match);
            if (!review.open() || !review.expanded(i)) continue;
            if (owner.kind()==Kind.MILESTONE) rows.add(text(purchase("milestone_effect"),UiTheme.TEXT_MUTED));
            if (owner.tier() > 0) rows.add(text(Component.translatable("gui.taczweaponblueprints.tech_tree.bench_tier",owner.tier()),UiTheme.TEXT_MUTED));
            if (step.owner().number() > 0) rows.add(text(label("item",step.owner().number(),
                    ResearchCurrencyText.name(ClientResearchCurrency.policy())),UiTheme.TEXT));
            for (var m : step.materials()) rows.add(text(label("item",m.need(),alternatives(m.alternatives())),UiTheme.TEXT));
            if (!selected) rows.add(link(owner,purchase("visit",title(owner))));
        }
    }

    List<ResearchTreeInspectorRow> rows(Tile t, ResearchSheetReview review,
            java.util.function.Function<Domain,Component> category, UnlockKey match) {
        var rows = new ArrayList<ResearchTreeInspectorRow>();
        boolean current = session.selected(ResourceLocation.tryParse(t.id()));
        var details = current ? session.details() : List.<Detail>of();
        var quote = current ? session.quote() : ResearchSheetQuote.read(details);
        var price = quote.price();
        var currency = ResearchCurrencyText.name(ClientResearchCurrency.policy());
        boolean path = quote.steps().size() > 1;
        boolean prints = price != null && ("PRINT".equals(price.text()) || "COPY".equals(price.text()));
        if (!path || !review.open()) {
            Component heading = t.kind() == Kind.MILESTONE ? label("milestone") : label("new_reward");
            if (t.tier() > 0) heading = heading.copy().append(" · ").append(Component.translatable(
                    "gui.taczweaponblueprints.tech_tree.bench_tier", t.tier()));
            rows.add(section(heading));
            rewards(rows, t, match);
            if (prints) rows.add(text(purchase("print_effect"),UiTheme.MANILA));
            else if (t.kind()==Kind.MILESTONE) rows.add(text(purchase("milestone_effect"),UiTheme.MANILA));
            else if ("confirm".equals(session.status()) && current) rows.add(text(purchase("manual"),UiTheme.MANILA));
        }
        if (path && !review.open()) path(rows, t, quote, review, category, match);
        Link shownGate = null;
        if (current && price == null && !session.waiting() && t.state()!=ProjectProgress.Status.COMPLETE) {
            var gate = ResearchSheetTiles.missingGate(t);
            if (gate != null) {
                var owner = session.catalog().get(gate.parent());
                rows.add(section(label("gate")));
                rows.add(link(owner,purchase("separate",destination(owner,t,category))));
                shownGate = gate;
            }
        }
        if (price != null) {
            rows.add(section(purchase(path ? "path_cost" : "total")));
            if (price.number() > 0 || !quote.totals().isEmpty()) {
                rows.add(ResearchTreeInspectorCosts.header(UiTheme.TEXT_MUTED));
                if (price.number() > 0) cost(rows,currency,price.available(),price.number(),ClientResearchCurrency.policy().item());
                for (var m : quote.totals()) {
                    var icon = m.alternatives().size() == 1 ? Optional.ofNullable(ResourceLocation.tryParse(m.alternatives().get(0)))
                            : Optional.<ResourceLocation>empty();
                    cost(rows,alternatives(m.alternatives()),m.have(),m.need(),icon);
                }
            } else if (quote.steps().stream().allMatch(step -> step.discounts().isEmpty()))
                rows.add(text(purchase("free"),UiTheme.GREEN));
        }
        for (var step : quote.steps()) {
            var owner = session.catalog().get(step.owner().text());
            if (step.owner().partialCredit()) rows.add(text(purchase("credit",title(owner)),UiTheme.GREEN));
            for (var d : step.discounts()) rows.add(d.type()==Line.FRAGMENTS
                    ? text(label("fragments",d.number(),names.getOrDefault(d.text(),d.text())),UiTheme.TEXT)
                    : text(label("saved",d.number(),currency),UiTheme.GREEN));
        }
        if (path && review.open()) path(rows, t, quote, review, category, match);
        // A quoted path already lists every purchase, including indirect prerequisites.
        if (!prints && t.state()!=ProjectProgress.Status.COMPLETE && price == null)
            requirements(rows, t, shownGate, category);
        if (!review.open()) {
            var about = new ArrayList<ResearchTreeInspectorRow>();
            for (var detail : details) if (detail.type()==Line.DESCRIPTION)
                about.add(text(Component.literal(detail.text()), UiTheme.TEXT_MUTED));
            if (price != null && price.number() > price.available()) earningHint(about);
            addAbout(rows, about, review);
        }
        return rows;
    }

    static void addAbout(List<ResearchTreeInspectorRow> rows, List<ResearchTreeInspectorRow> about, ResearchSheetReview review) {
        if (about.isEmpty()) return;
        rows.add(ResearchTreeInspectorRow.text(ResearchTreeInspectorRow.Kind.ABOUT,
                purchase(review.about() ? "less" : "about"), UiTheme.MANILA));
        if (review.about()) rows.addAll(about);
    }

    private void requirements(List<ResearchTreeInspectorRow> rows, Tile t, Link shownGate,
            java.util.function.Function<Domain,Component> category) {
        int last = -1;
        String heading = "";
        for (int i=0; i<t.links().size(); i++) {
            var edge = t.links().get(i);
            if (!edge.required() || edge == shownGate) continue;
            if (last != edge.group()) {
                last = edge.group();
                boolean any = i+1 < t.links().size() && t.links().get(i+1).group()==last;
                String key = edge.type()==NodeRequirement.Type.GATE ? "gate"
                        : any ? "any" : "required";
                if (any || !key.equals(heading)) rows.add(section(label(key)));
                heading = key;
            }
            var owner = session.catalog().get(edge.parent());
            String value = destination(owner,t,category);
            if (edge.member() >= 0) value = label("member", name(owner.rewards().get(edge.member())), value).getString();
            var title = Component.literal((edge.met() ? "✓ " : "") + value);
            rows.add(link(owner, title));
        }
    }

    static void earningHint(List<ResearchTreeInspectorRow> rows) {
        // Help entries are filtered by the server for profile, visibility and remaining awards.
        ClientResearchPointPresentationState.help().entries().stream().findFirst().ifPresent(source ->
                rows.add(text(label("earn_here",ClientResearchCurrency.text(source.nameKey())),UiTheme.MANILA)));
    }
}
