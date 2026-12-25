package net.throwndiscs.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import java.util.UUID;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.HumanoidArmorModel;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.layers.HumanoidArmorLayer;
import net.minecraft.client.renderer.entity.layers.ItemInHandLayer;
import net.minecraft.client.resources.DefaultPlayerSkin;
import net.minecraft.client.resources.PlayerSkin;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.throwndiscs.entity.PhantomCloneEntity;
import org.joml.Matrix4f;

/** Двойник: полупрозрачная копия хозяина (его скин и броня) с двумя клинками, выходящая из разлома. */
public class PhantomCloneRenderer extends LivingEntityRenderer<PhantomCloneEntity, PlayerModel<PhantomCloneEntity>> {
    private final PlayerModel<PhantomCloneEntity> wide;
    private final PlayerModel<PhantomCloneEntity> slim;

    public PhantomCloneRenderer(EntityRendererProvider.Context context) {
        super(context, new PlayerModel<>(context.bakeLayer(ModelLayers.PLAYER), false), 0.5F);
        this.wide = this.model;
        this.slim = new PlayerModel<>(context.bakeLayer(ModelLayers.PLAYER_SLIM), true);
        addLayer(new HumanoidArmorLayer<PhantomCloneEntity, PlayerModel<PhantomCloneEntity>, HumanoidArmorModel<PhantomCloneEntity>>(
                this,
                new HumanoidArmorModel<>(context.bakeLayer(ModelLayers.PLAYER_INNER_ARMOR)),
                new HumanoidArmorModel<>(context.bakeLayer(ModelLayers.PLAYER_OUTER_ARMOR)),
                context.getModelManager()));
        addLayer(new ItemInHandLayer<>(this, context.getItemInHandRenderer()));
    }

    private static PlayerSkin skin(PhantomCloneEntity clone) {
        UUID owner = clone.getOwnerId();
        ClientPacketListener connection = Minecraft.getInstance().getConnection();
        PlayerInfo info = owner == null || connection == null ? null : connection.getPlayerInfo(owner);
        return info != null ? info.getSkin() : DefaultPlayerSkin.get(owner != null ? owner : clone.getUUID());
    }

    @Override
    public ResourceLocation getTextureLocation(PhantomCloneEntity clone) {
        return skin(clone).texture();
    }

    @Override
    public void render(PhantomCloneEntity clone, float yaw, float partialTick, PoseStack pose,
                       MultiBufferSource buffers, int light) {
        this.model = skin(clone).model() == PlayerSkin.Model.SLIM ? slim : wide;
        this.model.rightArmPose = HumanoidModel.ArmPose.ITEM;
        this.model.leftArmPose = HumanoidModel.ArmPose.ITEM;
        float age = clone.tickCount + partialTick;
        float appear = Mth.clamp(age / PhantomCloneEntity.EMERGE_TICKS, 0.0F, 1.0F);
        float leave = Mth.clamp((PhantomCloneEntity.LIFETIME - age) / 20.0F, 0.0F, 1.0F);
        float alpha = 0.75F * appear * leave;

        rift(pose, buffers, age);
        RenderType body = RenderType.entityTranslucent(getTextureLocation(clone));
        MultiBufferSource ghost = type -> type == body ? new Ghost(buffers.getBuffer(type), alpha) : buffers.getBuffer(type);
        super.render(clone, yaw, partialTick, pose, ghost, LightTexture.FULL_BRIGHT);
    }

    @Override
    protected RenderType getRenderType(PhantomCloneEntity clone, boolean visible, boolean translucent, boolean glowing) {
        return RenderType.entityTranslucent(getTextureLocation(clone));
    }

    @Override
    protected void scale(PhantomCloneEntity clone, PoseStack pose, float partialTick) {
        float k = Mth.clamp((clone.tickCount + partialTick) / PhantomCloneEntity.EMERGE_TICKS, 0.0F, 1.0F);
        float ease = k * k * (3.0F - 2.0F * k);
        float width = 0.9375F * (0.05F + 0.95F * ease);
        pose.scale(width, 0.9375F * (1.4F - 0.4F * ease), width); // из узкой щели в полный рост
    }

    @Override
    protected boolean shouldShowName(PhantomCloneEntity clone) {
        return false;
    }

    /** Разлом в пустоту: светящийся вертикальный ромб, раскрывается и схлопывается. */
    private static void rift(PoseStack pose, MultiBufferSource buffers, float age) {
        float t = age / (PhantomCloneEntity.EMERGE_TICKS + 8.0F);
        if (t >= 1.0F) return;
        float open = Mth.sin(t * Mth.PI);
        pose.pushPose();
        pose.translate(0.0F, 1.0F, 0.0F);
        pose.mulPose(Axis.YP.rotationDegrees(-Minecraft.getInstance().gameRenderer.getMainCamera().getYRot()));
        Matrix4f matrix = pose.last().pose();
        VertexConsumer out = buffers.getBuffer(RenderType.lightning());
        diamond(out, matrix, 0.75F * open, 1.5F * open, 122, 60, 224, (int) (150 * open));
        diamond(out, matrix, 0.34F * open, 1.2F * open, 88, 200, 240, (int) (190 * open));
        diamond(out, matrix, 0.09F * open, 1.0F * open, 240, 238, 255, (int) (230 * open));
        pose.popPose();
    }

    private static void diamond(VertexConsumer out, Matrix4f m, float w, float h, int r, int g, int b, int a) {
        float[][] points = {{0, -h}, {w, 0}, {0, h}, {-w, 0}, {-w, 0}, {0, h}, {w, 0}, {0, -h}}; // обе стороны
        for (float[] p : points) {
            out.addVertex(m, p[0], p[1], 0.0F).setColor(r, g, b, a);
        }
    }

    /** Обёртка вершин: фиолетовый оттенок и своя прозрачность. */
    private record Ghost(VertexConsumer out, float alpha) implements VertexConsumer {
        @Override
        public VertexConsumer addVertex(float x, float y, float z) {
            out.addVertex(x, y, z);
            return this;
        }

        @Override
        public VertexConsumer setColor(int r, int g, int b, int a) {
            out.setColor((int) (r * 0.72F), (int) (g * 0.66F), b, (int) (a * alpha));
            return this;
        }

        @Override
        public VertexConsumer setUv(float u, float v) {
            out.setUv(u, v);
            return this;
        }

        @Override
        public VertexConsumer setUv1(int u, int v) {
            out.setUv1(u, v);
            return this;
        }

        @Override
        public VertexConsumer setUv2(int u, int v) {
            out.setUv2(u, v);
            return this;
        }

        @Override
        public VertexConsumer setNormal(float x, float y, float z) {
            out.setNormal(x, y, z);
            return this;
        }
    }
}
