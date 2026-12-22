package net.throwndiscs.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.throwndiscs.entity.DroneEntity;

/**
 * Рисует дрон любого вида (модель берётся из DroneModels): корпус по курсу, наклон по движению
 * (у самолётов - по наклону полёта и крен в виражах), винты вращаются, пока дроном управляют.
 */
public class DroneRenderer extends EntityRenderer<DroneEntity> {
    private final DroneModels.Spec spec;
    private final ModelPart root;
    private final ModelPart[] props;
    private final ModelPart[] pushers;

    public DroneRenderer(EntityRendererProvider.Context context, DroneModels.Spec spec) {
        super(context);
        this.spec = spec;
        this.root = context.bakeLayer(spec.layer());
        this.props = new ModelPart[spec.props()];
        for (int i = 0; i < props.length; i++) {
            props[i] = root.getChild("prop_" + i);
        }
        this.pushers = new ModelPart[spec.pushers()];
        for (int i = 0; i < pushers.length; i++) {
            pushers[i] = root.getChild("pusher_" + i);
        }
        this.shadowRadius = 0.3F;
    }

    @Override
    public void render(DroneEntity drone, float entityYaw, float partialTick, PoseStack pose,
                       MultiBufferSource buffer, int light) {
        boolean plane = drone.getDroneType().isPlane();
        float pitch = plane ? Mth.lerp(partialTick, drone.viewPitchO, drone.viewPitch)
                : Mth.lerp(partialTick, drone.leanPitchO, drone.leanPitch);
        pose.pushPose();
        pose.translate(0.0, spec.feetPx() * spec.scale() / 16.0F + 0.02F, 0.0);
        pose.mulPose(Axis.YP.rotationDegrees(-Mth.rotLerp(partialTick, drone.viewYawO, drone.viewYaw)));
        pose.mulPose(Axis.XP.rotationDegrees(pitch));
        pose.mulPose(Axis.ZP.rotationDegrees(Mth.lerp(partialTick, drone.leanRollO, drone.leanRoll)));
        pose.mulPose(Axis.ZP.rotationDegrees(180.0F)); // модель задана "вниз головой" (ось Y вниз), как у ванильных мобов
        pose.scale(spec.scale(), spec.scale(), spec.scale());

        float spin = (float) Math.toRadians(Mth.lerp(partialTick, drone.propSpinO, drone.propSpin));
        for (int i = 0; i < props.length; i++) {
            props[i].yRot = (i % 2 == 0) ? spin : -spin; // соседние винты крутятся в разные стороны
        }
        for (int i = 0; i < pushers.length; i++) {
            pushers[i].zRot = (i % 2 == 0) ? spin * 1.3F : -spin * 1.3F;
        }
        VertexConsumer consumer = buffer.getBuffer(RenderType.entityCutoutNoCull(spec.texture()));
        root.render(pose, consumer, light, OverlayTexture.NO_OVERLAY);
        pose.popPose();
        super.render(drone, entityYaw, partialTick, pose, buffer, light);
    }

    @Override
    public ResourceLocation getTextureLocation(DroneEntity drone) {
        return spec.texture();
    }
}
