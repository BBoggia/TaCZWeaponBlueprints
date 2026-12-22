package com.gamergaming.taczweaponblueprints.research.catalog;

import com.gamergaming.taczweaponblueprints.capabilities.PlayerProgressionLimits;
import net.minecraft.resources.ResourceLocation;

/** A purchase address. The same local name can have different owners in different profiles. */
public record ResearchNodeId(ResourceLocation profile, ResourceLocation id) {
    public ResearchNodeId {
        checkId(profile);
        checkId(id);
    }

    static void checkId(ResourceLocation id) {
        if (id == null || id.getNamespace().isEmpty() || id.getPath().isEmpty()
                || id.toString().length() > PlayerProgressionLimits.MAX_RESOURCE_ID_LENGTH) {
            throw new IllegalArgumentException("Invalid research identity " + id);
        }
    }
}
