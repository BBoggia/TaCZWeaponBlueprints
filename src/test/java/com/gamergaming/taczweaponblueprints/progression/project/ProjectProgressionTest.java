package com.gamergaming.taczweaponblueprints.progression.project;

import static org.junit.jupiter.api.Assertions.*;
import static com.gamergaming.taczweaponblueprints.progression.TreeResearchResultMode.*;
import static com.gamergaming.taczweaponblueprints.resource.research.ResearchCatalogTest.fixture;

import java.io.IOException;
import java.util.*;
import java.util.function.Consumer;
import com.gamergaming.taczweaponblueprints.capabilities.*;
import com.gamergaming.taczweaponblueprints.progression.PlayerProgressionAdminService;
import com.gamergaming.taczweaponblueprints.progression.ResearchRouteFingerprint;
import com.gamergaming.taczweaponblueprints.progression.currency.*;
import com.gamergaming.taczweaponblueprints.progression.fragment.*;
import com.gamergaming.taczweaponblueprints.progression.project.ProjectPlanner.*;
import com.gamergaming.taczweaponblueprints.research.catalog.*;
import com.google.gson.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.*;
import org.junit.jupiter.api.*;

class ProjectProgressionTest {
    static final ResearchCurrencyPolicy BANK = ResearchCurrencyPolicy.banked(100, 1);
    static final ResearchCurrencyPolicy PHYSICAL = ResearchCurrencyPolicy.physical(
            ResourceLocation.tryParse("minecraft:iron_nugget"), 1);
    static final Rules RULES = new Rules((n, g) -> true, n -> false, id -> BlueprintFragmentPolicy.DISABLED);
    static final String GROUP = "fundamentals";
    static ResearchCatalogPublication catalog;

    @BeforeAll static void bootstrap() throws IOException {
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
        catalog = fixture(files -> {}, true);
    }

    static ResourceLocation id(String id) { return ResourceLocation.tryParse("example:" + id); }
    static ResearchNodeId node(String key) { return new ResearchNodeId(id("classic"), id(key)); }
    static UnlockKey key(String name) { return UnlockKey.blueprint(id(name)); }
    static void edit(Map<String,String> files, String name, Consumer<JsonObject> change) {
        files.compute("research_projects/" + name, (k, json) -> {
            var result = JsonParser.parseString(json).getAsJsonObject();
            change.accept(result);
            return result.toString();
        });
    }
    static ResearchCatalogPublication group(Consumer<JsonObject> change) throws IOException {
        return fixture(files -> edit(files, GROUP, change), true);
    }
    static void addMember(JsonObject def) {
        var member = def.getAsJsonArray("grants").get(0).deepCopy().getAsJsonObject();
        member.addProperty("id", "example:classic");
        def.getAsJsonArray("grants").add(member);
    }
    static void options(JsonObject def, String json) {
        def.add("options", JsonParser.parseString(json));
    }
    static PlayerRecipeData player(String... known) {
        var data = new PlayerRecipeData();
        data.setResearchPoints(50);
        for (var name : known) assertTrue(data.applyBlueprintLearning(BlueprintLearningMutation.Request.commit(
                id(name).toString(), id("recipe/" + name).toString())).committed());
        return data;
    }
    static List<ItemStack> slots() {
        var slots = new ArrayList<>(Collections.nCopies(36, ItemStack.EMPTY));
        slots.set(0, new ItemStack(Items.PAPER, 2));
        slots.set(1, new ItemStack(Items.IRON_NUGGET, 50));
        return slots;
    }
    static Optional<Plan> learn(ResearchCatalogPublication publication, PlayerRecipeData player, String name) {
        return ProjectPlanner.plan(publication, player, node(name), DIRECT_LEARN, RULES);
    }
    static Optional<Plan> print(ResearchCatalogPublication publication, PlayerRecipeData player) {
        return ProjectPlanner.plan(publication, player, node(GROUP), CREATE_BLUEPRINT, RULES);
    }
    static PlayerRecipeData restore(PlayerRecipeData player) {
        var saved = player.serializeNBT().copy();
        var copy = new PlayerRecipeData();
        copy.deserializeNBT(saved.copy());
        assertEquals(saved, copy.serializeNBT());
        return copy;
    }

    @Test void everySubsetPaysExactlyOnceForBothCurrencies() {
        for (var currency : List.of(BANK, PHYSICAL)) for (int mask = 0; mask < 8; mask++) {
            var known = new ArrayList<String>();
            for (int bit = 0; bit < 3; bit++) if ((mask & 1 << bit) != 0) known.add("abc".substring(bit,bit+1));
            var data = restore(player(known.toArray(String[]::new)));
            int count = 3 - known.size();
            var inv = slots();
            var result = learn(catalog, data, GROUP);
            if (count == 0) {
                assertTrue(result.isEmpty());
                continue;
            }
            var plan = result.orElseThrow();
            assertEquals(10 * count, plan.points());
            var before = data.serializeNBT().copy();
            assertTrue(ProjectTransaction.canCommit(plan, catalog, currency, data, inv));
            assertEquals(before, data.serializeNBT());
            var receipt = ProjectTransaction.execute(plan, catalog, currency, data, inv, null).orElseThrow();
            assertEquals(count, receipt.transitions().size());
            assertEquals(plan.grants(), receipt.grants());
            assertEquals(50 - 10 * count, receipt.balance());
            assertEquals(currency == BANK ? receipt.balance() : 50, data.getResearchPoints());
            assertEquals(currency == BANK ? 50 : receipt.balance(), inv.get(1).getCount());
            assertTrue(inv.get(0).isEmpty());
            assertTrue(learn(catalog, restore(data), GROUP).isEmpty());
            assertEquals(1, data.projects().recent().size());
            assertTrue(ProjectTransaction.execute(plan, catalog, currency, data, slots(), null).isEmpty());
        }
    }

