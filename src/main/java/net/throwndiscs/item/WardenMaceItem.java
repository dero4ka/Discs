package net.throwndiscs.item;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EquipmentSlotGroup;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.MaceItem;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.component.ItemAttributeModifiers;

public class WardenMaceItem extends MaceItem {
    private static final int BLINDNESS_TICKS = 100; // 5 секунд (20 тиков * 5)
    private static final int SLOWNESS_TICKS = 100;  // 5 секунд замедления игрока при ударе с высоты

    public WardenMaceItem() {
        super(new Item.Properties()
                .durability(1500)
                .fireResistant()
                .rarity(Rarity.EPIC)
                .attributes(createAttributes()));
    }

    public static ItemAttributeModifiers createAttributes() {
        return ItemAttributeModifiers.builder()
                .add(
                        Attributes.ATTACK_DAMAGE,
                        new AttributeModifier(BASE_ATTACK_DAMAGE_ID, 15.0, AttributeModifier.Operation.ADD_VALUE),
                        EquipmentSlotGroup.MAINHAND
                )
                .add(
                        Attributes.ATTACK_SPEED,
                        new AttributeModifier(BASE_ATTACK_SPEED_ID, -3.2, AttributeModifier.Operation.ADD_VALUE),
                        EquipmentSlotGroup.MAINHAND
                )
                .build();
    }

    private static boolean isSmashAttack(LivingEntity attacker) {
        return !attacker.onGround() && attacker.fallDistance > 1.5F;
    }

    @Override
    public boolean hurtEnemy(ItemStack stack, LivingEntity target, LivingEntity attacker) {
        if (isSmashAttack(attacker) && attacker.level() instanceof ServerLevel serverLevel) {
            attacker.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, SLOWNESS_TICKS, 1));
            target.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, BLINDNESS_TICKS, 0));

            serverLevel.sendParticles(
                    ParticleTypes.SONIC_BOOM,
                    target.getX(),
                    target.getY() + target.getBbHeight() * 0.5,
                    target.getZ(),
                    1, 0.0, 0.0, 0.0, 0.0
            );
            serverLevel.playSound(
                    null,
                    target.getX(), target.getY(), target.getZ(),
                    SoundEvents.WARDEN_SONIC_BOOM,
                    SoundSource.PLAYERS,
                    0.8F,
                    1.1F
            );
        }

        return super.hurtEnemy(stack, target, attacker);
    }
}
