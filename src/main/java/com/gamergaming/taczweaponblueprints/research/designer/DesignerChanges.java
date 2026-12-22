package com.gamergaming.taczweaponblueprints.research.designer;

import com.google.gson.*;
import java.util.*;

/** Compare authored content using blueprint and project identities, excluding local editor IDs. */
public final class DesignerChanges {
    private DesignerChanges() {}

    private static Map<String,JsonObject> index(JsonObject draft,String key) {
        var rows=new TreeMap<String,JsonObject>();
        if(!draft.has(key))return rows;
        for(var element:draft.getAsJsonArray(key)){
            var row=element.getAsJsonObject();
            if(key.equals("nodes")){
                row.remove("id");
                for(var group:row.getAsJsonArray("requirements"))group.getAsJsonObject().remove("id");
                rows.put(row.get("blueprint_id").getAsString(),row);
            } else rows.put(row.get("id").getAsString(),row);
        }
        return rows;
    }

    private static void line(StringBuilder out,String label,long count){
        if(count!=0)out.append("\n").append(label).append(" • ").append(count);
    }

    public static String describe(ResearchDesignerProject original,ResearchDesignerProject edited){
        var left=original.json();
        var right=edited.json();
        var a=left.getAsJsonObject("draft");
        var b=right.getAsJsonObject("draft");
        var out=new StringBuilder();
        for(String key:List.of("nodes","projects")){
            var before=index(a,key);
            var after=index(b,key);
            boolean nodes=key.equals("nodes");
            var noun=nodes?"Blueprints":"Projects";
            line(out,noun+" added",after.keySet().stream().filter(id->!before.containsKey(id)).count());
            line(out,noun+" removed",before.keySet().stream().filter(id->!after.containsKey(id)).count());
            int costs=0,requirements=0,moved=0,other=0;
            for(var entry:after.entrySet()){
                var old=before.get(entry.getKey());
                var next=entry.getValue();
                if(old==null || old.equals(next))continue;
                if(nodes){
                    if(!Objects.equals(old.getAsJsonObject("policy").remove("research_cost"),
                            next.getAsJsonObject("policy").remove("research_cost")))costs++;
                    if(!Objects.equals(old.remove("requirements"),next.remove("requirements")))requirements++;
                    boolean placement=!Objects.equals(old.remove("placement"),next.remove("placement"));
                    if(!Objects.equals(old.remove("branch_id"),next.remove("branch_id"))||placement)moved++;
                }
                if(!old.equals(next))other++;
            }
            line(out,"Blueprint costs changed",costs);
            line(out,"Prerequisites changed",requirements);
            line(out,"Blueprints moved",moved);
            line(out,nodes?"Other blueprint edits":"Projects modified",other);
        }
        if(!a.get("profile").equals(b.get("profile")))out.append("\nProfile settings changed");
        if(!a.get("tree").equals(b.get("tree")))out.append("\nTree layout changed");
        if(!left.get("supporting_resources").equals(right.get("supporting_resources")))
            out.append("\nSupporting rules changed");
        return out.toString();
    }
}