    @Test void oneRoundingStepStableWeightsFixedAndFree() throws IOException {
        var data = player("a");
        var rounded = group(def -> def.getAsJsonObject("cost").addProperty("points", 25));
        assertEquals(17, learn(rounded, data, GROUP).orElseThrow().points());
        var scaled = group(def -> {
            addMember(def);
            def.getAsJsonObject("cost").addProperty("points", 40);
            options(def, "{percent:80,proportional_materials:true}");
        });
        var plan = learn(scaled, player("a","b"), GROUP).orElseThrow();
        assertEquals(1, plan.steps().get(0).price().cost().ingredients().get(0).count());
        assertEquals(24, learn(scaled, data, GROUP).orElseThrow().points());
        for (boolean reverse : List.of(false, true)) {
            var weighted = group(def -> {
                def.getAsJsonObject("cost").addProperty("points", 100);
                def.addProperty("shares", "weighted");
                var grants = def.getAsJsonArray("grants");
                int[] weights = {60,25,15};
                for (int i=0; i<3; i++) grants.get(i).getAsJsonObject().addProperty("weight", weights[i]);
                if (reverse) grants.add(grants.remove(0));
            });
            assertEquals(40, learn(weighted, data, GROUP).orElseThrow().points());
        }
        var fixed = group(def -> def.addProperty("shares", "fixed"));
        assertEquals(30, learn(fixed, data, GROUP).orElseThrow().points());
        var free = group(def -> { def.remove("cost"); options(def, "{free:true}"); });
        var noCharge = learn(free, data, GROUP).orElseThrow();
        assertEquals(0, noCharge.points());
        assertTrue(noCharge.materials().isEmpty());
        assertTrue(print(free, data).isEmpty());
    }

    @Test void fragmentsOnlyDiscountEligibleMissingSharesOnce() {
        var policy = new BlueprintFragmentPolicy(BlueprintFragmentPolicy.CompletionMode.TARGETED_RESEARCH_BOOST,
                2, 10, BlueprintFragmentDiscount.percentage(5000), 0);
        var data = player("a");
        for (String name : List.of("a","b","c")) data.applyArchivedFragmentMutation(
                PlayerProgressValueMutation.Request.commit(id(name).toString(), 0, name.equals("c") ? 1 : 2));
        var rules = new Rules(RULES.eligible(), RULES.creativeBypass(), id -> policy);
        var plan = ProjectPlanner.plan(catalog, data, node(GROUP), DIRECT_LEARN, rules).orElseThrow();
        assertEquals(15, plan.points());
        var inv = slots();
        inv.set(0, ItemStack.EMPTY);
        assertTrue(ProjectTransaction.execute(plan, catalog, BANK, data, inv, null).isEmpty());
        assertEquals(2, data.getArchivedBlueprintFragments().get("example:b"));
        assertTrue(ProjectTransaction.execute(plan, catalog, BANK, data, slots(), null).isPresent());
        assertEquals(Map.of("example:a",2, "example:c",1), data.getArchivedBlueprintFragments());
    }

    @Test void requiredMemberAndNodeUseDifferentKnowledgeAndGatesRemainMandatory() throws IOException {
        var data = player("b");
        assertEquals(List.of(key("e")), learn(catalog,data,"member").orElseThrow().grants());
        assertEquals(2, learn(catalog,player(),"member").orElseThrow().steps().size());
        var optional = fixture(files -> {}, false);
        for (var pub : List.of(optional,catalog)) assertTrue(learn(pub,data,"advanced").isEmpty());
        var gate = learn(catalog,data,"workshop").orElseThrow();
        assertEquals(4, gate.points());
        assertTrue(ProjectTransaction.execute(gate, catalog, BANK, data, slots(), null).isPresent());
        var restored = restore(data);
        assertTrue(learn(catalog,restored,"workshop").isEmpty());
        assertEquals(List.of(key("a"),key("c"),key("d")), learn(catalog,restored,"advanced").orElseThrow().grants());
        assertEquals(List.of(key("d")), learn(optional,restored,"advanced").orElseThrow().grants());
    }

