package com.gamergaming.taczweaponblueprints.research.designer.server;

import com.gamergaming.taczweaponblueprints.research.designer.*;
import com.gamergaming.taczweaponblueprints.research.catalog.ResearchDefinitions;
import com.gamergaming.taczweaponblueprints.resource.research.*;
import com.google.gson.*;
import java.util.*;
import java.util.function.Predicate;
import net.minecraft.resources.ResourceLocation;

/** Rebind a compiled draft to one world's existing profile. Leave other profiles and global rules intact. */
public final class DesignerWorldTree {
    public static final ResourceLocation TREE = ResourceLocation.tryParse("taczweaponblueprints:designer_world/tree");
    private DesignerWorldTree() {}

    public static JsonObject prepare(ResearchDesignerCompiler.Candidate candidate, ResourceLocation target) {
        var all=candidate.resources().json();
        String original=candidate.profile().toString();
        var profiles=all.getAsJsonObject("research_profiles");
        var profile=profiles.remove(original).getAsJsonObject();
        String tree=profile.get("tech_tree").getAsString();
        var trees=all.getAsJsonObject("research_tech_trees");
        var definition=trees.remove(tree);
        if(profiles.size()!=0 || trees.size()!=0 || all.has("research_automatic_placement_profiles")
                && all.getAsJsonObject("research_automatic_placement_profiles").size()>0)
            throw new IllegalArgumentException("Only one authored tree can be applied.");
        trees.add(TREE.toString(),definition);
        profile.addProperty("tech_tree",TREE.toString());
        profiles.add(target.toString(),profile);
        for(String kind:List.of("research_rules","research_projects","research_tree_groups",
                "research_data","analysis_reconstruction","research_tech_tree_entries")) {
            if(!all.has(kind))continue;
            var values=all.getAsJsonObject(kind);
            var mapped=new JsonObject();
            int index=0;
            for(var e:values.entrySet()) {
                var item=e.getValue().getAsJsonObject();
                if(kind.equals("research_tech_tree_entries")) {
                    if(!tree.equals(item.get("tree").getAsString()))throw new IllegalArgumentException("Unrelated tree entries");
                    item.addProperty("tree",TREE.toString());
                } else {
                    if(!item.has("profile") && (kind.equals("research_data")||kind.equals("analysis_reconstruction")))continue;
                    if(!item.has("profile") || !original.equals(item.get("profile").getAsString()))
                        throw new IllegalArgumentException("Unrelated research profile");
                    item.addProperty("profile",target.toString());
                }
                mapped.add("taczweaponblueprints:designer_world/"+kind+"/"+(index++),item);
            }
            all.add(kind,mapped);
        }
        return all;
    }

    private static <T> Map<ResourceLocation,T> replace(Map<ResourceLocation,T> base, Predicate<T> remove,
                                                       Map<ResourceLocation,T> additions) {
        var next=new LinkedHashMap<>(base);
        next.values().removeIf(remove);
        additions.forEach((id,value)->{
            var old=next.putIfAbsent(id,value);
            if(old!=null && !old.equals(value)) throw new IllegalArgumentException("Conflicting resource "+id);
        });
        return next;
    }

    public static BlueprintResearchSnapshot merge(BlueprintResearchSnapshot base,JsonObject resources) {
        var draft=ResearchDesignerCompiler.decodeResources(resources);
        if(draft.profiles().size()!=1 || !draft.techTrees().keySet().equals(Set.of(TREE))
                || base.techTrees().containsKey(TREE))throw new IllegalArgumentException("World tree identity conflict");
        var id=draft.profiles().keySet().iterator().next();
        if(!base.profiles().containsKey(id))throw new IllegalArgumentException("The original profile is missing");
        var profiles=new LinkedHashMap<>(base.profiles());
        profiles.put(id,draft.profiles().get(id));
        var sources=new LinkedHashMap<>(base.sources().profiles());
        var trees=new LinkedHashMap<>(base.sources().trees());
        sources.put(id,"Research Designer"); trees.put(TREE,"Research Designer");
        var definitions=new ResearchDefinitions(
                replace(base.definitions().projects(),p->id.equals(p.identity().profile()),draft.definitions().projects()),
                replace(base.definitions().unlocks(),v->false,draft.definitions().unlocks()));
        var data=new ResearchDataSnapshot(
                replace(base.researchData().policies(),p->p.profile().filter(id::equals).isPresent(),draft.researchData().policies()),
                replace(base.researchData().reconstruction(),p->p.profile().filter(id::equals).isPresent(),draft.researchData().reconstruction()));
        return BlueprintResearchSnapshot.create(
                replace(base.tags(),v->false,draft.tags()),profiles,
                replace(base.rules(),v->id.equals(v.profile()),draft.rules()),
                replace(base.groups(),v->id.equals(v.profile()),draft.groups()),
                replace(base.techTrees(),v->false,draft.techTrees()),
                replace(base.techTreeEntryBundles(),v->false,draft.techTreeEntryBundles()),
                base.automaticPlacementProfiles())
                .withResearchData(data,new BlueprintResearchSnapshot.Sources(sources,trees))
                .withDefinitions(definitions).withDomainSettings(base.domainSettings());
    }
}
