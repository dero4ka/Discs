package net.throwndiscs.registry;

import net.minecraft.world.item.Item;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.throwndiscs.ThrownDiscs;
import net.throwndiscs.item.BattleAxeItem;
import net.throwndiscs.item.BloodySwordItem;
import net.throwndiscs.item.DiscItem;
import net.throwndiscs.item.DiscTier;
import net.throwndiscs.item.DomeBladeItem;
import net.throwndiscs.item.DomeRemoteItem;
import net.throwndiscs.item.DroneRemoteItem;
import net.throwndiscs.item.KingStaffItem;
import net.throwndiscs.item.PhantomBladesItem;
import net.throwndiscs.item.PlayerLocatorItem;
import net.throwndiscs.item.SunBlessingItem;
import net.throwndiscs.item.WardenMaceItem;

public class ModItems {
    public static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(ThrownDiscs.MODID);

    public static final DeferredItem<DiscItem> COPPER_DISC =
            ITEMS.register("copper_disc", () -> new DiscItem(DiscTier.COPPER));
    public static final DeferredItem<DiscItem> IRON_DISC =
            ITEMS.register("iron_disc", () -> new DiscItem(DiscTier.IRON));
    public static final DeferredItem<DiscItem> GOLD_DISC =
            ITEMS.register("gold_disc", () -> new DiscItem(DiscTier.GOLD));
    public static final DeferredItem<DiscItem> DIAMOND_DISC =
            ITEMS.register("diamond_disc", () -> new DiscItem(DiscTier.DIAMOND));
    public static final DeferredItem<DiscItem> NETHERITE_DISC =
            ITEMS.register("netherite_disc", () -> new DiscItem(DiscTier.NETHERITE));
    public static final DeferredItem<DiscItem> WARDEN_DISC =
            ITEMS.register("warden_disc", () -> new DiscItem(DiscTier.WARDEN));
    public static final DeferredItem<DiscItem> DIVINE_DISC =
            ITEMS.register("divine_disc", () -> new DiscItem(DiscTier.DIVINE));
    public static final DeferredItem<WardenMaceItem> WARDEN_MACE =
            ITEMS.register("warden_mace", WardenMaceItem::new);

    // Секира: топор уровня незерита со спецэффектами (BattleAxeItem), 3D-модель в models/item/battle_axe.json
    public static final DeferredItem<BattleAxeItem> BATTLE_AXE =
            ITEMS.register("battle_axe", BattleAxeItem::new);
    public static final DeferredItem<BloodySwordItem> BLOODY_SWORD =
            ITEMS.register("bloody_sword", BloodySwordItem::new);
    // Пульт купола: ПКМ - синяя сфера на 20 с (DomeEvents), перезарядка 1 мин
    public static final DeferredItem<DomeRemoteItem> DOME_REMOTE =
            ITEMS.register("dome_remote", DomeRemoteItem::new);
    // Клинок Купола: меч, ПКМ включает тот же купол, что и пульт (DomeBladeItem)
    public static final DeferredItem<DomeBladeItem> DOME_BLADE =
            ITEMS.register("dome_blade", DomeBladeItem::new);
    // Пульт FPV-дрона: 1-е нажатие выпускает дрон, 2-е включает управление (DroneRemoteItem)
    public static final DeferredItem<DroneRemoteItem> DRONE_REMOTE =
            ITEMS.register("drone_remote", DroneRemoteItem::new);
    // Посох Короля: в голову вставляется любой блок, от него зависят способности (KingStaffItem, staff/StaffPower)
    public static final DeferredItem<KingStaffItem> KING_STAFF =
            ITEMS.register("king_staff", KingStaffItem::new);


    // Улучшенное Благословение Солнца: 4 способности на ЛКМ/ПКМ и с Shift (sun/SunAbilities)
    public static final DeferredItem<SunBlessingItem> SUN_BLESSING =
            ITEMS.register("sun_blessing", SunBlessingItem::new);

    // Локатор игроков: ПКМ открывает радар (client/LocatorScreen, locator/LocatorServer)
    public static final DeferredItem<PlayerLocatorItem> PLAYER_LOCATOR =
            ITEMS.register("player_locator", PlayerLocatorItem::new);

    // Фантомные клинки: парное оружие с невидимостью (PhantomBladesItem, phantom/PhantomEvents)
    public static final DeferredItem<PhantomBladesItem> PHANTOM_BLADES =
            ITEMS.register("phantom_blades", PhantomBladesItem::new);

    // Призрачные диски: только визуал для копий от "Раздвоения". Предметами в игре не используются,
    // в творческой вкладке их нет, дисками (броском/возвратом) они не являются.
    private static DeferredItem<Item> ghost(String name) {
        return ITEMS.register(name, () -> new Item(new Item.Properties().stacksTo(1)));
    }
    public static final DeferredItem<Item> COPPER_GHOST = ghost("copper_disc_ghost");
    public static final DeferredItem<Item> IRON_GHOST = ghost("iron_disc_ghost");
    public static final DeferredItem<Item> GOLD_GHOST = ghost("gold_disc_ghost");
    public static final DeferredItem<Item> DIAMOND_GHOST = ghost("diamond_disc_ghost");
    public static final DeferredItem<Item> NETHERITE_GHOST = ghost("netherite_disc_ghost");
    public static final DeferredItem<Item> WARDEN_GHOST = ghost("warden_disc_ghost");
    public static final DeferredItem<Item> DIVINE_GHOST = ghost("divine_disc_ghost");

    public static Item ghostFor(DiscTier tier) {
        return switch (tier) {
            case COPPER -> COPPER_GHOST.get();
            case IRON -> IRON_GHOST.get();
            case GOLD -> GOLD_GHOST.get();
            case DIAMOND -> DIAMOND_GHOST.get();
            case NETHERITE -> NETHERITE_GHOST.get();
            case WARDEN -> WARDEN_GHOST.get();
            case DIVINE -> DIVINE_GHOST.get();
        };
    }
}
