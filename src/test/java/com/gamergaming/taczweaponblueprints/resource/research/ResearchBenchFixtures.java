package com.gamergaming.taczweaponblueprints.resource.research;

import com.gamergaming.taczweaponblueprints.item.BlueprintData;
import com.gamergaming.taczweaponblueprints.research.catalog.ResearchCatalogPublication;
import com.gamergaming.taczweaponblueprints.research.catalog.ResearchNodeId;
import java.io.IOException;
import java.util.LinkedHashMap;
import java.util.Map;
import net.minecraft.resources.ResourceLocation;

/** Compiles ordinary pack resources through the production resolver without changing the live profile. */
public final class ResearchBenchFixtures {
    private ResearchBenchFixtures() {}

    public static ResourceLocation id(String path) {
        return ResourceLocation.tryParse("example:" + path);
    }

    public static ResearchNodeId node(String path) {
        return new ResearchNodeId(id("classic"), id(path));
    }

    private static void profileOnly(Map<String, String> files) {
        files.keySet().removeIf(key -> !key.startsWith("research_profiles/"));
    }

    public static ResearchCatalogPublication classic() throws IOException {
        return ResearchCatalogTest.fixture(ResearchBenchFixtures::profileOnly, true);
    }

    public static ResearchCatalogPublication projectsOnly() throws IOException {
        return ResearchCatalogTest.fixture(files -> {
            String first = files.get("research_projects/fundamentals");
            profileOnly(files);
            files.put("research_projects/fundamentals", first);
            files.put("research_projects/tools", """
                    {"format":1,"profile":"example:classic","id":"example:tools","kind":"project",
                     "display":{"name":"Tools","icon":"minecraft:compass"},
                     "placement":{"category":"weapons","branch":"example:basics","rank":1},
                     "grants":[{"type":"blueprint","id":"example:d"},{"type":"blueprint","id":"example:e"},
                               {"type":"blueprint","id":"example:classic"}],
                     "requirements":[[{"type":"node","id":"example:fundamentals"}]],"cost":{"points":12}}
                    """);
        }, true);
    }

    /** The Classic child needs B. E can use B or the compass permission with the very same ID. */
    public static ResearchCatalogPublication mixed(boolean earlier) throws IOException {
        return ResearchCatalogTest.fixture(files -> {
            files.put("research_rules/child", """
                    {"format":1,"profile":"example:classic","priority":100,
                     "target":{"blueprints":["example:classic"]},"prerequisites":["example:b"],
                     "research_cost":{"points":8}}
                    """);
            files.put("research_unlocks/b", files.remove("research_unlocks/navigation"));
            files.put("research_projects/navigation", """
                    {"format":1,"profile":"example:classic","id":"example:navigation","kind":"individual",
                     "display":{"name":"Navigation","icon":"minecraft:compass"},
                     "placement":{"category":"weapons","branch":"example:tools","rank":0},
                     "grants":[{"type":"permission","id":"example:b"}],"requirements":[],"cost":{"points":7}}
                    """);
            files.put("research_projects/member", """
                    {"format":1,"profile":"example:classic","id":"example:member","kind":"individual",
                     "display":{"name":"Member","icon":"minecraft:paper"},
                     "placement":{"category":"weapons","branch":"example:basics","rank":1},
                     "grants":[{"type":"blueprint","id":"example:e"}],
                     "requirements":[[{"type":"blueprint","id":"example:b"},{"type":"permission","id":"example:b"}]],
                     "cost":{"points":8}}
                    """);
        }, earlier);
    }

    /** Twelve authored branches, each with 32 ranks and a common predecessor at rank zero. */
    public static ResearchCatalogPublication large() throws IOException {
        Map<ResourceLocation, BlueprintData> catalog = new LinkedHashMap<>();
        Map<String, String> projects = new LinkedHashMap<>();
        for (int branch = 0; branch < 12; branch++) {
            for (int rank = 0; rank < 32; rank++) {
                String name = "branch_" + branch + "_" + rank;
                var reward = id("item/" + name);
                catalog.put(reward, new BlueprintData(reward.toString(), name, "tooltip",
                        id("recipe/" + name), null, "rifle", id("slot")));
                String parent = rank == 0 ? "branch_0_0" : "branch_" + branch + "_" + (rank - 1);
                String requirements = branch == 0 && rank == 0 ? "[]" :
                        "[[{\"type\":\"node\",\"id\":\"" + id(parent) + "\"}]]";
                projects.put("research_projects/" + name, """
                        {"format":1,"profile":"example:classic","id":"%s","kind":"individual",
                         "display":{"name":"%s","icon":"minecraft:paper"},
                         "placement":{"category":"weapons","branch":"example:lane_%d","rank":%d},
                         "grants":[{"type":"blueprint","id":"%s"}],"requirements":%s,"cost":{"points":1}}
                        """.formatted(id(name), name, branch, rank, reward, requirements));
            }
        }
        return ResearchCatalogTest.fixture(files -> {
            profileOnly(files);
            files.putAll(projects);
        }, true, catalog, Map.of());
    }
}
