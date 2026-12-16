package com.gamergaming.taczweaponblueprints.verification;

import static com.gamergaming.taczweaponblueprints.verification.CoreVerification.*;

import com.gamergaming.taczweaponblueprints.capabilities.*;
import com.gamergaming.taczweaponblueprints.init.*;
import com.gamergaming.taczweaponblueprints.network.NetworkHandler;
import com.gamergaming.taczweaponblueprints.progression.analyzer.AnalysisFragmentCounts;
import com.gamergaming.taczweaponblueprints.resource.BlueprintDataManager;
import com.gamergaming.taczweaponblueprints.resource.research.BlueprintResearchDataManager;
import com.gamergaming.taczweaponblueprints.villager.OwnedOfferSerialization;
import com.gamergaming.taczweaponblueprints.villager.stock.StockCatalog;
import com.gamergaming.taczweaponblueprints.villager.stock.StockPublicationCoordinator;
import com.gamergaming.taczweaponblueprints.villager.stock.StockReloadBarrier.Outcome;
import com.gamergaming.taczweaponblueprints.resource.research.ResearchProfileStatus;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.CompletableFuture;
import net.minecraft.core.Direction;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import com.gamergaming.taczweaponblueprints.menu.ResearchBenchMenu;
import com.gamergaming.taczweaponblueprints.menu.ResearchBenchResearchAction;
import com.gamergaming.taczweaponblueprints.progression.ResearchCostMode;
import com.gamergaming.taczweaponblueprints.progression.TreeResearchResultMode;
import net.minecraft.nbt.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.PacketDistributor;

/** Two real connections, native death/respawn, reload failure/recovery, and a second JVM. */
final class LifecycleVerification {
    static final String MAIN = "WRBCoreQA", PEER = "WRBPeerQA";
    static final Path SAVE = Path.of("lifecycle-expected.snbt");
    static final Map<String, CompoundTag> expected = new HashMap<>();
    static final Set<String> pending = new HashSet<>();
    static ServerPlayer peer, original;
    static List<net.minecraft.world.item.ItemStack> peerInventory;
    static CompletableFuture<Void> reload;
    static Path pack, invalid;
    static final ResourceLocation RETRY_PROFILE = ResourceLocation.parse("wrb_core_verification:retry");
    static final ResourceLocation ADDED = ResourceLocation.parse("wrbrefresh:helmet");
    static long previousRevision;
    static Villager merchant;

