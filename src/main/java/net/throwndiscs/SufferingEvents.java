package net.throwndiscs;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LightningBolt;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.Creeper;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.throwndiscs.entity.DiscEntity;
import net.throwndiscs.registry.ModEnchantments;

/** Зачарование "Бесконечные страдания": урон x10, 10 молний и 6 заряженных криперов на каждое попадание. */
@EventBusSubscriber(modid = ThrownDiscs.MODID)
public class SufferingEvents {
    private static final float DAMAGE_MULTIPLIER = 10.0F;
    private static final int BOLTS = 10;
    private static final float BOLT_DAMAGE = 5.0F;
    private static final int CREEPERS = 6;
    private static final double CREEPER_RADIUS = 3.0;
    private static final String CREEPER_TAG = "throwndiscs_suffering_creeper";

    private record Hit(ServerLevel level, LivingEntity target, Entity attacker) {}

    /** Эффекты выполняются в конце тика, чтобы не наносить урон прямо внутри расчёта другого урона. */
    private static final List<Hit> PENDING = new ArrayList<>();

    /** Удар оружием с этим чаром: бросок диска (и призрачной копии) или ближний бой игрока. */
    private static boolean isSufferingHit(LivingEntity target, DamageSource source) {
        ItemStack weapon;
        if (source.getDirectEntity() instanceof DiscEntity disc) {
            weapon = disc.getWeapon();
        } else if (source.is(DamageTypes.PLAYER_ATTACK) && source.getDirectEntity() instanceof Player player) {
            weapon = player.getMainHandItem();
        } else {
            return false;
        }
        return !weapon.isEmpty()
                && ModEnchantments.level(target.level(), weapon, ModEnchantments.ENDLESS_SUFFERING) > 0;
    }

    @SubscribeEvent
    public static void onIncomingDamage(LivingIncomingDamageEvent event) {
        if (event.getEntity().level().isClientSide) return;
        if (isSufferingHit(event.getEntity(), event.getSource())) {
            event.setAmount(event.getAmount() * DAMAGE_MULTIPLIER);
        }
    }

    @SubscribeEvent
    public static void onDamaged(LivingDamageEvent.Post event) {
        LivingEntity target = event.getEntity();
        if (!(target.level() instanceof ServerLevel level)) return;
        if (isSufferingHit(target, event.getSource())) {
            PENDING.add(new Hit(level, target, event.getSource().getEntity()));
        }
    }

    @SubscribeEvent
    public static void onServerTick(ServerTickEvent.Post event) {
        if (PENDING.isEmpty()) return;
        List<Hit> hits = new ArrayList<>(PENDING);
        PENDING.clear();
        for (Hit hit : hits) {
            strike(hit);
            // криперы от этого чара новых криперов не призывают, иначе цепочка бесконечна
            if (!hit.target().getTags().contains(CREEPER_TAG)) spawnCreepers(hit.level(), hit.target());
        }
    }

    private static void strike(Hit hit) {
        ServerLevel level = hit.level();
        LivingEntity target = hit.target();
        for (int i = 0; i < BOLTS; i++) {
            LightningBolt bolt = EntityType.LIGHTNING_BOLT.create(level);
            if (bolt == null) continue;
            bolt.moveTo(target.getX() + level.random.nextDouble() * 2 - 1, target.getY(),
                    target.getZ() + level.random.nextDouble() * 2 - 1);
            bolt.setVisualOnly(true); // урон наносим сами, блоки не горят
            level.addFreshEntity(bolt);
        }
        if (target.isAlive()) {
            target.invulnerableTime = 0;
            target.hurt(new DamageSource(level.damageSources().lightningBolt().typeHolder(), hit.attacker()),
                    BOLTS * BOLT_DAMAGE);
            target.setRemainingFireTicks(160);
        }
    }

    private static void spawnCreepers(ServerLevel level, LivingEntity target) {
        for (int i = 0; i < CREEPERS; i++) {
            Creeper creeper = EntityType.CREEPER.create(level);
            if (creeper == null) continue;
            double angle = Math.PI * 2 * i / CREEPERS;
            creeper.moveTo(target.getX() + Math.cos(angle) * CREEPER_RADIUS, target.getY(),
                    target.getZ() + Math.sin(angle) * CREEPER_RADIUS, level.random.nextFloat() * 360.0F, 0.0F);
            if (!level.noCollision(creeper)) creeper.moveTo(target.getX(), target.getY(), target.getZ());

            CompoundTag tag = new CompoundTag();
            creeper.addAdditionalSaveData(tag);
            tag.putBoolean("powered", true); // заряженный
            creeper.readAdditionalSaveData(tag);
            creeper.addTag(CREEPER_TAG);
            level.addFreshEntity(creeper);
        }
    }
}
