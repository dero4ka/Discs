package net.throwndiscs.client;

import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.throwndiscs.staff.ClientCataclysmState;
import net.throwndiscs.staff.StaffCataclysm;

/** Покадровая анимация игрока во время "Раскола небес". Правьте таблицу KEYS, чтобы менять движения. */
public final class CataclysmPose {
    // тик | рука с посохом X, к центру | вторая рука X, к центру | голова X | корпус наклон, поворот |
    // нога пр., лев. | посох вдоль руки (0..1)
    private static final float[][] KEYS = {
            {0,   0,      0,      0,      0,      0,      0,      0,      0,      0,      0},
            {10,  -0.5F,  0.2F,   -0.5F,  0.35F,  0.35F,  0.3F,   0,      -0.3F,  0.25F,  0.1F},  // присел, собрался
            {22,  -1.4F,  0.45F,  -1.3F,  0.65F,  0.2F,   0.2F,   -0.25F, -0.35F, 0.3F,   0.7F},  // посох перед собой
            {34,  0.35F,  -0.35F, -1.0F,  0.1F,   0.45F,  0.35F,  0.45F,  -0.45F, 0.35F,  0.2F},  // замах снизу
            {43,  -3.0F,  0.2F,   0.5F,   -0.8F,  -0.75F, -0.25F, -0.1F,  0.2F,   -0.15F, 1},     // рывок в небо
            {55,  -2.75F, 0.3F,   0.3F,   -0.6F,  -0.5F,  -0.1F,  0,      0.3F,   -0.1F,  1},
            {75,  -2.95F, 0.3F,   -0.2F,  -0.35F, -0.65F, -0.12F, 0,      0.25F,  -0.1F,  1},     // держит столб
            {132, -2.9F,  0.3F,   -0.2F,  -0.35F, -0.55F, -0.1F,  0,      0.25F,  -0.1F,  1},
            {150, -2.85F, 0.35F,  -2.7F,  0.55F,  -0.5F,  -0.05F, 0,      0.3F,   -0.2F,  1},     // взялся двумя
            {248, -2.85F, 0.35F,  -2.7F,  0.55F,  -0.5F,  -0.05F, 0,      0.3F,   -0.2F,  1},
            {260, -3.3F,  0.25F,  -3.15F, 0.5F,   -0.8F,  -0.35F, 0,      0.5F,   0.2F,   1},     // большой замах
            {268, -0.7F,  0.35F,  -0.55F, 0.55F,  0.45F,  0.55F,  0,      -0.5F,  0.35F,  0.25F}, // удар
            {282, -0.6F,  0.35F,  -0.5F,  0.5F,   0.35F,  0.45F,  0,      -0.45F, 0.3F,   0.2F},
            {300, 0,      0,      0,      0,      0,      0,      0,      0,      0,      0}};

    private CataclysmPose() {
    }

    public static float age(LivingEntity entity, float partialTick) {
        ClientCataclysmState.Cast cast = ClientCataclysmState.ACTIVE.get(entity.getId());
        if (cast == null) return -1;
        float t = entity.level().getGameTime() - cast.start() + partialTick;
        return t <= StaffCataclysm.END ? Math.max(0, t) : -1;
    }

    public static float weight(float t) {
        return Math.min(smooth(t / 8F), smooth((StaffCataclysm.END - t) / 14F));
    }

    public static float staffTurn(float t) {
        return -90 * sample(t)[10] * weight(t);
    }

    private static float smooth(float x) {
        x = Mth.clamp(x, 0, 1);
        return x * x * (3 - 2 * x);
    }

    private static float[] sample(float t) {
        int i = 0;
        while (i < KEYS.length - 2 && t > KEYS[i + 1][0]) i++;
        float[] a = KEYS[i];
        float[] b = KEYS[i + 1];
        float f = smooth((t - a[0]) / (b[0] - a[0]));
        float[] out = new float[a.length];
        for (int c = 1; c < a.length; c++) out[c] = Mth.lerp(f, a[c], b[c]);
        return out;
    }