    @Test void permissionsAndManualStateSurviveReloadButNewMembersAreNeverImplied() throws IOException {
        var manual = group(def -> def.addProperty("completion","manual"));
        var data = player("a","b","c");
        var confirm = learn(manual, data, GROUP).orElseThrow();
        assertEquals(0, confirm.points());
        assertTrue(confirm.materials().isEmpty());
        assertTrue(ProjectTransaction.execute(confirm, manual, BANK, data, slots(), null).isPresent());
        var permission = learn(manual, data,"navigation").orElseThrow();
        var receipt = ProjectTransaction.execute(permission, manual, BANK, data, slots(), null).orElseThrow();
        assertTrue(receipt.transitions().isEmpty());
        var restored = restore(data);
        assertEquals(43, restored.getResearchPoints());
        assertTrue(learn(manual, restored, "navigation").isEmpty());
        var renamed = group(def -> {
            def.addProperty("completion","manual");
            def.getAsJsonObject("display").addProperty("name", "New title");
        });
        assertTrue(learn(renamed, restored, GROUP).isEmpty());
        var revised = group(def -> { def.addProperty("completion","manual"); options(def,"{revision:2}"); });
        assertEquals(0, learn(revised,restored,GROUP).orElseThrow().points());
        var extended = group(def -> { def.addProperty("completion","manual"); addMember(def); });
        assertEquals(List.of(key("classic")), learn(extended,restored,GROUP).orElseThrow().grants());
    }

    @Test void failureAtAnyGrantOrHistoryWriteRestoresEverything() {
        for (int fault : List.of(1,2,3,4)) {
            var data = new PlayerRecipeData() {
                int index;
                @Override public BlueprintLearningMutation.Result applyBlueprintLearning(BlueprintLearningMutation.Request request) {
                    var result = super.applyBlueprintLearning(request);
                    if (++index == fault) throw new IllegalStateException("Injected learning failure");
                    return result;
                }
                @Override public boolean replaceProjects(ProjectKnowledge next) {
                    return super.replaceProjects(next) && fault != 4;
                }
            };
            data.setResearchPoints(50);
            var before = data.serializeNBT().copy();
            var inv = slots();
            var plan = learn(catalog,data,GROUP).orElseThrow();
            assertTrue(ProjectTransaction.execute(plan, catalog, BANK, data, inv, null).isEmpty());
            assertEquals(before,data.serializeNBT());
            assertTrue(ProjectTransaction.matches(inv, slots()));
        }
    }

    @Test void refusesGrantOverflowBeforeChargingAnything() {
        var data = player();
        var learned = new ArrayList<String>();
        for (int i=0; i<4094; i++) learned.add("example:known_" + i);
        learned.add("example:a");
        assertTrue(data.replaceProgression(learned,learned,50));
        var before = data.serializeNBT().copy();
        var plan = learn(catalog,data,GROUP).orElseThrow();
        assertFalse(ProjectTransaction.canCommit(plan, catalog, BANK, data, slots()));
        assertTrue(ProjectTransaction.execute(plan, catalog, BANK, data, slots(), null).isEmpty());
        assertEquals(before,data.serializeNBT());
    }

    @Test void paidDocumentKeepsOnlyIssuedRewardsAndSurvivesRestart() throws IOException {
        UUID issuer = UUID.randomUUID(), recipient = UUID.randomUUID(), ticket = UUID.randomUUID();
        var buyer = player("a","b");
        var purchase = print(catalog,buyer).orElseThrow();
        assertEquals(30,purchase.points());
        var doc = ResearchDocuments.Manifest.issue(catalog,purchase,issuer);
        var ledger = new ResearchDocuments();
        var transfer = new ProjectTransaction.Transfer() {
            public ItemStack output() { return new ItemStack(Items.WRITTEN_BOOK); }
            public void commit() { ledger.issue(ticket,doc); }
            public void restore() { ledger.remove(ticket,doc); }
        };
        var full = slots();
        full.replaceAll(s -> s.isEmpty() ? new ItemStack(Items.STONE) : s);
        full.get(0).grow(1);
        assertTrue(ProjectTransaction.execute(purchase, catalog, BANK, buyer, full, transfer).isEmpty());
        assertEquals(50,buyer.getResearchPoints());
        assertTrue(ledger.find(ticket).isEmpty());
        var inv = slots();
        var issued = ProjectTransaction.execute(purchase, catalog, BANK, buyer, inv, transfer).orElseThrow();
        assertTrue(issued.grants().isEmpty());
        assertTrue(inv.get(0).is(Items.WRITTEN_BOOK));
        assertEquals(20,buyer.getResearchPoints());
        assertFalse(buyer.hasBlueprint("example:c"));
        var store = ResearchDocuments.read(ledger.write(new CompoundTag()));
        assertEquals(doc,store.find(ticket).orElseThrow());
        var data = player("b");
        var more = group(ProjectProgressionTest::addMember);
        var study = doc.study(more,new ProjectProgress(more,data),recipient,RULES).orElseThrow();
        assertEquals(List.of(key("a"),key("c")),study.grants());
        var consume = new ProjectTransaction.Transfer() {
            public void commit() { store.remove(ticket, doc); }
            public void restore() { store.issue(ticket, doc); }
        };
        assertTrue(ProjectTransaction.execute(study, more, BANK, data, slots(), consume).isPresent());
        assertTrue(store.find(ticket).isEmpty());
        assertEquals(50,data.getResearchPoints());
        assertFalse(data.hasBlueprint("example:classic"));
        assertTrue(doc.study(more, new ProjectProgress(more,data),recipient,RULES).isEmpty());
        assertTrue(print(catalog,data).isEmpty());
        var copies = group(def -> options(def,"{reproduce:true,copy_percent:50}"));
        var copy = print(copies,data).orElseThrow();
        assertEquals(Action.COPY,copy.action());
        assertEquals(15,copy.points());
        var bound = group(def -> options(def,"{transferable:false}"));
        assertTrue(doc.study(bound,new ProjectProgress(bound,buyer),recipient,RULES).isEmpty());
        assertTrue(doc.study(bound,new ProjectProgress(bound,buyer),issuer,RULES).isPresent());
        var changed = group(def -> options(def,"{revision:2}"));
        assertTrue(doc.study(changed,new ProjectProgress(changed,buyer),issuer,RULES).isEmpty());
    }

