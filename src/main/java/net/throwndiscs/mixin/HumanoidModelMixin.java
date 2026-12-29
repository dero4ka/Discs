package net.throwndiscs.mixin;

import net.minecraft.client.model.HumanoidModel;
import net.minecraft.world.entity.LivingEntity;
import net.throwndiscs.client.CataclysmPose;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Поверх обычной анимации ставит позу "Раскола небес". Рукава и броня повторяют её сами. */
@Mixin(HumanoidModel.class)
public abstract class HumanoidModelMixin {
    @Inject(method = "setupAnim(Lnet/minecraft/world/entity/LivingEntity;FFFFF)V", at = @At("TAIL"))
    private void throwndiscs$cataclysmPose(LivingEntity entity, float limbSwing, float limbSwingAmount,
                                           float ageInTicks, float netHeadYaw, float headPitch, CallbackInfo ci) {
        float t = CataclysmPose.age(entity, ageInTicks - entity.tickCount);
        if (t >= 0) CataclysmPose.apply((HumanoidModel<?>) (Object) this, entity, t);
    }
}
