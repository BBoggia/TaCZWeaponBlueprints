package com.gamergaming.taczweaponblueprints.progression.project;

import static com.gamergaming.taczweaponblueprints.progression.TreeResearchResultMode.DIRECT_LEARN;
import static com.gamergaming.taczweaponblueprints.resource.research.ResearchBenchFixtures.*;
import static org.junit.jupiter.api.Assertions.*;

import com.gamergaming.taczweaponblueprints.capabilities.BlueprintLearningMutation;
import com.gamergaming.taczweaponblueprints.capabilities.PlayerRecipeData;
import com.gamergaming.taczweaponblueprints.progression.currency.ResearchCurrencyPolicy;
import com.gamergaming.taczweaponblueprints.progression.fragment.BlueprintFragmentPolicy;
import com.gamergaming.taczweaponblueprints.research.catalog.NodeRequirement;
import com.gamergaming.taczweaponblueprints.research.catalog.ResearchCatalogPublication;
import com.gamergaming.taczweaponblueprints.research.catalog.ResearchNodeDefinition;
import com.gamergaming.taczweaponblueprints.research.catalog.UnlockKey;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Optional;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** Contract for the data behind the bench. Exercise the actual screen separately on installed builds. */
class ResearchBenchBaselineTest {
    private static final ProjectPlanner.Rules VISIBLE = new ProjectPlanner.Rules(
            (node, rewards) -> true, node -> false, key -> BlueprintFragmentPolicy.DISABLED);
    private static ResearchCatalogPublication mixedTree;

    @BeforeAll static void setUp() throws IOException {
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
        mixedTree = mixed(true);
    }

    private static PlayerRecipeData funded() {
        var data = new PlayerRecipeData();
        data.setResearchPoints(50);
        return data;
    }

    private static Optional<ProjectPlanner.Plan> offer(ResearchCatalogPublication publication,
            PlayerRecipeData data, String target) {
        return ProjectPlanner.plan(publication, data, node(target), DIRECT_LEARN, VISIBLE);
    }

    @Test void classicKeepsSixIndependentOwners() throws IOException {
        var tree = classic().active().orElseThrow();
        assertEquals(6, tree.nodes().size());
        assertEquals(6, tree.owners().size());
        for (var value : tree.nodes().values()) {
            assertTrue(value.classic().isPresent());
            assertEquals(value.identity(), tree.owners().get(UnlockKey.blueprint(value.identity().id())));
            assertEquals(8, value.cost().points());
        }
    }

    @Test void projectOnlyHasTwoActionsAndSixDistinctRewards() throws IOException {
        var publication = projectsOnly();
        var tree = publication.active().orElseThrow();
        assertEquals(2, tree.nodes().size());
        assertEquals(6, tree.owners().size());
        assertTrue(tree.nodes().values().stream().allMatch(n ->
                n.definition().orElseThrow().kind() == ResearchNodeDefinition.Kind.PROJECT));
        var plan = offer(publication, funded(), "tools").orElseThrow();
        assertEquals(List.of(node("fundamentals"), node("tools")),
                plan.steps().stream().map(step -> step.node().identity()).toList());
        assertEquals(42, plan.points());
        assertEquals(6, plan.grants().size());
        assertEquals(2, plan.materials().get(0).count());
    }

    @Test void individualChildQuotesItsVisibleOwnerAndChargesOnce() {
        var graph = mixedTree.active().orElseThrow();
        var target = graph.nodes().get(node("classic"));
        assertTrue(target.classic().isPresent());
        assertEquals(List.of(List.of(new NodeRequirement(NodeRequirement.Type.BLUEPRINT, id("b")))),
                target.requirements());
        var player = funded();
        var plan = offer(mixedTree, player, "classic").orElseThrow();
        assertEquals(List.of(node("fundamentals"), node("classic")),
                plan.steps().stream().map(step -> step.node().identity()).toList());
        assertEquals(38, plan.points());
        assertEquals(4, plan.grants().size());
        var slots = new ArrayList<>(Collections.nCopies(36, ItemStack.EMPTY));
        var currency = ResearchCurrencyPolicy.banked(100, 1);
        var before = player.serializeNBT().copy();
        assertTrue(ProjectTransaction.execute(plan, mixedTree, currency, player, slots, null).isEmpty());
        assertEquals(before, player.serializeNBT());
        slots.set(0, new ItemStack(Items.PAPER, 2));
        var result = ProjectTransaction.execute(plan, mixedTree, currency, player, slots, null).orElseThrow();
        assertEquals(38, result.paid());
        assertEquals(12, result.balance());
        assertEquals(plan.grants(), result.grants());
        assertTrue(slots.get(0).isEmpty());
        assertTrue(offer(mixedTree, player, "classic").isEmpty());
    }

    @Test void independentlyLearnedMemberSatisfiesChildWithoutCompletingProject() {
        var player = funded();
        assertTrue(player.applyBlueprintLearning(BlueprintLearningMutation.Request.commit(
                "example:b", "example:recipe/b")).committed());
        var progress = new ProjectProgress(mixedTree, player);
        assertFalse(progress.knows(UnlockKey.permission(id("b"))));
        assertEquals(ProjectProgress.Status.PARTIAL,
                progress.state(mixedTree.active().orElseThrow().nodes().get(node("fundamentals"))).status());
        assertEquals(20, offer(mixedTree, player, "fundamentals").orElseThrow().points());
        var plan = offer(mixedTree, player, "classic").orElseThrow();
        assertEquals(8, plan.points());
        assertEquals(List.of(UnlockKey.blueprint(id("classic"))), plan.grants());
    }

    @Test void hidingOneMemberLeavesOnlyTheDisclosedAlternative() {
        var graph = mixedTree.active().orElseThrow();
        assertEquals(node("fundamentals"), graph.owners().get(UnlockKey.blueprint(id("b"))));
        assertEquals(node("navigation"), graph.owners().get(UnlockKey.permission(id("b"))));
        var hidden = VISIBLE.disclosedTo(key -> !key.equals(id("a")));
        assertTrue(ProjectPlanner.plan(mixedTree, funded(), node("classic"), DIRECT_LEARN, hidden).isEmpty());
        var plan = ProjectPlanner.plan(mixedTree, funded(), node("member"), DIRECT_LEARN, hidden).orElseThrow();
        assertEquals(15, plan.points());
        assertEquals(List.of(UnlockKey.permission(id("b")), UnlockKey.blueprint(id("e"))), plan.grants());
    }

    @Test void mandatoryGateRemainsWhenEarlierResearchIsOptional() throws IOException {
        for (var publication : List.of(mixedTree, mixed(false))) {
            assertTrue(offer(publication, funded(), "advanced").isEmpty());
            assertEquals(4, offer(publication, funded(), "workshop").orElseThrow().points());
        }
    }

    @Test void largeAuthoredMapHasOneSharedRootAndTwelveBranches() throws IOException {
        var publication = large();
        var graph = publication.active().orElseThrow();
        assertEquals(384, graph.nodes().size());
        assertEquals(12, graph.nodes().values().stream()
                .map(n -> n.definition().orElseThrow().placement().branch()).distinct().count());
        assertEquals(1, graph.nodes().values().stream().filter(n -> n.requirements().isEmpty()).count());
        var route = offer(publication, funded(), "branch_11_31").orElseThrow();
        assertEquals(33, route.points());
        assertEquals(node("branch_0_0"), route.steps().get(0).node().identity());
        assertEquals(33, route.grants().size());
    }
}