    @Test void grantOwnerDiamondAndAlternativesChooseTheLeastDistinctPurchases() throws IOException {
        var diamond = fixture(files -> edit(files, "advanced", def -> def.add("requirements",JsonParser.parseString(
                "[[{type:node,id:'example:member'}],[{type:node,id:'example:fundamentals'}],"
                + "[{type:blueprint,id:'example:b'}],[{type:permission,id:'example:navigation'}]]"))), true);
        var either = fixture(files -> edit(files, "advanced", def -> def.add("requirements",JsonParser.parseString(
                "[[{type:node,id:'example:fundamentals'},{type:permission,id:'example:navigation'}]]"))), true);
        for (int mask = 0; mask < 8; mask++) {
            var known = new ArrayList<String>();
            for (int i=0; i<3; i++) if ((mask & 1<<i) != 0) known.add("abc".substring(i,i+1));
            var data = player(known.toArray(String[]::new));
            var both = learn(diamond,data,"advanced").orElseThrow();
            assertEquals(mask == 7 ? 3 : 4, both.steps().size());
            assertEquals(6 - known.size(), both.grants().size());
            assertEquals(1,both.grants().stream().filter(k -> k.type()==UnlockKey.Type.PERMISSION).count());
            assertEquals(known.contains("b") ? 0 : 1,Collections.frequency(both.grants(),key("b")));
            var best = learn(either,data,"advanced").orElseThrow();
            assertEquals(mask == 7 ? 1 : 2, best.steps().size());
            if (mask != 7) assertEquals(node("navigation"),best.steps().get(0).node().identity());
            var denied = new Rules((n, keys) -> !n.identity().equals(node("navigation")), n -> false, RULES.fragments());
            var fallback = ProjectPlanner.plan(either,data,node("advanced"),DIRECT_LEARN,denied).orElseThrow();
            assertEquals(4-known.size(),fallback.grants().size());
        }
    }

    @Test void ordinaryMilestoneIsPlannedAndMayBeSkippedWithoutGrantingIt() throws IOException {
        for (boolean earlier : List.of(true,false)) {
            var pub = fixture(files -> {
                edit(files,"workshop", def -> def.addProperty("mandatory",false));
                edit(files,"advanced", def -> def.add("requirements",JsonParser.parseString(
                        "[[{type:node,id:'example:workshop'}]]")));
            },earlier);
            var data = player();
            var plan = learn(pub,data,"advanced").orElseThrow();
            assertEquals(earlier ? 2 : 1,plan.steps().size());
            assertTrue(ProjectTransaction.execute(plan,pub,BANK,data,slots(),null).isPresent());
            assertEquals(earlier,data.projects().confirmations().containsKey(node("workshop")));
        }
    }

    @Test void externalContributionsCannotBePurchasedAndResearchOnlyStaysInTheProject() throws IOException {
        var pub = group(def -> {
            def.getAsJsonArray("grants").get(0).getAsJsonObject().addProperty("acquisition","blueprint_only");
            def.getAsJsonArray("grants").get(1).getAsJsonObject().addProperty("acquisition","research_only");
        });
        var graph = pub.active().orElseThrow();
        assertTrue(ProjectAccess.independent(graph,id("a")));
        assertFalse(ProjectAccess.independent(graph,id("b")));
        assertTrue(ProjectAccess.independent(graph,id("c")));
        assertTrue(learn(pub,player(),GROUP).isEmpty());
        assertTrue(print(pub,player()).isEmpty());
        var buyer = player("a");
        assertEquals(30,learn(pub,buyer,GROUP).orElseThrow().points());
        assertEquals(15,learn(pub,player("a","c"),GROUP).orElseThrow().points());
        var print = print(pub,buyer).orElseThrow();
        assertEquals(List.of(key("b"),key("c")),print.grants());
        var issuer = UUID.randomUUID();
        var doc = ResearchDocuments.Manifest.issue(pub,print,issuer);
        assertTrue(doc.study(pub,new ProjectProgress(pub,player()),issuer,RULES).isEmpty());
        assertEquals(print.grants(),doc.study(pub,new ProjectProgress(pub,buyer),issuer,RULES).orElseThrow().grants());
        assertTrue(doc.study(catalog,new ProjectProgress(catalog,buyer),issuer,RULES).isEmpty());
    }

    @Test void failedDeliveryOrValidationRestoresInventoryKnowledgeAndLedger() {
        var data = player();
        var plan = print(catalog,data).orElseThrow();
        var inv = slots();
        var before = data.serializeNBT().copy();
        for (boolean throwsOnCommit : List.of(true,false)) {
            var transfer = new ProjectTransaction.Transfer() {
                boolean delivered;
                public ItemStack output() { return new ItemStack(Items.WRITTEN_BOOK); }
                public void commit() {
                    delivered = true;
                    if (throwsOnCommit) throw new IllegalStateException("Injected delivery failure");
                    data.setResearchPoints(1);
                }
                public void restore() { delivered = false; }
            };
            assertTrue(ProjectTransaction.execute(plan,catalog,PHYSICAL,data,inv,transfer).isEmpty());
            assertFalse(transfer.delivered);
            assertTrue(ProjectTransaction.matches(slots(),inv));
            assertEquals(before,data.serializeNBT());
        }
    }

