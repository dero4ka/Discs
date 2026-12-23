package net.throwndiscs.staff;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.PacketDistributor;
import net.throwndiscs.item.KingStaffItem;
import net.throwndiscs.network.StaffBeamPayload;

/** Белый луч Посоха Короля с командным блоком (ЛКМ): 15 урона каждые 300 мс (6 тиков). */
public final class StaffBeam {
    public static final float DAMAGE = 15.0F;
    public static final int INTERVAL = 6;
    public static final double RANGE = 64.0;
    private static final String LAST_HIT = "KingStaffBeamHit";

    private StaffBeam() {
    }

    public static boolean canFire(Player p) {
        ItemStack staff = p.getMainHandItem();
        return p.isAlive() && !p.isSpectator() && staff.getItem() instanceof KingStaffItem
                && KingStaffItem.isCommandBlock(KingStaffItem.getBlock(staff));
    }

    /** Где луч заканчивается: первый блок или существо на пути. */
    public static EntityHitResult entityHit(Player p, Vec3 from, Vec3 to) {
        return ProjectileUtil.getEntityHitResult(p.level(), p, from, to, new AABB(from, to).inflate(1.0),
                (Entity e) -> e instanceof LivingEntity && e.isAlive() && !e.isSpectator() && e != p.getVehicle());
    }

    public static Vec3 blockEnd(Player p, Vec3 from, Vec3 look) {
        return p.level().clip(new ClipContext(from, from.add(look.scale(RANGE)),
                ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, p)).getLocation();
    }

    /** Вызывается каждый тик, пока игрок держит ЛКМ. */
    public static void fire(ServerPlayer p) {
        if (!canFire(p)) return;
        PacketDistributor.sendToPlayersTrackingEntityAndSelf(p, new StaffBeamPayload(p.getId()));

        long now = p.level().getGameTime();
        long last = p.getPersistentData().getLong(LAST_HIT);
        if (now >= last && now - last < INTERVAL) return;
        p.getPersistentData().putLong(LAST_HIT, now);

        p.level().playSound(null, p.getX(), p.getY(), p.getZ(),
                SoundEvents.BEACON_POWER_SELECT, SoundSource.PLAYERS, 0.5F, 2.0F);
        Vec3 from = p.getEyePosition();
        EntityHitResult hit = entityHit(p, from, blockEnd(p, from, p.getLookAngle()));
        if (hit != null && hit.getEntity() instanceof LivingEntity target) {
            target.invulnerableTime = 0; // иначе неуязвимость после удара съест каждый второй тик урона
            target.hurt(p.damageSources().indirectMagic(p, p), DAMAGE);
        }
    }
}
