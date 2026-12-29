package net.throwndiscs.client;

import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.throwndiscs.staff.ClientCataclysmState;
import net.throwndiscs.staff.StaffCataclysm;

/**
 * Поза игрока во время "Раскола небес" (видна в третьем лице и другим игрокам):
 * поднимает посох над головой -> держит одной рукой -> берётся двумя и тянет из стороны в сторону -> рубит вниз.
 */
public final class CataclysmPose {
    private CataclysmPose() {
    }

    /** Тик анимации этого существа или -1, если оно ничего не применяет. */
    public static float age(LivingEntity entity, float partialTick) {
        ClientCataclysmState.Cast cast = ClientCataclysmState.ACTIVE.get(entity.getId());
        if (cast == null) return -1;
        float t = entity.level().getGameTime() - cast.start() + partialTick;
        return t <= StaffCataclysm.END ? Math.max(0, t) : -1;
    }

    /** 0 - обычная поза, 1 - полностью в позе ритуала. */
    public static float weight(float t) {
        return Math.min(smooth(t / StaffCataclysm.BURST), smooth((StaffCataclysm.END - t) / 20F));
    }

    private static float smooth(float x) {
        x = Mth.clamp(x, 0, 1);
        return x * x * (3 - 2 * x);
    }

    public static void apply(HumanoidModel<?> model, LivingEntity entity, float t) {
        float k = weight(t);
        boolean right = entity.getMainArm() == HumanoidArm.RIGHT;
        ModelPart main = right ? model.rightArm : model.leftArm;
        ModelPart off = right ? model.leftArm : model.rightArm;
        float in = right ? 1 : -1; // знак "к середине тела" для главной руки

        // взмахи: тот же наклон, что и у луча (плюс - вправо от игрока)
        float swing = 0;
        float pull = 0;
        if (t > StaffCataclysm.SWEEP && t < StaffCataclysm.FINALE) {
            float s = (t - StaffCataclysm.SWEEP) / (StaffCataclysm.FINALE - StaffCataclysm.SWEEP);
            swing = Mth.sin(s * Mth.TWO_PI);
            pull = Mth.sin(s * Mth.TWO_PI * 2);
        }
        float both = smooth((t - StaffCataclysm.SWEEP + 15) / 15F);          // вторая рука берётся за посох
        float slam = smooth((t - StaffCataclysm.FINALE) / 8F);               // финальный удар вниз
        float shake = Mth.sin(t * 2.7F) * 0.04F;                             // руки дрожат от напряжения

        float armX = Mth.lerp(slam, -2.9F + pull * 0.35F + shake, -0.8F);
        float tilt = swing * 0.6F;
        pose(main, k, armX, 0, in * 0.3F - tilt);
        float offX = Mth.lerp(both, -0.2F, armX + 0.15F);
        float offZ = Mth.lerp(both, -in * 0.35F, -in * 0.55F - tilt);
        pose(off, k, offX, 0, offZ);

        // смотрит вверх, ноги свисают в воздухе
        model.head.xRot = Mth.lerp(k, model.head.xRot, Mth.lerp(slam, -0.6F, 0.2F));
        model.head.zRot = Mth.lerp(k, model.head.zRot, swing * 0.15F);
        model.hat.copyFrom(model.head);
        pose(model.rightLeg, k, 0.25F + pull * 0.15F, 0, 0.08F - tilt * 0.3F);
        pose(model.leftLeg, k, -0.1F - pull * 0.15F, 0, -0.08F - tilt * 0.3F);
    }

    private static void pose(ModelPart part, float k, float x, float y, float z) {
        part.xRot = Mth.lerp(k, part.xRot, x);
        part.yRot = Mth.lerp(k, part.yRot, y);
        part.zRot = Mth.lerp(k, part.zRot, z);
    }
}