    @Test void mergeIdenticalMaterialPredicatesBeforeScalingAndDoNotBypassPrinting() throws IOException {
        var pub = group(def -> {
            var paper = def.getAsJsonObject("cost").getAsJsonArray("ingredients");
            paper.get(0).getAsJsonObject().addProperty("count",1);
            paper.add(paper.get(0).deepCopy());
            options(def,"{proportional_materials:true}");
        });
        var data = player("a","b");
        var plan = learn(pub,data,GROUP).orElseThrow();
        assertEquals(1, plan.steps().get(0).price().cost().ingredients().get(0).count());
        assertEquals(1,plan.materials().size());
        assertTrue(plan.steps().get(0).price().partialCredit());
        var creative = new Rules(RULES.eligible(), n -> true, RULES.fragments());
        var free = ProjectPlanner.plan(pub,data,node(GROUP),DIRECT_LEARN,creative).orElseThrow();
        assertEquals(0,free.points());
        assertTrue(free.materials().isEmpty());
        var physical = ProjectPlanner.plan(pub,data,node(GROUP),CREATE_BLUEPRINT,creative).orElseThrow();
        assertEquals(30,physical.points());
        assertEquals(2,physical.steps().get(0).price().cost().ingredients().get(0).count());
        assertFalse(physical.steps().get(0).price().partialCredit());
        assertFalse(free.steps().get(0).price().partialCredit());
    }

    @Test void adminResetSeparatesProjectKnowledgeFromPointsAndClearsHistory() {
        for (var reset : List.of(PlayerProgressionAdminService.ResetState.LEARNED,
                PlayerProgressionAdminService.ResetState.ALL, PlayerProgressionAdminService.ResetState.POINTS)) {
            var data = player("a");
            for (String name : List.of("workshop","navigation"))
                assertTrue(ProjectTransaction.execute(learn(catalog,data,name).orElseThrow(),
                        catalog,BANK,data,slots(),null).isPresent());
            assertEquals(2, data.projects().recent().size());
            assertTrue(PlayerProgressionAdminService.reset(data,reset));
            var restored = restore(data);
            assertTrue(restored.projects().recent().isEmpty());
            boolean cleared = reset != PlayerProgressionAdminService.ResetState.POINTS;
            assertEquals(cleared,restored.projects().confirmations().isEmpty());
            assertEquals(cleared,restored.projects().permissions().isEmpty());
            assertEquals(cleared,restored.getLearnedBlueprints().isEmpty());
        }
    }

    @Test void samePriceDifferentGrantsAndResultModesRequireFreshConsent() {
        var config = com.gamergaming.taczweaponblueprints.resource.research.ResearchCatalogTest.fixtureConfig();
        var first = learn(catalog,player("a"),GROUP).orElseThrow();
        var other = learn(catalog,player("b"),GROUP).orElseThrow();
        assertEquals(first.points(),other.points());
        var fingerprint = ResearchRouteFingerprint.createProjectQuote(first,catalog,config,false);
        assertTrue(fingerprint.present());
        assertEquals(fingerprint, ResearchRouteFingerprint.createProjectQuote(first,catalog,config,false));
        assertNotEquals(fingerprint, ResearchRouteFingerprint.createProjectQuote(other,catalog,config,false));
        assertNotEquals(fingerprint, ResearchRouteFingerprint.createProjectQuote(first,catalog,config,true));
        assertNotEquals(fingerprint, ResearchRouteFingerprint.createProjectQuote(first,catalog,config.withEarlierResearch(false),false));
        assertNotEquals(ResearchRouteFingerprint.createProjectQuote(learn(catalog,player(),GROUP).orElseThrow(),catalog,config,false),
                ResearchRouteFingerprint.createProjectQuote(print(catalog,player()).orElseThrow(),catalog,config,false));
    }

    @Test void invalidLedgerEntriesCannotAuthorizeStudyOrDamageOtherTickets() {
        var doc = ResearchDocuments.Manifest.issue(catalog,print(catalog,player()).orElseThrow(),UUID.randomUUID());
        var tickets = List.of(UUID.randomUUID(),UUID.randomUUID(),UUID.randomUUID());
        var store = new ResearchDocuments();
        tickets.forEach(id -> store.issue(id,doc));
        var saved = store.write(new CompoundTag());
        var entries = saved.getList("Documents",10);
        entries.add(entries.getCompound(0).copy());
        entries.getCompound(1).remove("Kind");
        var loaded = ResearchDocuments.read(saved);
        assertTrue(loaded.find(tickets.get(0)).isEmpty());
        assertTrue(loaded.find(tickets.get(1)).isEmpty());
        assertEquals(doc,loaded.find(tickets.get(2)).orElseThrow());
    }