    static boolean enabled() { return Boolean.getBoolean("wrb.verifyLifecycle") || Boolean.getBoolean("wrb.verifyRestart"); }
    static String suite() { return Boolean.getBoolean("wrb.verifyRestart") ? "restart" : "lifecycle"; }
    static IPlayerRecipeData data(ServerPlayer p) { return ModAttachments.recipeData(p).orElseThrow(); }
    static void started() {
        // Publish the fixture configuration before login reconciliation captures it.
        // Mutating the backing value alone leaves the immutable award policy intact.
        ModConfigs.BLUEPRINT.enableResearchPointAwards = new me.fzzyhmstrs.fzzy_config.validation.misc.ValidatedCondition<>(
                new me.fzzyhmstrs.fzzy_config.validation.misc.ValidatedBoolean(false), () -> false);
        ModConfigs.BLUEPRINT.researchCostMode.validateAndSet(ResearchCostMode.POINTS_ONLY);
        ModConfigs.BLUEPRINT.onUpdateServer(new me.fzzyhmstrs.fzzy_config.event.api.ServerUpdateContext(server, null));
        require(!ModConfigs.BLUEPRINT.awardSnapshot().awardsEnabled(), "fixture disables unrelated automatic payouts before login");
        deadline = 12000;
    }
    static void tick() {
        deadline = 12000;
        player = server.getPlayerList().getPlayerByName(MAIN);
        peer = server.getPlayerList().getPlayerByName(PEER);
        if (player == null || peer == null) return;
        try {
            if ((stage == 204 || stage == 230) && (ticks - portalStart) % 40 == 0) {
                // The client can still report its old position after respawn.
                // Keep both players inside the frame until vanilla handles the transition.
                for (var p : List.of(player, peer)) {
                    if (p.level().dimension() == (stage == 204 ? Level.NETHER : Level.OVERWORLD)) continue;
                    var pos = new BlockPos(p == player ? 8 : 24, 95, 8);
                    LOG.info("Waiting for portal {} {} {} {} {}", stage, p.getScoreboardName(),
                            p.position(), p.level().getBlockState(pos), p.getPortalCooldown());
                    if (!p.blockPosition().equals(pos)) {
                        p.setDeltaMovement(Vec3.ZERO);
                        p.connection.teleport(pos.getX() + .5, pos.getY(), pos.getZ() + .5, 0, 0);
                    }
                }
                if (ticks - portalStart > 600) throw new IllegalStateException("Portal timeout " + stage);
            }
            if (stage == 0) {
                blueprint = BlueprintDataManager.SERVER.getBlueprintData(TARGET.toString());
                require(blueprint != null, "lifecycle catalog contains target");
                if (suite().equals("restart")) {
                    restoreExpected();
                    unchanged("new server process reloads every progression field");
                    openBoth(221);
                    return;
                }
                server.overworld().getGameRules().getRule(GameRules.RULE_KEEPINVENTORY).set(true, server);
                for (var p : List.of(player, peer)) {
                    p.setGameMode(GameType.SURVIVAL);
                    p.setHealth(20); p.setInvulnerable(true);
                    p.teleportTo(server.overworld(), p == player ? .5 : 2.5, 81, 2.5, Set.of(), 0, 0);
                    p.setNoGravity(true); p.getInventory().clearContent();
                    var d = data(p); d.deserializeNBT(new CompoundTag());
                    if (p == player) {
                        d.addRecipe(blueprint.getRecipeId().toString());
                        d.addRecipe("wrb_missing:unresolved");
                        require(BlueprintDataManager.SERVER.migrateLegacyUnlocks(d) == 1
                                && d.hasBlueprint(TARGET.toString())
                                && d.pendingLegacyRecipes().equals(Set.of("wrb_missing:unresolved")),
                                "resolve one legacy alias and preserve a missing pack before the lifecycle baseline");
                    }
                    d.discoverBlueprint("tacz:glock_17");
                    d.setResearchPoints(p == player ? 137 : 41);
                    require(d.replaceSupplementalProgression(Map.of(TARGET.toString(), p == player ? 3 : 7),
                            Map.of("wrb_core_verification:criterion", p == player ? 2 : 5),
                            Map.of(TARGET.toString(), new AnalysisFragmentCounts(1, 2, 3, p == player ? 4 : 6))), "seed independent supplemental progress " + p.getScoreboardName());
                    require(d.applyResearchPointTransaction(0, 10000, ResearchPointAwardLedger.Mutation.claim(
                            ResearchPointAwardLedger.ClaimKey.once(ResourceLocation.parse("wrb_core_verification:retained_claim")))), "seed award claim " + p.getScoreboardName());
                    for (var input : blueprint.getRecipe().getInputs()) p.getInventory().add(input.getIngredient().getItems()[0].copyWithCount(input.getCount()));
                    expected.put(p.getScoreboardName(), d.serializeNBT());
                }
                require(data(player) != data(peer), "connected players have independent attachments");
                outputs().forEach(net.minecraft.world.entity.item.ItemEntity::discard);
                peerInventory = peer.getInventory().items.stream().map(net.minecraft.world.item.ItemStack::copy).toList();
                server.getPlayerList().op(player.getGameProfile());
                server.getPlayerList().deop(peer.getGameProfile());
                selectPurchase(FeatureVerification.PATH_TARGET, 200);
            } else if (stage == 200) {
                confirmPurchase(FeatureVerification.PATH_TARGET);
                openBoth(201);
            } else if (stage == 201 && pending.isEmpty()) {
                require(same(peerInventory, peer.getInventory().items) && outputs().isEmpty(), "unlearned peer's forged native craft is rejected without consumption");
                unchanged("one player's request cannot mutate another player's knowledge");
                craftAndRefill("before travel");
                player.closeContainer(); peer.closeContainer(); original = player;
                player.setRespawnPosition(Level.OVERWORLD, BENCH.south(2).above(), 0, true, false);
                stage = 203; pending.add(MAIN); player.kill();
                PacketDistributor.sendToPlayer(player, new Probe(203)); delay = 20;
            } else if (stage == 203 && pending.isEmpty()) {
                require(player != original && player.isAlive(), "native respawn replaces the actual server player");
                require(data(player) != data(original), "respawn attachment does not share mutable state with dead player");
                unchanged("death and native respawn retain all progression fields");
                enterPortals(204);
            } else if (stage == 204 && bothIn(Level.NETHER)) {
                probeBoth(205);
            } else if (stage == 205 && pending.isEmpty()) {
                unchanged("simultaneous Nether entry retains progression");
                FeatureVerification.changeResearch(false, TreeResearchResultMode.DIRECT_LEARN);
                enterPortals(230);
            } else if (stage == 230 && bothIn(Level.OVERWORLD)) {
                probeBoth(231);
            } else if (stage == 231 && pending.isEmpty()) {
                unchanged("return through Nether portals after a settings change");
                enterEndPortal(232);
            } else if (stage == 232 && player.level().dimension() == Level.END) {
                sendMain(233);
            } else if (stage == 233 && pending.isEmpty()) {
                unchanged("End entry retains progression");
                original = player;
                enterEndPortal(234);
            } else if (stage == 234 && player != original && bothIn(Level.OVERWORLD)) {
                probeBoth(235);
            } else if (stage == 235 && pending.isEmpty()) {
                unchanged("End return retains progression after player replacement");
                for (var p : List.of(player, peer)) {
                    p.setNoGravity(true);
                    p.teleportTo(server.overworld(), p == player ? .5 : 2.5, 81, 2.5, Set.of(), 0, 0);
                }
                pack = server.getWorldPath(LevelResource.DATAPACK_DIR).resolve("wrb-lifecycle");
                Files.createDirectories(pack);
                Files.writeString(pack.resolve("pack.mcmeta"), "{\"pack\":{\"pack_format\":48,\"description\":\"Disposable lifecycle fixture\"}}");
                server.getPackRepository().reload();
                var selected = new ArrayList<>(server.getPackRepository().getSelectedIds());
                if (!selected.contains("file/wrb-lifecycle")) selected.add("file/wrb-lifecycle");
                previousRevision = BlueprintResearchDataManager.INSTANCE.revision();
                reload = server.reloadResources(selected); stage = 206;
            } else if (stage == 206 && reload.isDone()) {
                reload.join(); require(BlueprintResearchDataManager.INSTANCE.revision() > previousRevision, "successful resource reload publishes fresh research");
                require(StockCatalog.current().coherent(), "villager catalog coherent after successful reload");
                unchanged("successful reload preserves both players' progression"); openBoth(207);
            } else if (stage == 207 && pending.isEmpty()) {
                require(same(peerInventory, peer.getInventory().items) && outputs().isEmpty(),
                        "unlearned player still cannot craft after portal travel and reload");
                craftAndRefill("after travel and reload");
                selectPurchase(ResourceLocation.parse("tacz:m4a1"), 237);
            } else if (stage == 237) {
                confirmPurchase(ResourceLocation.parse("tacz:m4a1"));
                FeatureVerification.changeResearch(true, TreeResearchResultMode.DIRECT_LEARN);
                openBoth(236);
            } else if (stage == 236 && pending.isEmpty()) {
                unchanged("restoring earlier research preserves both purchases");
                invalid = pack.resolve("data/wrb_core_verification/taczweaponblueprints/research_profiles/invalid.json");
                Files.createDirectories(invalid.getParent()); Files.writeString(invalid, "{\"format\":-1}");
                reload = server.reloadResources(server.getPackRepository().getSelectedIds()); stage = 208;
            } else if (stage == 208 && reload.isDone()) {
                require(reload.isCompletedExceptionally(), "invalid research definition rejects the native resource reload");
                var retained = ResearchProfileStatus.capture();
                require(retained.reload() == Outcome.RETAINED && retained.loaded() && retained.canServe()
                        && retained.tree().isPresent(), "failed reload reports the previously served tree");
                unchanged("failed reload preserves both players' progression");
                require(StockCatalog.current().coherent(), "failed reload restores coherent villager stock publication");
                openBoth(209);
            } else if (stage == 209 && pending.isEmpty()) {
                checkEquipment();
                Files.delete(invalid); reload = server.reloadResources(server.getPackRepository().getSelectedIds()); stage = 210;
            } else if (stage == 210 && reload.isDone()) {
                reload.join();
                var recovered = ResearchProfileStatus.capture();
                require(recovered.reload() == Outcome.CURRENT && recovered.canServe()
                        && BlueprintResearchDataManager.INSTANCE.snapshot().sources().trees().containsKey(recovered.tree().orElseThrow()),
                        "successful retry clears the reload warning and reports the loaded tree source");
                unchanged("corrected datapack recovers without progression loss"); openBoth(211);
            } else if (stage == 211 && pending.isEmpty()) {
                require(server.getRecipeManager().byKey(ADDED).isEmpty(), "new equipment namespace absent before reload");
                var added = pack.resolve("data/wrbrefresh/recipe/helmet.json");
                Files.createDirectories(added.getParent());
                try (var source = server.getResourceManager().open(ResourceLocation.parse("wrbfixture:recipe/helmet.json"))) {
                    Files.copy(source, added);
                }
                reload = server.reloadResources(server.getPackRepository().getSelectedIds()); stage = 212;
            } else if (stage == 212 && reload.isDone()) {
                reload.join();
                require(server.getRecipeManager().byKey(ADDED).isPresent(), "new equipment recipe loaded");
                // Do not reopen or manually resync. The ordinary reload must refresh both open menus.
                stage = 213; pending.addAll(List.of(MAIN, PEER)); delay = 20;
                for (var p : List.of(player, peer)) PacketDistributor.sendToPlayer(p, new Probe(stage));
            } else if (stage == 213 && pending.isEmpty()) {
                unchanged("new equipment namespace preserves both players' progression");
                var filter = pack.resolve("data/taczweaponblueprints/recipe_filters/workbench_all.json");
                Files.createDirectories(filter.getParent());
                Files.writeString(filter, """
                        {"whitelist":["^.*$"],"blacklist":["^%s$","^wrbfixture:helmet$"]}
                        """.formatted(blueprint.getRecipeId()));
                reload = server.reloadResources(server.getPackRepository().getSelectedIds()); stage = 214;
            } else if (stage == 214 && reload.isDone()) {
                reload.join();
                var access = com.gamergaming.taczweaponblueprints.progression.CraftingEligibilityService.snapshot(player, menu());
                var id = blueprint.getRecipeId();
                require(access.allowedRecipeIds().contains(ADDED.toString())
                        && !access.allowedRecipeIds().contains(EQUIPMENT.toString())
                        && !access.allowedRecipeIds().contains(id.toString()),
                        "a stricter live station filter removes both managed and ordinary permissions");
                var before = inventory();
                menu().doCraft(id, player);
                require(same(before, inventory()) && outputs().isEmpty(), "stale menu cannot spend or craft a filtered recipe");
                Files.delete(pack.resolve("data/taczweaponblueprints/recipe_filters/workbench_all.json"));
                forceFailedRecovery();
                addRetryProfile();
                reload = server.reloadResources(server.getPackRepository().getSelectedIds()); stage = 215;
            } else if (stage == 215 && reload.isDone()) {
                reload.join();
                var status = ResearchProfileStatus.capture();
                require(status.reload() == Outcome.CURRENT && status.canServe()
                        && BlueprintResearchDataManager.INSTANCE.snapshot().profiles().containsKey(RETRY_PROFILE),
                        "independent reload publishes new profile after failed restoration");
                stage = 216;
            } else if (stage == 216) {
                require(!StockPublicationCoordinator.pending() && StockCatalog.current().coherent(),
                        "fresh commit resumes trading after tick settlement");
                open(false);
                craftAndRefill("after a failed recovery and successful reload");
                unchanged("temporary filter changes preserve both players' progression");
                saveExpected(); complete();
            } else if (stage == 221 && pending.isEmpty()) {
                unchanged("restarted clients retain independent server-authoritative access"); complete();
            }
        } catch (Throwable error) { fail(error); if (peer != null) PacketDistributor.sendToPlayer(peer, new Probe(-1)); }
    }

