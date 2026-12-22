package net.throwndiscs.dome;

import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;

/**
 * Эффект "Купол": метка активного купола. Сама логика (отражение урона и снарядов, частицы, звуки)
 * живёт в {@link DomeEvents}, а сфера рисуется на клиенте (client/DomeRenderer) по наличию этого эффекта.
 * Эффект синхронизируется с клиентами сам, поэтому купол видят все игроки вокруг.
 */
public class DomeEffect extends MobEffect {
    public DomeEffect() {
        super(MobEffectCategory.BENEFICIAL, 0x3FA9FF);
    }
}
