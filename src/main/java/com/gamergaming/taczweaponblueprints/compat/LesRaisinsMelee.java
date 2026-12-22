package com.gamergaming.taczweaponblueprints.compat;

import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodType;
import java.util.Optional;
import com.gamergaming.taczweaponblueprints.TaCZWeaponBlueprints;
import com.gamergaming.taczweaponblueprints.research.catalog.ResearchUnlockDefinition;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.fml.ModList;

/** Common API only. Resolve optional types once, and consult the current index on every use. */
public final class LesRaisinsMelee {
    private LesRaisinsMelee() {}

    private record Adapter(Class<?> weapon, ResourceLocation empty, MethodHandle id, MethodHandle index,
            MethodHandle indexId, MethodHandle setId) {}

    private static final class Holder {
        static final Adapter API = load();
    }

    private static Adapter load() {
        var mod = ModList.get().getModContainerById("lrtactical");
        if (mod.isEmpty()) return null;
        String version = mod.get().getModInfo().getVersion().toString();
        if (!"0.4.4".equals(version)) {
            TaCZWeaponBlueprints.LOGGER.warn("Unsupported LesRaisins version {}. Melee research requires 0.4.4.", version);
            return null;
        }
        try {
            var lookup = MethodHandles.lookup();
            var weapon = Class.forName("me.xjqsh.lrtactical.api.item.IMeleeWeapon");
            var index = Class.forName("me.xjqsh.lrtactical.item.index.MeleeWeaponIndex");
            return new Adapter(weapon, (ResourceLocation) weapon.getField("EMPTY").get(null),
                    lookup.findVirtual(weapon, "getId", MethodType.methodType(ResourceLocation.class, ItemStack.class)),
                    lookup.findVirtual(weapon, "getMeleeIndex", MethodType.methodType(Optional.class, ItemStack.class)),
                    lookup.findVirtual(index, "getId", MethodType.methodType(ResourceLocation.class)),
                    lookup.findVirtual(weapon, "setId", MethodType.methodType(void.class, ItemStack.class, ResourceLocation.class)));
        } catch (ReflectiveOperationException | LinkageError | RuntimeException error) {
            TaCZWeaponBlueprints.LOGGER.warn("LesRaisins melee API unavailable", error);
            return null;
        }
    }

    public static Optional<ResourceLocation> identify(ItemStack stack) {
        if (stack.isEmpty() || !ResearchUnlockDefinition.MELEE.equals(BuiltInRegistries.ITEM.getKey(stack.getItem())))
            return Optional.empty();
        var api = Holder.API;
        if (api == null || !api.weapon.isInstance(stack.getItem())) return Optional.empty();
        try {
            var id = (ResourceLocation) api.id.invoke(stack.getItem(), stack);
            if (id == null || id.equals(api.empty) || id.getPath().isEmpty() || id.toString().length() > 256)
                return Optional.empty();
            var entry = (Optional<?>) api.index.invoke(stack.getItem(), stack);
            return entry.isPresent() && id.equals(api.indexId.invoke(entry.get())) ? Optional.of(id) : Optional.empty();
        } catch (Throwable error) {
            if (error instanceof Error fatal && !(error instanceof LinkageError)) throw fatal;
            return Optional.empty();
        }
    }

    public static ItemStack icon(ResourceLocation id) {
        var api = Holder.API;
        if (api == null || id == null) return ItemStack.EMPTY;
        try {
            var stack = new ItemStack(BuiltInRegistries.ITEM.get(ResearchUnlockDefinition.MELEE));
            api.setId.invoke(stack.getItem(), stack, id);
            if (identify(stack).filter(id::equals).isPresent()) return stack;
        } catch (Throwable error) {
            if (error instanceof Error fatal && !(error instanceof LinkageError)) throw fatal;
        }
        return ItemStack.EMPTY;
    }
}
