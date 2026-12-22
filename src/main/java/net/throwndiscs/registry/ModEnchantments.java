package net.throwndiscs.registry;

import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.level.Level;
import net.throwndiscs.ThrownDiscs;

/** Ключи зачарований. Сами зачарования описаны в data/throwndiscs/enchantment/*.json */
public class ModEnchantments {
    public static final ResourceKey<Enchantment> SOARING = key("soaring");
    public static final ResourceKey<Enchantment> SEEKING = key("seeking");
    public static final ResourceKey<Enchantment> SPLITTING = key("splitting");
    public static final ResourceKey<Enchantment> DRILL = key("drill");
    public static final ResourceKey<Enchantment> MAGNET = key("magnet");
    public static final ResourceKey<Enchantment> GRAPPLE = key("grapple");
    public static final ResourceKey<Enchantment> RICOCHET = key("ricochet");
    public static final ResourceKey<Enchantment> ENDLESS_SUFFERING = key("endless_suffering");

    private static ResourceKey<Enchantment> key(String name) {
        return ResourceKey.create(Registries.ENCHANTMENT,
                ResourceLocation.fromNamespaceAndPath(ThrownDiscs.MODID, name));
    }

    public static int level(Level level, ItemStack stack, ResourceKey<Enchantment> key) {
        Holder<Enchantment> holder = level.registryAccess()
                .lookupOrThrow(Registries.ENCHANTMENT).getOrThrow(key);
        return EnchantmentHelper.getItemEnchantmentLevel(holder, stack);
    }
}