    static void forceFailedRecovery() throws ReflectiveOperationException {
        // Test a failed restoration separately from ordinary retained-data recovery.
        // Restore the old snapshot reference so an erroneous second rollback would
        // succeed and silently discard the new profile.
        var committed = StockPublicationCoordinator.class.getDeclaredField("committed");
        committed.setAccessible(true);
        var previous = Objects.requireNonNull(committed.get(null));
        try {
            committed.set(null, null);
            StockPublicationCoordinator.finished(server, StockPublicationCoordinator.beginReload(),
                    new IllegalStateException("Verification fixture with no recovery snapshot"));
        } finally {
            committed.set(null, previous);
        }
        require(StockPublicationCoordinator.pending() && ResearchProfileStatus.capture().reload() == Outcome.FAILED,
                "failed restoration suspends access until another reload succeeds");
    }

    static void addRetryProfile() throws java.io.IOException {
        var resources = server.getResourceManager();
        require(!BlueprintResearchDataManager.INSTANCE.snapshot().profiles().containsKey(RETRY_PROFILE),
                "retry profile absent from previous snapshot");
        try (var source = resources.open(ResourceLocation.parse(
                "taczweaponblueprints:taczweaponblueprints/research_profiles/duplicate_recovery.json"))) {
            Files.copy(source, invalid.resolveSibling("retry.json"));
        }
        // The bundled automatic tree relies on rules scoped to its profile ID.
        var rules = resources.listResources("taczweaponblueprints/research_rules",
                id -> id.getNamespace().equals("taczweaponblueprints") && id.getPath().endsWith(".json"));
        var namespace = pack.resolve("data").resolve(RETRY_PROFILE.getNamespace());
        for (var entry : rules.entrySet()) {
            var file = namespace.resolve(entry.getKey().getPath());
            Files.createDirectories(file.getParent());
            try (var input = entry.getValue().open()) {
                String json = new String(input.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8);
                Files.writeString(file, json.replace("taczweaponblueprints:duplicate_recovery", RETRY_PROFILE.toString()));
            }
        }
    }

