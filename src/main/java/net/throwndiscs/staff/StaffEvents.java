package net.throwndiscs.staff;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.throwndiscs.ThrownDiscs;
import net.throwndiscs.item.KingStaffItem;
import net.throwndiscs.staff.StaffPower.Eff;
import net.throwndiscs.staff.StaffPower.Power;

/**
 * Постоянные свойства Посоха Короля, пока он в руке: полёт как в творческом режиме (командный блок) и эффекты
 * блока (алмазный блок даёт Силу и т.д.). Полёт выдаём и забираем сами; метка в данных игрока не даёт нам
 * отобрать полёт, который выдан чем-то другим (режим творчества, другие моды).
 */
@EventBusSubscriber(modid = ThrownDiscs.MODID)
public class StaffEvents {
    private static final String FLIGHT = "KingStaffFlight";

    @SubscribeEvent
    public static void onPlayerTick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        if (player.tickCount % 2 != 0) return;

        Power power = null;
        ItemStack staff = KingStaffItem.heldStaff(player);
        if (!staff.isEmpty()) {
            Block block = KingStaffItem.getBlock(staff);
            if (block != Blocks.AIR) power = StaffPower.of(block);
        }
        boolean wantFlight = power != null && power.flight();
        boolean normalMode = !player.isCreative() && !player.isSpectator();
        CompoundTag data = player.getPersistentData();
        boolean granted = data.getBoolean(FLIGHT);

        if (wantFlight && normalMode) {
            if (!player.getAbilities().mayfly) {
                player.getAbilities().mayfly = true;
                player.onUpdateAbilities();
                data.putBoolean(FLIGHT, true);
            }
        } else if (granted) {
            data.remove(FLIGHT);
            if (normalMode && player.getAbilities().mayfly) {
                player.getAbilities().mayfly = false;
                player.getAbilities().flying = false;
                player.onUpdateAbilities();
                if (!player.onGround()) { // убрали посох в воздухе: мягкое падение вместо смерти
                    player.addEffect(new MobEffectInstance(MobEffects.SLOW_FALLING, 200, 0));
                    player.resetFallDistance();
                }
            }
        }

        if (power != null && player.tickCount % 20 == 0) {
            for (Eff e : power.passive()) {
                player.addEffect(new MobEffectInstance(e.effect(), 100, e.amplifier(), true, false, true));
            }
        }
    }

    /** Пока летим с посохом, падение не убивает. */
    @SubscribeEvent
    public static void onIncomingDamage(LivingIncomingDamageEvent event) {
        if (event.getEntity() instanceof ServerPlayer player && player.getPersistentData().getBoolean(FLIGHT)
                && event.getSource().is(DamageTypeTags.IS_FALL)) {
            event.setCanceled(true);
        }
    }
}
