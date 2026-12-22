package com.gamergaming.taczweaponblueprints.resource.research;

import static com.gamergaming.taczweaponblueprints.resource.research.BlueprintAnalyzerPolicy.enumCodec;
import static com.gamergaming.taczweaponblueprints.resource.research.ResearchDataPolicy.BOOL;
import static com.gamergaming.taczweaponblueprints.resource.research.ResearchDataPolicy.ID;
import static com.gamergaming.taczweaponblueprints.resource.research.ResearchDataPolicy.defaulted;
import static com.gamergaming.taczweaponblueprints.resource.research.ResearchDataPolicy.optional;

import java.util.List;

import com.gamergaming.taczweaponblueprints.progression.analyzer.AnalyzerOutcomeTable;
import com.gamergaming.taczweaponblueprints.research.catalog.*;
import com.gamergaming.taczweaponblueprints.research.catalog.ResearchNodeDefinition.*;
import com.gamergaming.taczweaponblueprints.research.tree.ResearchTechTreeContract.Domain;
import com.gamergaming.taczweaponblueprints.resource.loot.StrictRecordCodec;
import com.mojang.datafixers.util.Pair;
import com.mojang.serialization.*;
import com.mojang.serialization.codecs.RecordCodecBuilder;

/** Version 1 is independent of legacy profile, rule and Designer format versions. */
public final class ResearchDefinitionCodecs {
    private ResearchDefinitionCodecs() {}

    private static final Codec<Integer> VERSION = AnalyzerOutcomeTable.integer(1, 1);
    private static final Codec<Display> DISPLAY = StrictRecordCodec.wrap("research display",
            RecordCodecBuilder.create(i -> i.group(
                    Codec.STRING.fieldOf("name").forGetter(Display::name),
                    ID.fieldOf("icon").forGetter(Display::icon),
                    defaulted("description", Codec.STRING, "").forGetter(Display::description)
            ).apply(i, Display::new)), "name", "icon", "description");

    private static final Codec<Placement> PLACEMENT = StrictRecordCodec.wrap("research placement",
            RecordCodecBuilder.create(i -> i.group(
                    enumCodec(Domain.class).fieldOf("category").forGetter(Placement::category),
                    ID.fieldOf("branch").forGetter(Placement::branch),
                    AnalyzerOutcomeTable.integer(0, 1_000_000).fieldOf("rank").forGetter(Placement::rank)
            ).apply(i, Placement::new)), "category", "branch", "rank");

    private static final Codec<Grant> GRANT = StrictRecordCodec.wrap("research grant",
            RecordCodecBuilder.<Grant>create(i -> i.group(
                    enumCodec(UnlockKey.Type.class).fieldOf("type").forGetter(g -> g.key().type()),
                    ID.fieldOf("id").forGetter(g -> g.key().id()),
                    defaulted("weight", AnalyzerOutcomeTable.integer(1, 1_000_000), 1).forGetter(Grant::weight),
                    optional("acquisition", enumCodec(Acquisition.class)).forGetter(Grant::acquisition)
            ).apply(i, (type, id, weight, mode) -> new Grant(new UnlockKey(type, id), weight, mode))),
            "type", "id", "weight", "acquisition");

    private static final Codec<ProjectOptions> OPTIONS = StrictRecordCodec.wrap("project options",
            RecordCodecBuilder.create(i -> i.group(
                    defaulted("revision", AnalyzerOutcomeTable.integer(1, Integer.MAX_VALUE), 1).forGetter(ProjectOptions::revision),
                    defaulted("percent", AnalyzerOutcomeTable.integer(1, 10_000), 100).forGetter(ProjectOptions::percent),
                    defaulted("proportional_materials", BOOL, false).forGetter(ProjectOptions::proportionalMaterials),
                    defaulted("free", BOOL, false).forGetter(ProjectOptions::free),
                    defaulted("transferable", BOOL, true).forGetter(ProjectOptions::transferable),
                    defaulted("require_study_prerequisites", BOOL, true).forGetter(ProjectOptions::requireStudyPrerequisites),
                    defaulted("reproduce", BOOL, false).forGetter(ProjectOptions::reproduce),
                    defaulted("copy_percent", AnalyzerOutcomeTable.integer(1, 10_000), 100).forGetter(ProjectOptions::copyPercent),
                    defaulted("allow_free_print", BOOL, false).forGetter(ProjectOptions::allowFreePrint)
            ).apply(i, ProjectOptions::new)), "revision", "percent", "proportional_materials", "free",
            "transferable", "require_study_prerequisites", "reproduce", "copy_percent", "allow_free_print");

    private static final Codec<NodeRequirement> REQUIREMENT = StrictRecordCodec.wrap("research requirement",
            RecordCodecBuilder.create(i -> i.group(
                    enumCodec(NodeRequirement.Type.class).fieldOf("type").forGetter(NodeRequirement::type),
                    ID.fieldOf("id").forGetter(NodeRequirement::id)
            ).apply(i, NodeRequirement::new)), "type", "id");

