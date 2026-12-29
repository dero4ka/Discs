package net.throwndiscs.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.layers.ItemInHandLayer;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.throwndiscs.client.CataclysmPose;
import net.throwndiscs.item.KingStaffItem;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Поворачивает посох вдоль поднятой руки, чтобы он смотрел в небо, а не за спину. */
@Mixin(ItemInHandLayer.class)
public abstract class ItemInHandLayerMixin {
    @Inject(method = "renderArmWithItem", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/ItemInHandRenderer;renderItem(Lnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/item/ItemDisplayContext;ZLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V"))
    private void throwndiscs$raiseStaff(LivingEntity entity, ItemStack stack, ItemDisplayContext context,
                                        HumanoidArm arm, PoseStack pose, MultiBufferSource buffer, int light,
                                        CallbackInfo ci) {
        if (arm != entity.getMainArm() || !(stack.getItem() instanceof KingStaffItem)) return;
        float t = CataclysmPose.age(entity, Minecraft.getInstance().getTimer().getGameTimeDeltaPartialTick(false));
        if (t >= 0) pose.mulPose(Axis.XP.rotationDegrees(-90 * CataclysmPose.weight(t)));
    }
}
