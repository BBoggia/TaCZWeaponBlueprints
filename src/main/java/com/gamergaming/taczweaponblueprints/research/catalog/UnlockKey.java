package com.gamergaming.taczweaponblueprints.research.catalog;

import java.util.Objects;
import net.minecraft.resources.ResourceLocation;

/** Knowledge is global to the player, independent of which profile awarded it. */
public record UnlockKey(Type type, ResourceLocation id) {
    public enum Type { BLUEPRINT, PERMISSION }

    public UnlockKey {
        Objects.requireNonNull(type);
        ResearchNodeId.checkId(id);
    }

    public static UnlockKey blueprint(ResourceLocation id) {
        return new UnlockKey(Type.BLUEPRINT, id);
    }

    public static UnlockKey permission(ResourceLocation id) {
        return new UnlockKey(Type.PERMISSION, id);
    }
}