    @Test void differentProfilesAndLargeHistoryRetainIndependentBoundedState() {
        var gates = new LinkedHashMap<ResearchNodeId,String>();
        var gate = catalog.active().orElseThrow().nodes().get(node("workshop"));
        var alternate = new ResearchNodeId(id("alternate"),id("workshop"));
        gates.put(alternate,ProjectProgress.stamp(gate));
        var state = new ProjectKnowledge(Map.of(),gates,List.of());
        var grants = java.util.stream.IntStream.range(0,1024).mapToObj(i -> key("gun_"+i)).toList();
        for (int i=0; i<80; i++) state = state.withBatch(alternate,16,grants);
        var data = player();
        data.replaceProjects(state);
        var restored = restore(data);
        assertTrue(learn(catalog,restored,"workshop").isPresent());
        assertEquals(state,restored.projects());
        assertEquals(1024,state.recent().get(0).total());
        assertEquals(64,state.recent().get(0).sample().size());
    }

    @Test void mixedRouteTakesOneArchiveSnapshotAndKeepsTheTrueTargetAfterAnAwardFailure() {
        var data = new PlayerRecipeData() {
            int reads;
            @Override public Map<String,Integer> getArchivedBlueprintFragments() {
                reads++;
                return super.getArchivedBlueprintFragments();
            }
        };
        data.setResearchPoints(50);
        var plan = learn(catalog,data,"member").orElseThrow();
        assertEquals(2,plan.steps().size());
        assertEquals(1,data.reads);
        var receipt = ProjectTransaction.execute(plan,catalog,BANK,data,slots(),null).orElseThrow();
        var paid = data.serializeNBT().copy();
        var events = new ArrayList<String>();
        var result = ProjectService.afterCommit(plan,receipt,() -> {
            events.add("award");
            throw new IllegalStateException("injected");
        }, error -> events.add("reconcile"), () -> events.add("sync"));
        assertEquals(List.of("award","reconcile","sync"),events);
        assertEquals(node("member"),result.target());
        assertEquals(4,result.learned().size());
        assertEquals(50-plan.points(),result.balance());
        assertEquals(node("member"),data.projects().recent().get(0).target());
        assertEquals("example:e",data.getRecentUnlockBatches().get(0).targetBlueprintId());
        assertTrue(learn(catalog,data,"member").isEmpty());
        assertEquals(paid,data.serializeNBT());
    }

    @Test void aFailedDebitOrMilestoneSaveLeavesACleanRetry() {
        for (boolean debitFailure : List.of(true,false)) {
            var data = new PlayerRecipeData() {
                boolean fail = true;
                @Override public boolean spendResearchPoints(int amount) {
                    return super.spendResearchPoints(amount) && !(debitFailure && fail);
                }
                @Override public boolean replaceProjects(ProjectKnowledge next) {
                    return super.replaceProjects(next) && !(!debitFailure && fail);
                }
            };
            data.setResearchPoints(50);
            var before = data.serializeNBT().copy();
            var plan = learn(catalog,data,"workshop").orElseThrow();
            assertTrue(ProjectTransaction.execute(plan,catalog,BANK,data,slots(),null).isEmpty());
            assertEquals(before,data.serializeNBT());
            data.fail = false;
            assertTrue(ProjectTransaction.execute(plan,catalog,BANK,data,slots(),null).isPresent());
            assertEquals(46,data.getResearchPoints());
            assertTrue(learn(catalog,data,"workshop").isEmpty());
        }
    }

    @Test void currencyAndSharedMaterialAreAllocatedTogether() throws IOException {
        var pub = group(def -> def.getAsJsonObject("cost").getAsJsonArray("ingredients").get(0)
                .getAsJsonObject().add("items", JsonParser.parseString("['minecraft:iron_nugget']")));
        var inv = slots();
        var data = player();
        var plan = learn(pub,data,GROUP).orElseThrow();
        inv.get(1).setCount(31);
        assertFalse(ProjectTransaction.canCommit(plan,pub,PHYSICAL,data,inv));
        assertTrue(ProjectTransaction.execute(plan,pub,PHYSICAL,data,inv,null).isEmpty());
        assertEquals(31,inv.get(1).getCount());
        inv.get(1).grow(1);
        assertTrue(ProjectTransaction.execute(plan,pub,PHYSICAL,data,inv,null).isPresent());
        assertTrue(inv.get(1).isEmpty());
        assertEquals(2,inv.get(0).getCount());
    }

    @Test void printingNeverTeachesUnstudiedParentsThroughConfirmations() throws IOException {
        var pub = fixture(files -> {
            edit(files,"workshop",def -> def.add("requirements",JsonParser.parseString(
                    "[[{type:node,id:'example:fundamentals'}]]")));
            edit(files,"member",def -> def.addProperty("completion","manual"));
        }, true);
        for (String target : List.of("workshop", "member")) {
            var data = player("e");
            var before = data.serializeNBT().copy();
            assertTrue(ProjectPlanner.plan(pub,data,node(target),CREATE_BLUEPRINT,RULES).isEmpty());
            assertEquals(before, data.serializeNBT());
            assertEquals(3, learn(pub,data,target).orElseThrow().grants().size());
            var ready = player("a","b","c","e");
            var plan = ProjectPlanner.plan(pub,ready,node(target),CREATE_BLUEPRINT,RULES).orElseThrow();
            assertTrue(plan.grants().isEmpty());
            assertEquals(1,plan.steps().size());
            assertEquals(target.equals("workshop") ? 4 : 0,plan.points());
        }
    }