    // Wait for the game's portal handling and the next natural client sync.
    // Opening a menu or forcing a full resync here could conceal missing progression.
    static int portalStart;
    static void enterPortals(int next) {
        portalStart = ticks;
        for (var p : List.of(player, peer)) {
            var level = p.serverLevel();
            var pos = new BlockPos(p == player ? 8 : 24, 95, 8);
            for (int x = -1; x <= 2; x++) for (int y = -1; y <= 3; y++) {
                if (x == -1 || x == 2 || y == -1 || y == 3) {
                    level.setBlock(pos.offset(x, y, 0), Blocks.OBSIDIAN.defaultBlockState(), Block.UPDATE_CLIENTS);
                }
            }
            // Match the vanilla portal builder. Partial portal shapes disappear during neighbor updates.
            for (int x = 0; x < 2; x++) for (int y = 0; y < 3; y++) {
                level.setBlock(pos.offset(x, y, 0), Blocks.NETHER_PORTAL.defaultBlockState(),
                        Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
            }
            require(level.getBlockState(pos).is(Blocks.NETHER_PORTAL), "Nether portal placed for " + p.getScoreboardName());
            p.setNoGravity(true);
            p.setInvulnerable(true);
            p.setPortalCooldown(0);
            p.setDeltaMovement(Vec3.ZERO);
            p.fallDistance = 0;
            p.connection.teleport(pos.getX() + .5, pos.getY(), pos.getZ() + .5, 0, 0);
        }
        stage = next;
    }

    static void enterEndPortal(int next) {
        var pos = new BlockPos(40, 95, 40);
        var level = player.serverLevel();
        level.setBlock(pos, Blocks.END_PORTAL.defaultBlockState(), 2);
        player.setPortalCooldown(0);
        player.teleportTo(level, pos.getX() + .5, pos.getY(), pos.getZ() + .5, Set.of(), 0, 0);
        stage = next;
    }

    static boolean bothIn(net.minecraft.resources.ResourceKey<Level> dimension) {
        return player.level().dimension() == dimension && peer.level().dimension() == dimension;
    }

    static void probeBoth(int next) {
        stage = next;
        pending.addAll(List.of(MAIN, PEER));
        for (var p : List.of(player, peer)) PacketDistributor.sendToPlayer(p, new Probe(next));
        delay = 20;
    }

    static void craftAndRefill(String label) {
        menu().doCraft(blueprint.getRecipeId(), player);
        checkCraft(label);
        outputs().forEach(net.minecraft.world.entity.item.ItemEntity::discard);
        player.getInventory().clearContent();
        fillIngredients();
    }

    static List<net.minecraft.world.item.ItemStack> saved;
    static void selectPurchase(ResourceLocation id, int next) {
        saved = inventory();
        player.getInventory().clearContent();
        for (int i = 0; i < 30; i++) player.getInventory().setItem(i, new net.minecraft.world.item.ItemStack(ModItems.SCRAP.get(), 64));
        data(player).discoverBlueprint(id.toString());
        player.teleportTo(server.overworld(), .5, 85, 2.5, Set.of(), 0, 0);
        FeatureVerification.placeResearch();
        var bench = (ResearchBenchMenu) player.containerMenu;
        bench.handleAction(player, ResearchBenchResearchAction.SELECT, Optional.of(id));
        stage = next;
        delay = 12;
    }

    static void confirmPurchase(ResourceLocation id) {
        var bench = (ResearchBenchMenu) player.containerMenu;
        var quote = bench.preview();
        require(quote.researchable() && quote.pointCost() > 0, "paid lifecycle quote " + id + ": " + quote);
        var result = bench.handleAction(player, ResearchBenchResearchAction.RESEARCH, Optional.of(id), quote.routeFingerprint());
        require(result.orElseThrow().successful() && data(player).hasBlueprint(id.toString())
                && player.getInventory().countItem(ModItems.SCRAP.get()) == 1920 - quote.pointCost()
                && !data(peer).hasBlueprint(id.toString()), "independent paid lifecycle purchase " + id + " " + result + " balance " + player.getInventory().countItem(ModItems.SCRAP.get()));
        expected.put(MAIN, data(player).serializeNBT());
        player.closeContainer();
        for (int i = 0; i < saved.size(); i++) player.getInventory().setItem(i, saved.get(i));
        player.teleportTo(server.overworld(), .5, 81, 2.5, Set.of(), 0, 0);
        player.inventoryMenu.broadcastFullState();
    }

    static void unchanged(String label) {
        for (var p : List.of(player, peer)) {
            var before = expected.get(p.getScoreboardName()); var after = data(p).serializeNBT();
            if (!before.equals(after)) LOG.error("Lifecycle data mismatch for {}: expected={}, actual={}", p.getScoreboardName(), before, after);
            require(before.equals(after), label + ": " + p.getScoreboardName());
        }
    }
    static void openBoth(int next) {
        open(false);
        peer.closeContainer();
        server.overworld().getBlockState(BENCH).useWithoutItem(server.overworld(), peer, new BlockHitResult(Vec3.atCenterOf(BENCH), Direction.UP, BENCH, false));
        require(peer.containerMenu instanceof com.tacz.guns.inventory.GunSmithTableMenu, "peer opens its own native workbench menu");
        stage = next; pending.clear(); pending.addAll(List.of(MAIN, PEER)); delay = 20;
        for (var p : List.of(player, peer)) { NetworkHandler.syncAllPlayerData(p); PacketDistributor.sendToPlayer(p, new Probe(next)); }
    }
    static void sendMain(int next) { stage = next; pending.clear(); pending.add(MAIN); delay = 20; PacketDistributor.sendToPlayer(player, new Probe(next)); }
    static void acknowledge(ServerPlayer sender, int value) {
        if (!Set.of(MAIN, PEER).contains(sender.getScoreboardName())) return;
        try {
            require(value == stage && pending.remove(sender.getScoreboardName()), "identity-bound client acknowledgment " + sender.getScoreboardName() + "/" + value);
        } catch (Throwable error) { fail(error); if (peer != null) PacketDistributor.sendToPlayer(peer, new Probe(-1)); }
    }
    static void saveExpected() throws Exception {
        var root = new CompoundTag(); root.putString("Artifact", RuntimeIdentity.verify());
        player.getInventory().add(com.gamergaming.taczweaponblueprints.item.BlueprintItem.createBlueprint(
                TARGET.toString(), com.gamergaming.taczweaponblueprints.item.BlueprintProvenance.traded()));
        var gun = FeatureVerification.gun(TARGET, true);
        require(com.gamergaming.taczweaponblueprints.item.PhysicalWeaponProvenance.stampCrafted(gun, blueprint.getRecipeId()), "seed component-backed gun provenance for restart");
        player.getInventory().add(gun);
        for (var p : List.of(player, peer)) {
            p.closeContainer(); root.put(p.getScoreboardName(), data(p).serializeNBT());
            root.put(p.getScoreboardName() + "Inventory", p.getInventory().save(new ListTag()));
        }
        merchant = new Villager(EntityType.VILLAGER, server.overworld()); merchant.moveTo(4.5, 81, 2.5, 0, 0);
        merchant.setNoAi(true); merchant.setNoGravity(true); merchant.setInvulnerable(true);
        merchant.setVillagerData(merchant.getVillagerData().setProfession(ModVillagers.GUNSMITH.get()));
        server.overworld().addFreshEntity(merchant);
        var offer = merchant.getOffers().stream().filter(o -> o.getResult().getItem() instanceof com.tacz.guns.api.item.IAmmo).findFirst().orElseThrow();
        offer.increaseUses(); offer.increaseUses();
        root.putUUID("Merchant", merchant.getUUID());
        root.put("Offer", OwnedOfferSerialization.save(offer, player.registryAccess()));
        Files.writeString(SAVE, root.toString());
        server.getPlayerList().saveAll(); server.saveEverything(false, true, true);
        require(Files.isRegularFile(SAVE), "progress, inventories, and used villager offer saved for separate-process restart");
    }
    static void restoreExpected() throws Exception {
        var root = TagParser.parseTag(Files.readString(SAVE));
        require(root.getString("Artifact").equals(RuntimeIdentity.verify()), "restart snapshot belongs to the current artifact");
        for (var p : List.of(player, peer)) {
            expected.put(p.getScoreboardName(), root.getCompound(p.getScoreboardName()));
            var before = root.getList(p.getScoreboardName() + "Inventory", Tag.TAG_COMPOUND);
            var after = p.getInventory().save(new ListTag());
            if (!before.equals(after)) LOG.error("Restart inventory mismatch for {}: expected={}, actual={}", p.getScoreboardName(), before, after);
            require(before.equals(after), "player inventory survives process restart: " + p.getScoreboardName());
        }
        server.overworld().getChunkAt(BENCH);
        merchant = (Villager) server.overworld().getEntity(root.getUUID("Merchant"));
        require(merchant != null && merchant.getVillagerData().getProfession() == ModVillagers.GUNSMITH.get(), "gunsmith entity and profession survive process restart");
        var expectedOffer = OwnedOfferSerialization.read(root.getCompound("Offer"), player.registryAccess());
        require(merchant.getOffers().stream().anyMatch(o -> o.getUses() == expectedOffer.getUses()
                && net.minecraft.world.item.ItemStack.matches(o.getResult(), expectedOffer.getResult())
                && Objects.equals(((com.gamergaming.taczweaponblueprints.villager.OwnedVillagerOffer)o).taczweaponblueprints$binding(),
                        ((com.gamergaming.taczweaponblueprints.villager.OwnedVillagerOffer)expectedOffer).taczweaponblueprints$binding())), "used villager stock identity and output components survive process restart");
        require(server.overworld().getBlockState(BENCH).is(ModBlocks.WORKBENCH_LVL3.get()), "tiered workstation persists in the saved world");
    }
    static void complete() { PacketDistributor.sendToPlayer(peer, new Probe(99)); pass(); }
}
