package com.gamergaming.taczweaponblueprints.client;

import java.util.*;
import com.gamergaming.taczweaponblueprints.network.ProjectPage.Detail;
import com.gamergaming.taczweaponblueprints.network.ProjectPage.Line;

/** Only complete, validated detail pages reach this projection. One OR list consumes one allocation. */
record ResearchSheetQuote(Detail price, List<Step> steps, List<Material> totals) {
    record Step(Detail owner, List<Material> materials, List<Detail> discounts) {}
    record Material(List<String> alternatives, int need, int have) {
        Material combine(Material other) {
            return new Material(alternatives, Math.addExact(need,other.need),
                    have < 0 || other.have < 0 ? -1 : Math.addExact(have,other.have));
        }
    }

    boolean shortOnResources() {
        return price != null && (price.available() >= 0 && price.number() > price.available()
                || totals.stream().anyMatch(m -> m.have() >= 0 && m.have() < m.need()));
    }

    static ResearchSheetQuote read(List<Detail> details) {
        var totals = new LinkedHashMap<Set<String>, Material>();
        var steps = new ArrayList<Step>();
        Detail price = null;
        for (int i = 0; i < details.size(); i++) {
            var line = details.get(i);
            if (line.type() == Line.PRICE) price = line;
            if (line.type() != Line.STEP) continue;
            var materials = new ArrayList<Material>();
            var discounts = new ArrayList<Detail>();
            while (i + 1 < details.size() && details.get(i+1).type() != Line.STEP) {
                var d = details.get(++i);
                if (d.type() == Line.FRAGMENTS || d.type() == Line.SAVING) discounts.add(d);
                if (d.type() != Line.MATERIAL) continue;
                var names = new ArrayList<String>();
                names.add(d.text());
                while (i+1 < details.size() && details.get(i+1).type() == Line.OPTION)
                    names.add(details.get(++i).text());
                var material = new Material(List.copyOf(names),d.number(),d.available());
                materials.add(material);
                totals.merge(Set.copyOf(names),material,Material::combine);
            }
            steps.add(new Step(line,List.copyOf(materials),List.copyOf(discounts)));
        }
        return new ResearchSheetQuote(price,List.copyOf(steps),List.copyOf(totals.values()));
    }
}