    /** Затухающая отдача после удара в момент at. */
    private static float recoil(float t, float at) {
        float d = t - at;
        return d < 0 ? 0 : (float) Math.exp(-d / 6) * Mth.sin(d * 1.2F);
    }

    private static float swing(float t) {
        if (t <= StaffCataclysm.SWEEP || t >= StaffCataclysm.FINALE) return 0;
        return Mth.sin((t - StaffCataclysm.SWEEP) / (StaffCataclysm.FINALE - StaffCataclysm.SWEEP) * Mth.TWO_PI);
    }

    public static void apply(HumanoidModel<?> model, LivingEntity entity, float t) {
        float k = weight(t);
        float[] p = sample(t);
        boolean right = entity.getMainArm() == HumanoidArm.RIGHT;
        ModelPart main = right ? model.rightArm : model.leftArm;
        ModelPart off = right ? model.leftArm : model.rightArm;
        float in = right ? 1 : -1;

        float swing = swing(t);
        float late = swing(t - 6);   // ноги отстают от рук
        float lead = swing(t + 4);   // корпус идёт впереди рук
        boolean strain = t > StaffCataclysm.PILLAR && t < StaffCataclysm.FINALE;
        float shake = Mth.sin(t * 2.7F) * (strain ? 0.05F : 0.012F);
        float breath = Mth.sin(t * 0.15F) * 0.04F;
        float kick = recoil(t, 43) * 0.3F + recoil(t, 268) * 0.25F;

        float bodyX = p[6] + breath * 0.5F;
        float bodyY = p[7] * in + lead * 0.4F;
        part(model.body, k, bodyX, bodyY, lead * 0.08F);

        // плечи поворачиваются вместе с корпусом
        float sin = Mth.sin(bodyY) * 5;
        float cos = Mth.cos(bodyY) * 5;
        model.rightArm.x = Mth.lerp(k, model.rightArm.x, -cos);
        model.rightArm.z = Mth.lerp(k, model.rightArm.z, sin);
        model.leftArm.x = Mth.lerp(k, model.leftArm.x, cos);
        model.leftArm.z = Mth.lerp(k, model.leftArm.z, -sin);
        // если игрок крадётся, выпрямляем
        model.head.y = Mth.lerp(k, model.head.y, 0);
        model.body.y = Mth.lerp(k, model.body.y, 0);
        model.rightArm.y = Mth.lerp(k, model.rightArm.y, 2);
        model.leftArm.y = Mth.lerp(k, model.leftArm.y, 2);

        float tilt = swing * 0.65F;
        part(main, k, p[1] + shake + kick + Math.abs(swing) * 0.25F, bodyY, in * p[2] - tilt);
        part(off, k, p[3] - shake - kick + Math.abs(swing) * 0.25F, bodyY, -in * p[4] - tilt);

        model.head.xRot = Mth.lerp(k, model.head.xRot, p[5] + breath + kick * 0.4F);
        model.head.yRot = Mth.lerp(k, model.head.yRot, lead * 0.3F);
        model.head.zRot = Mth.lerp(k, model.head.zRot, swing * 0.2F);
        model.hat.copyFrom(model.head);

        float dangle = strain ? Mth.sin(t * 0.11F) * 0.12F : 0;
        leg(model.rightLeg, k, bodyX, p[8] + dangle, 0.06F - late * 0.3F);
        leg(model.leftLeg, k, bodyX, p[9] - dangle, -0.06F - late * 0.3F);
    }

    private static void leg(ModelPart leg, float k, float bodyX, float x, float z) {
        leg.y = Mth.lerp(k, leg.y, 12 * Mth.cos(bodyX));
        leg.z = Mth.lerp(k, leg.z, 12 * Mth.sin(bodyX));
        part(leg, k, x, 0, z);
    }

    private static void part(ModelPart part, float k, float x, float y, float z) {
        part.xRot = Mth.lerp(k, part.xRot, x);
        part.yRot = Mth.lerp(k, part.yRot, y);
        part.zRot = Mth.lerp(k, part.zRot, z);
    }
}
