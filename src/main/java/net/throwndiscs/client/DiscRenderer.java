package net.throwndiscs.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.ItemRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemDisplayContext;
import net.throwndiscs.entity.DiscEntity;

/** Рисует диск лежащим горизонтально и вращающимся вокруг своей оси. */
public class DiscRenderer extends EntityRenderer<DiscEntity> {
    private final ItemRenderer itemRenderer;

    public DiscRenderer(EntityRendererProvider.Context context) {
        super(context);
        this.itemRenderer = context.getItemRenderer();
    }

    @Override
    public void render(DiscEntity entity, float yaw, float partialTick, PoseStack pose,
                       MultiBufferSource buffer, int light) {
        pose.pushPose();
        pose.translate(0.0, entity.getBbHeight() / 2.0, 0.0);
        pose.mulPose(Axis.YP.rotationDegrees(Mth.lerp(partialTick, entity.yRotO, entity.getYRot()) - 90.0F));
        pose.mulPose(Axis.XP.rotationDegrees(90.0F));                                   // лежит плашмя
        pose.mulPose(Axis.ZP.rotationDegrees((entity.tickCount + partialTick) * 45.0F)); // вращение
        pose.scale(1.3F, 1.3F, 1.3F);
        itemRenderer.renderStatic(entity.getItem(), ItemDisplayContext.FIXED, light,
                OverlayTexture.NO_OVERLAY, pose, buffer, entity.level(), entity.getId());
        pose.popPose();
        super.render(entity, yaw, partialTick, pose, buffer, light);
    }

    @Override
    public ResourceLocation getTextureLocation(DiscEntity entity) {
        return TextureAtlas.LOCATION_BLOCKS;
    }
}