    @Test void printingCanUseAnAlternativeWithOnlyMilestones() throws IOException {
        var pub = fixture(files -> {
            edit(files,"workshop",def -> def.addProperty("mandatory",false));
            edit(files,"advanced",def -> {
                def.addProperty("completion","manual");
                def.add("requirements",JsonParser.parseString(
                        "[[{type:node,id:'example:fundamentals'},{type:node,id:'example:workshop'}]]"));
            });
        },true);
        var plan = ProjectPlanner.plan(pub,player("d"),node("advanced"),CREATE_BLUEPRINT,RULES).orElseThrow();
        assertTrue(plan.grants().isEmpty());
        assertEquals(2,plan.steps().size());
        assertEquals(node("workshop"),plan.steps().get(0).node().identity());
    }

    @Test void fragmentSavingsNeverExpandToKnownSharesOfAFixedPrice() throws IOException {
        for (boolean fixed : List.of(true,false)) {
            var pub = group(def -> def.addProperty("shares",fixed ? "fixed" : "proportional"));
            for (int rate : List.of(5000,10000)) for (var currency : List.of(BANK,PHYSICAL)) {
                var discount = new BlueprintFragmentPolicy(BlueprintFragmentPolicy.CompletionMode.TARGETED_RESEARCH_BOOST,
                        2, 10, BlueprintFragmentDiscount.percentage(rate), 0);
                var rules = new Rules(RULES.eligible(),RULES.creativeBypass(),id -> discount);
                var data = player("a","b");
                data.applyArchivedFragmentMutation(PlayerProgressValueMutation.Request.commit("example:c",0,2));
                var plan = ProjectPlanner.plan(pub,data,node(GROUP),DIRECT_LEARN,rules).orElseThrow();
                assertEquals(!fixed,plan.steps().get(0).price().partialCredit());
                int expected = (fixed ? 30 : 10) - rate / 1000;
                assertEquals(expected,plan.points());
                var inventory = slots();
                var receipt = ProjectTransaction.execute(plan,pub,currency,data,inventory,null).orElseThrow();
                assertEquals(expected,receipt.paid());
                assertEquals(50 - expected,receipt.balance());
                assertTrue(inventory.get(0).isEmpty());
                assertTrue(data.getArchivedBlueprintFragments().isEmpty());
            }
        }
    }

    @Test void roundedZeroFixedSharePreservesTheFragments() throws IOException {
        var pub = group(def -> {
            def.addProperty("shares","fixed");
            def.getAsJsonObject("cost").addProperty("points",1);
        });
        var discount = new BlueprintFragmentPolicy(BlueprintFragmentPolicy.CompletionMode.TARGETED_RESEARCH_BOOST,
                2,10,BlueprintFragmentDiscount.percentage(10000),0);
        var data = player("a","b");
        data.applyArchivedFragmentMutation(PlayerProgressValueMutation.Request.commit("example:c",0,2));
        var plan = ProjectPlanner.plan(pub,data,node(GROUP),DIRECT_LEARN,
                new Rules(RULES.eligible(),RULES.creativeBypass(),id -> discount)).orElseThrow();
        assertEquals(1,plan.points());
        assertTrue(ProjectTransaction.execute(plan,pub,BANK,data,slots(),null).isPresent());
        assertEquals(2,data.getArchivedBlueprintFragments().get("example:c"));
    }

    @Test void chooseOnlyDisclosedPurchasesBeforeRankingRoutes() throws IOException {
        for (boolean first : List.of(true,false)) {
            var pub = fixture(files -> {
                edit(files,"navigation",def -> def.addProperty("visibility","preview"));
                String hidden = "{type:permission,id:'example:navigation'}";
                String shown = "{type:node,id:'example:fundamentals'}";
                edit(files,"advanced",def -> def.add("requirements",JsonParser.parseString(
                        "[[" + (first ? hidden + "," + shown : shown + "," + hidden) + "]]")));
            },true);
            var target = node("advanced");
            var plan = ProjectPlanner.plan(pub,player(),target,DIRECT_LEARN,RULES.disclosedTo(id -> true)).orElseThrow();
            assertEquals(node(GROUP),plan.steps().get(0).node().identity());
            assertEquals(4,plan.grants().size());
            var rules = RULES.disclosedTo(key -> !key.equals(id("b")));
            assertTrue(ProjectPlanner.plan(pub,player(),target,DIRECT_LEARN,rules).isEmpty());
            assertEquals(1,ProjectPlanner.plan(pub,player("a","b","c"),target,DIRECT_LEARN,rules)
                    .orElseThrow().steps().size());
        }
    }

    @Test void creativeNeedsBothPermissionsAndNeverDiscountsPrinting() {
        for (boolean creative : List.of(true,false)) for (boolean server : List.of(true,false))
                for (boolean profile : List.of(true,false)) {
            var bypass = ProjectPlanner.costBypass(creative,server,profile,key -> fail("Unexpected Classic policy"));
            var rules = new Rules(RULES.eligible(),bypass,RULES.fragments());
            boolean free = creative && server && profile;
            var plan = ProjectPlanner.plan(catalog,player(),node(GROUP),DIRECT_LEARN,rules).orElseThrow();
            assertEquals(free ? 0 : 30,plan.points());
            assertEquals(free,plan.materials().isEmpty());
            var print = ProjectPlanner.plan(catalog,player(),node(GROUP),CREATE_BLUEPRINT,rules).orElseThrow();
            assertEquals(30,print.points());
            assertFalse(print.materials().isEmpty());
        }
    }

