package net.throwndiscs;

import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.throwndiscs.registry.ModEnchantments;

/**
 * Зачарование "Магнит" на инструментах (кирка, топор, лопата, мотыга), пока они в основной руке:
 * притягивает к игроку выпавшие булыжник, камень и руды (с добычей из них). Список - тег magnet_attracts. Радиус: I - 1, II - 3, III - 5 блоков.
 * Приседание временно отключает притяжение. Предметы с задержкой подбора (только что брошенные) не трогаются.
 */
@EventBusSubscriber(modid = ThrownDiscs.MODID)
public class MagnetEvents {
    private static final double PULL_SPEED = 0.35;
    /** Что притягивается: data/throwndiscs/tags/item/magnet_attracts.json (булыжник, камень, руды и их добыча). */
    private static final TagKey<Item> ATTRACTS =
            TagKey.create(Registries.ITEM, ResourceLocation.fromNamespaceAndPath(ThrownDiscs.MODID, "magnet_attracts"));

    public static int radiusFor(int level) {
        return level <= 0 ? 0 : 2 * Math.min(level, 3) - 1;
    }

    @SubscribeEvent
    public static void onPlayerTick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        if (player.isSpectator() || player.isShiftKeyDown()) return;
        if (player.tickCount % 2 != 0) return;

        ItemStack tool = player.getMainHandItem();
        if (tool.isEmpty()) return;
        ServerLevel level = player.serverLevel();
        int radius = radiusFor(ModEnchantments.level(level, tool, ModEnchantments.MAGNET));
        if (radius <= 0) return;

        Vec3 target = player.position().add(0.0, player.getBbHeight() * 0.5, 0.0);
        AABB box = player.getBoundingBox().inflate(radius);
        for (ItemEntity item : level.getEntitiesOfClass(ItemEntity.class, box,
                e -> e.isAlive() && !e.hasPickUpDelay() && !e.getItem().isEmpty() && e.getItem().is(ATTRACTS))) {
            Vec3 toPlayer = target.subtract(item.position());
            double dist = toPlayer.length();
            if (dist > radius + 0.5 || dist < 0.4) continue;
            item.setDeltaMovement(toPlayer.scale(PULL_SPEED / dist));
            item.hasImpulse = true;
        }
    }
}
