package com.gamergaming.taczweaponblueprints.research.catalog;

import java.util.Objects;
import net.minecraft.resources.ResourceLocation;

/** NODE and GATE refer to the enclosing profile. A specific unlock needs only its own knowledge. */
public record NodeRequirement(Type type, ResourceLocation id) {
    public enum Type { NODE, GATE, BLUEPRINT, PERMISSION }

    public NodeRequirement {
        Objects.requireNonNull(type);
        ResearchNodeId.checkId(id);
    }

    public boolean isUnlock() {
        return type == Type.BLUEPRINT || type == Type.PERMISSION;
    }

    public UnlockKey unlock() {
        return switch (type) {
            case BLUEPRINT -> UnlockKey.blueprint(id);
            case PERMISSION -> UnlockKey.permission(id);
            default -> throw new IllegalStateException("Expected an unlock requirement");
        };
    }
}