    @Test void fixedSharesExcludeOutsideContributionsAndIncludePermissionRewards() throws IOException {
        var pub = fixture(files -> {
            files.remove("research_projects/navigation");
            edit(files,GROUP,def -> {
                def.addProperty("shares","fixed");
                def.getAsJsonArray("grants").get(0).getAsJsonObject().addProperty("acquisition","blueprint_only");
                def.getAsJsonArray("grants").add(JsonParser.parseString("{type:permission,id:'example:navigation'}"));
            });
        },true);
        var discount = new BlueprintFragmentPolicy(BlueprintFragmentPolicy.CompletionMode.TARGETED_RESEARCH_BOOST,
                2,10,BlueprintFragmentDiscount.percentage(10000),0);
        var data = player("a","b");
        for (var name : List.of("a","b","c")) data.applyArchivedFragmentMutation(
                PlayerProgressValueMutation.Request.commit(id(name).toString(),0,2));
        var plan = ProjectPlanner.plan(pub,data,node(GROUP),DIRECT_LEARN,
                new Rules(RULES.eligible(),RULES.creativeBypass(),id -> discount)).orElseThrow();
        assertEquals(20,plan.points());
        var before = data.serializeNBT().copy();
        var inventory = slots();
        inventory.set(0,ItemStack.EMPTY);
        assertTrue(ProjectTransaction.execute(plan,pub,PHYSICAL,data,inventory,null).isEmpty());
        assertEquals(before,data.serializeNBT());
        assertEquals(50,inventory.get(1).getCount());
        assertTrue(ProjectTransaction.execute(plan,pub,PHYSICAL,data,slots(),null).isPresent());
        assertEquals(Map.of("example:a",2,"example:b",2),data.getArchivedBlueprintFragments());
    }

    @Test void watchAllPaymentAlternativesButIgnoreUnrelatedStacks() {
        var requirement = new com.gamergaming.taczweaponblueprints.progression.ResearchIngredientPlanner.Requirement(
                List.of(ResourceLocation.tryParse("minecraft:paper"), ResourceLocation.tryParse("minecraft:book")),
                Optional.empty(), 1);
        var inv = slots();
        var resources = new ProjectOfferResources(ProjectTransaction.snapshot(inv), PHYSICAL, List.of(requirement), false);
        for (int count = 1; count <= 32; count++) {
            inv.set(10,new ItemStack(Items.DIRT,count));
            assertTrue(resources.matches(inv));
        }
        inv.set(10,new ItemStack(Items.BOOK));
        assertFalse(resources.matches(inv));
        inv.set(10,ItemStack.EMPTY);
        inv.get(0).shrink(1);
        assertFalse(resources.matches(inv));
        inv.get(0).grow(1);
        inv.get(1).shrink(1);
        assertFalse(resources.matches(inv));
        var bank = new ProjectOfferResources(ProjectTransaction.snapshot(inv), BANK, List.of(requirement), false);
        inv.get(1).shrink(1);
        assertTrue(bank.matches(inv));
    }

    @Test void theLastFreeSlotMattersForPrintingAndForARefusedPrint() {
        var inv = slots();
        var snapshot = ProjectTransaction.snapshot(inv);
        var learn = new ProjectOfferResources(snapshot, BANK, List.of(), false);
        var print = new ProjectOfferResources(snapshot, BANK, List.of(), true);
        inv.set(2,new ItemStack(Items.DIRT));
        assertTrue(print.matches(inv));
        inv.replaceAll(stack -> stack.isEmpty() ? new ItemStack(Items.DIRT) : stack);
        assertTrue(learn.matches(inv));
        assertFalse(print.matches(inv));
        var full = new ProjectOfferResources(ProjectTransaction.snapshot(inv), BANK, List.of(), true);
        inv.set(2,ItemStack.EMPTY);
        assertFalse(full.matches(inv));
    }

    @Test void outputCapacityDependsOnTheSlotsLeftAfterPayment() throws IOException {
        var buyer = player("a","b");
        var purchase = print(catalog,buyer).orElseThrow();
        var inventory = slots();
        var assessment = ProjectTransaction.assess(purchase, catalog, BANK, buyer, inventory, purchase.materials());
        assertTrue(assessment.refusal().isEmpty());
        assertFalse(assessment.needsFreeSlot());
        inventory.replaceAll(s -> s.isEmpty() ? new ItemStack(Items.STONE) : s);
        assertTrue(ProjectTransaction.canCommit(purchase, catalog, BANK, buyer, inventory));
        inventory.get(0).grow(1);
        var full = ProjectTransaction.assess(purchase, catalog, BANK, buyer, inventory, purchase.materials());
        assertTrue(full.needsFreeSlot());
        assertEquals(Optional.of(Failure.OUTPUT),full.refusal());
        inventory.set(20,ItemStack.EMPTY);
        var room = ProjectTransaction.assess(purchase, catalog, BANK, buyer, inventory, purchase.materials());
        assertTrue(room.refusal().isEmpty());
        assertTrue(room.needsFreeSlot());
    }
}
