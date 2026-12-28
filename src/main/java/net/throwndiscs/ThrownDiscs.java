package net.throwndiscs;

import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.EnchantedBookItem;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.EnchantmentInstance;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent;
import net.throwndiscs.item.DiscItem;
import net.throwndiscs.registry.ModBlocks;
import net.throwndiscs.registry.ModEffects;
import net.throwndiscs.registry.ModEnchantments;
import net.throwndiscs.registry.ModEntities;
import net.throwndiscs.registry.ModItems;

@Mod(ThrownDiscs.MODID)
public class ThrownDiscs {
    public static final String MODID = "throwndiscs";

    /** Максимальный уровень любого зачарования дисков (задан в data/throwndiscs/enchantment/*.json). */
    public static final int MAX_ENCHANT_LEVEL = 5;

    public ThrownDiscs(IEventBus modBus) {
        ModBlocks.BLOCKS.register(modBus); // до предметов: заодно добавляет предметы-блоки
        ModItems.ITEMS.register(modBus);
        ModEntities.ENTITIES.register(modBus);
        ModEffects.EFFECTS.register(modBus);
        modBus.addListener(this::addToCreativeTabs);
    }

    private void addToCreativeTabs(BuildCreativeModeTabContentsEvent event) {
        if (event.getTabKey() == CreativeModeTabs.BUILDING_BLOCKS) {
            event.accept(ModBlocks.CREATIVE_GRASS.get());
            event.accept(ModBlocks.FUSED_CREATIVE_GRASS.get());
        }

        boolean combat = event.getTabKey() == CreativeModeTabs.COMBAT;
        boolean tools = event.getTabKey() == CreativeModeTabs.TOOLS_AND_UTILITIES;
        if (!combat && !tools) return;

        HolderLookup.RegistryLookup<Enchantment> lookup = event.getParameters().holders().lookupOrThrow(Registries.ENCHANTMENT);
        if (combat) {
            ModItems.ITEMS.getEntries().forEach(entry -> {
                if (entry.get() instanceof DiscItem) event.accept(entry.get()); // призрачные диски не показываем
            });
            event.accept(ModItems.WARDEN_MACE.get());
            event.accept(ModItems.BATTLE_AXE.get());
            event.accept(ModItems.BLOODY_SWORD.get());
            event.accept(ModItems.DOME_REMOTE.get());
            event.accept(ModItems.DOME_BLADE.get());
            event.accept(ModItems.DRONE_REMOTE.get());
            event.accept(ModItems.KING_STAFF.get());
            event.accept(ModItems.SUN_BLESSING.get());
            event.accept(ModItems.PLAYER_LOCATOR.get());
            event.accept(ModItems.PHANTOM_BLADES.get());
            // Книги зачарований дисков: уровни I-V. Выше уровня из стола их можно сращивать на наковальне до V.
            addBooks(event, lookup, ModEnchantments.SOARING, MAX_ENCHANT_LEVEL);
            addBooks(event, lookup, ModEnchantments.SEEKING, MAX_ENCHANT_LEVEL);
            addBooks(event, lookup, ModEnchantments.SPLITTING, MAX_ENCHANT_LEVEL);
            addBooks(event, lookup, ModEnchantments.GRAPPLE, 1);
            addBooks(event, lookup, ModEnchantments.RICOCHET, 3);
            addBooks(event, lookup, ModEnchantments.ENDLESS_SUFFERING, 1);
        } else {
            event.accept(ModItems.BATTLE_AXE.get());
            event.accept(ModItems.BLOODY_SWORD.get());
            event.accept(ModItems.PLAYER_LOCATOR.get());
            addBooks(event, lookup, ModEnchantments.DRILL, 3);
            addBooks(event, lookup, ModEnchantments.MAGNET, 3);
        }
    }

    private static void addBooks(BuildCreativeModeTabContentsEvent event, HolderLookup.RegistryLookup<Enchantment> lookup,
                                 ResourceKey<Enchantment> key, int maxLevel) {
        lookup.get(key).ifPresent(holder -> {
            for (int lvl = 1; lvl <= maxLevel; lvl++) {
                event.accept(EnchantedBookItem.createForEnchantment(new EnchantmentInstance(holder, lvl)));
            }
        });
    }
}
