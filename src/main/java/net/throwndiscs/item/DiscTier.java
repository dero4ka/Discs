package net.throwndiscs.item;

import java.util.function.Supplier;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;

/**
 * Характеристики дисков. Официальных цифр от Mojang ещё нет - значения оценочные
 * (по описаниям сообществa), меняй их здесь.
 */
public enum DiscTier {
    // отскоки растут с качеством диска: 1/2/3/4/5/6/7.
    //          урон  прочн. отскоки пробитие скорость(бл/тик) зачар. ремонт
    COPPER   ( 6.0f,  180,    1,      2,     1.10,            8, () -> Items.COPPER_INGOT),
    IRON     ( 7.0f,  250,    2,      3,     1.10,           14, () -> Items.IRON_INGOT),
    GOLD     ( 6.0f,   60,    3,      3,     1.50,           22, () -> Items.GOLD_INGOT),
    DIAMOND  (10.0f,  900,    4,      4,     1.20,           10, () -> Items.DIAMOND),
    NETHERITE(12.0f, 1200,    5,      5,     1.30,           15, () -> Items.NETHERITE_INGOT),
    // Диск вардена: слепота цели при попадании (см. DiscEntity.wardenHit)
    WARDEN   (18.0f, 1800,    6,      5,     1.35,           18, () -> Items.ECHO_SHARD),
    // Божественный диск: прочность 0 = бесконечная (см. DiscItem), 25 урона и две молнии в цель при каждом попадании (см. DiscEntity.hurtTarget)
    DIVINE   (25.0f,    0,    7,      5,     1.40,           25, () -> Items.NETHER_STAR);

    /** Базовая дальность полёта вперёд, в тиках. */
    public static final int BASE_FLIGHT_TICKS = 14;

    private final float damage;
    private final int durability;
    private final int bounces;
    private final int pierce;
    private final double speed;
    private final int enchantability;
    private final Supplier<Item> repairItem;

    DiscTier(float damage, int durability, int bounces, int pierce, double speed,
             int enchantability, Supplier<Item> repairItem) {
        this.damage = damage;
        this.durability = durability;
        this.bounces = bounces;
        this.pierce = pierce;
        this.speed = speed;
        this.enchantability = enchantability;
        this.repairItem = repairItem;
    }

    public float damage() { return damage; }
    public int durability() { return durability; }
    public int bounces() { return bounces; }
    public int pierce() { return pierce; }
    public double speed() { return speed; }
    public int enchantability() { return enchantability; }
    public Item repairItem() { return repairItem.get(); }
}