    private static final MapCodec<ResearchNodeId> ADDRESS = RecordCodecBuilder.mapCodec(i -> i.group(
            ID.fieldOf("profile").forGetter(ResearchNodeId::profile),
            ID.fieldOf("id").forGetter(ResearchNodeId::id)
    ).apply(i, ResearchNodeId::new));

    private static final Codec<ResearchNodeDefinition> NODE = RecordCodecBuilder.create(i -> i.group(
            VERSION.fieldOf("format").forGetter(n -> 1),
            ADDRESS.forGetter(ResearchNodeDefinition::identity),
            enumCodec(Kind.class).fieldOf("kind").forGetter(ResearchNodeDefinition::kind),
            DISPLAY.fieldOf("display").forGetter(ResearchNodeDefinition::display),
            PLACEMENT.fieldOf("placement").forGetter(ResearchNodeDefinition::placement),
            GRANT.listOf().fieldOf("grants").forGetter(ResearchNodeDefinition::grants),
            defaulted("requirements", REQUIREMENT.listOf().listOf(), List.of()).forGetter(ResearchNodeDefinition::requirements),
            optional("cost", BlueprintResearchCost.CODEC).forGetter(ResearchNodeDefinition::cost),
            defaulted("shares", enumCodec(Shares.class), Shares.PROPORTIONAL).forGetter(ResearchNodeDefinition::shares),
            defaulted("completion", enumCodec(Completion.class), Completion.AUTOMATIC).forGetter(ResearchNodeDefinition::completion),
            defaulted("acquisition", enumCodec(Acquisition.class), Acquisition.STANDARD).forGetter(ResearchNodeDefinition::acquisition),
            defaulted("visibility", JournalVisibility.CODEC, JournalVisibility.FULL).forGetter(ResearchNodeDefinition::visibility),
            defaulted("enabled", BOOL, true).forGetter(ResearchNodeDefinition::enabled),
            defaulted("mandatory", BOOL, false).forGetter(ResearchNodeDefinition::mandatory),
            optional("tier", AnalyzerOutcomeTable.integer(1, 3)).forGetter(ResearchNodeDefinition::tier),
            defaulted("options", OPTIONS, ProjectOptions.DEFAULT).forGetter(ResearchNodeDefinition::options)
    ).apply(i, (format, identity, kind, display, placement, grants, requirements, cost, shares, completion,
            acquisition, visibility, enabled, mandatory, tier, options) -> new ResearchNodeDefinition(
                    identity, kind, display, placement, grants, requirements, cost, shares,
                    completion, acquisition, visibility, enabled, mandatory, tier, options)));

    public static final Codec<ResearchNodeDefinition> PROJECT = checked(StrictRecordCodec.wrap("research project", NODE,
            "format", "profile", "id", "kind", "display", "placement", "grants", "requirements", "cost",
            "shares", "completion", "acquisition", "visibility", "enabled", "mandatory", "tier", "options"));

    private static final Codec<ResearchUnlockDefinition> PERMISSION = RecordCodecBuilder.create(i -> i.group(
            VERSION.fieldOf("format").forGetter(u -> 1),
            ID.fieldOf("provider").forGetter(u -> u.output().provider()),
            ID.fieldOf("output").forGetter(u -> u.output().id()),
            optional("recipes", ID.listOf()).forGetter(u -> u.recipes().isEmpty()
                    ? java.util.Optional.empty() : java.util.Optional.of(u.recipes())),
            defaulted("optional", BOOL, false).forGetter(ResearchUnlockDefinition::optional),
            defaulted("dynamic_tag", BOOL, false).forGetter(ResearchUnlockDefinition::dynamicTag),
            defaulted("enforce_when_disabled", BOOL, false).forGetter(ResearchUnlockDefinition::enforceWhenDisabled),
            defaulted("crafting_tier", AnalyzerOutcomeTable.integer(1, 3), 1).forGetter(ResearchUnlockDefinition::craftingTier)
    ).apply(i, (format, provider, output, recipes, optional, dynamic, disabled, tier) ->
            new ResearchUnlockDefinition(new RecipeBinding.Output(provider, output),
                    recipes.map(list -> {
                        if (list.isEmpty()) throw new IllegalArgumentException("Omit recipes to select an item");
                        return list;
                    }).orElse(List.of()), optional, dynamic, disabled, tier)));

    public static final Codec<ResearchUnlockDefinition> UNLOCK = checked(StrictRecordCodec.wrap("research unlock",
            PERMISSION, "format", "provider", "output", "recipes", "optional", "dynamic_tag", "enforce_when_disabled", "crafting_tier"));

    private static <A> Codec<A> checked(Codec<A> codec) {
        return Codec.of(codec, new Decoder<>() {
            @Override public <T> DataResult<Pair<A, T>> decode(DynamicOps<T> ops, T input) {
                try {
                    if (input instanceof com.google.gson.JsonElement json) ResearchDataJson.validateIds(json, "");
                    return AnalyzerAttemptCodec.inspect(ops, input, 0, "Research definition").flatMap(valid -> codec.decode(ops, input));
                } catch (IllegalArgumentException error) {
                    return DataResult.error(error::getMessage);
                }
            }
        });
    }
}
