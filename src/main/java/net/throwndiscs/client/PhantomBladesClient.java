package net.throwndiscs.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.Sheets;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.InteractionHand;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.client.event.RenderHandEvent;
import net.neoforged.neoforge.client.event.RenderPlayerEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import net.throwndiscs.ThrownDiscs;
import net.throwndiscs.item.PhantomBladesItem;
import net.throwndiscs.network.PhantomClonePayload;
import net.throwndiscs.network.PhantomSwingPayload;
import net.throwndiscs.phantom.ClientPhantomState;
import org.joml.Vector3f;

/** Два клинка от первого лица: стойка, удары, двойной крест, следы и послеобразы. */
@EventBusSubscriber(modid = ThrownDiscs.MODID, value = Dist.CLIENT)
public final class PhantomBladesClient {
    public static final ModelResourceLocation LEFT_MODEL = ModelResourceLocation.standalone(
            ResourceLocation.fromNamespaceAndPath(ThrownDiscs.MODID, "item/phantom_blade"));
    public static final ModelResourceLocation RIGHT_MODEL = ModelResourceLocation.standalone(
            ResourceLocation.fromNamespaceAndPath(ThrownDiscs.MODID, "item/phantom_blade_mirror"));

    private static final float SCALE = 0.23F;
    private static final float GRIP_Y = 9.15F / 16.0F; // рукоять модели ниже нуля

    // Кадры: {тик, x, y, z, наклон к центру, поворот Y, наклон X}. Значения для правой стороны, левая зеркальна.
    private static final float[] STANCE = {0, 0.64F, -0.50F, -1.0F, 19, -20, -8};
    private static final float[][] SLASH = {
            STANCE,
            {2.5F, 0.80F, -0.22F, -1.0F, -40, -10, 10},
            {5.0F, -0.02F, -0.38F, -0.95F, 100, -10, -30},
            {7.0F, -0.10F, -0.43F, -0.95F, 112, -10, -30},
            {11.0F, 0.64F, -0.50F, -1.0F, 19, -20, -8}};
    private static final float[][] CROSS = {
            STANCE,
            {3.0F, 0.95F, -0.12F, -1.05F, -62, 0, 0},
            {5.5F, 0.12F, -0.42F, -0.90F, 42, 0, -10},
            {9.0F, 0.09F, -0.44F, -0.90F, 47, 0, -10},
            {14.0F, 0.64F, -0.50F, -1.0F, 19, -20, -8}};

    private PhantomBladesClient() {}

    @SubscribeEvent
    public static void onAttackKey(InputEvent.InteractionKeyMappingTriggered event) {
        LocalPlayer player = Minecraft.getInstance().player;
        if (!event.isAttack() || player == null) return;
        if (player.getMainHandItem().getItem() instanceof PhantomBladesItem) {
            PacketDistributor.sendToServer(new PhantomSwingPayload());
            if (player.isShiftKeyDown()) {
                PacketDistributor.sendToServer(new PhantomClonePayload()); // двойники; обычный удар тоже проходит
            }
        }
    }

    /** Невидимого чужого игрока не рисуем совсем: ни брони, ни оружия, ни ника. */
    @SubscribeEvent
    public static void onRenderPlayer(RenderPlayerEvent.Pre event) {
        if (event.getEntity() != Minecraft.getInstance().player
                && ClientPhantomState.VEILED.contains(event.getEntity().getId())) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void onLogout(ClientPlayerNetworkEvent.LoggingOut event) {
        ClientPhantomState.clear();
    }

    @SubscribeEvent
    public static void onRenderHand(RenderHandEvent event) {
        LocalPlayer player = Minecraft.getInstance().player;
        if (player == null) return;
        if (event.getHand() == InteractionHand.OFF_HAND) {
            // свободная рука занята вторым клинком
            if (player.getMainHandItem().getItem() instanceof PhantomBladesItem && event.getItemStack().isEmpty()) {
                event.setCanceled(true);
            }
            return;
        }
        if (!(event.getItemStack().getItem() instanceof PhantomBladesItem)) return;
        event.setCanceled(true);

        int side = player.getMainArm() == HumanoidArm.RIGHT ? 1 : -1;
        boolean dual = player.getOffhandItem().isEmpty();
        float alpha = ClientPhantomState.VEILED.contains(player.getId()) ? 0.35F : 1.0F;
        float time = player.tickCount + event.getPartialTick();

        float[][] track = null;
        float age = 0;
        int move = -1;
        ClientPhantomState.Anim anim = ClientPhantomState.ANIMS.get(player.getId());
        if (anim != null) {
            float a = player.level().getGameTime() - anim.start() + event.getPartialTick();
            float[][] t = anim.move() == 2 ? CROSS : SLASH;
            if (a >= 0 && a < t[t.length - 1][0]) {
                track = t;
                age = a;
                move = anim.move();
            }
        }

        PoseStack pose = event.getPoseStack();
        MultiBufferSource buffers = event.getMultiBufferSource();
        float equip = event.getEquipProgress() * 0.6F;
        boolean mainMoves = track != null && (move == 0 || move == 2 || !dual);
        boolean offMoves = track != null && dual && (move == 1 || move == 2);

        blade(pose, buffers, event.getPackedLight(), side, mainMoves ? track : null, age, time, equip, alpha);
        if (dual) {
            blade(pose, buffers, event.getPackedLight(), -side, offMoves ? track : null, age, time, equip, alpha);
        }
    }

    private static void blade(PoseStack pose, MultiBufferSource buffers, int light, int side, float[][] track,
                              float age, float time, float equip, float alpha) {
        ModelResourceLocation model = side > 0 ? RIGHT_MODEL : LEFT_MODEL;
        draw(pose, buffers, light, model, side, track == null ? STANCE : sample(track, age), time, equip, alpha);
        if (track == null) return;
        float end = track[track.length - 1][0];
        if (age < 1.0F || age > end - 4.0F) return;
        // послеобразы
        for (int i = 1; i <= 2; i++) {
            draw(pose, buffers, light, model, side, sample(track, Math.max(0, age - i * 1.2F)), time, equip,
                    alpha * 0.22F / i);
        }
        trail(pose, buffers, side, track, age, time, equip, alpha);
    }

    private static float[] sample(float[][] track, float age) {
        for (int i = 1; i < track.length; i++) {
            if (age <= track[i][0]) {
                float[] a = track[i - 1];
                float[] b = track[i];
                float k = Mth.clamp((age - a[0]) / (b[0] - a[0]), 0.0F, 1.0F);
                k = k * k * (3.0F - 2.0F * k);
                float[] out = new float[a.length];
                for (int j = 0; j < a.length; j++) out[j] = Mth.lerp(k, a[j], b[j]);
                return out;
            }
        }
        return track[track.length - 1];
    }

    private static void transform(PoseStack pose, int side, float[] f, float time, float equip) {
        float bob = Mth.sin(time * 0.08F + side) * 0.008F;
        pose.translate(side * f[1], f[2] + bob - equip, f[3]);
        pose.mulPose(Axis.ZP.rotationDegrees(side * f[4]));
        pose.mulPose(Axis.YP.rotationDegrees(side * f[5]));
        pose.mulPose(Axis.XP.rotationDegrees(f[6]));
        pose.scale(SCALE, SCALE, SCALE);
        pose.translate(-0.5F, GRIP_Y, -0.5F);
    }

    private static void draw(PoseStack pose, MultiBufferSource buffers, int light, ModelResourceLocation location,
                             int side, float[] frame, float time, float equip, float alpha) {
        BakedModel model = Minecraft.getInstance().getModelManager().getModel(location);
        VertexConsumer out = buffers.getBuffer(alpha < 1.0F ? Sheets.translucentCullBlockSheet() : Sheets.cutoutBlockSheet());
        pose.pushPose();
        transform(pose, side, frame, time, equip);
        RandomSource random = RandomSource.create(42L);
        for (Direction direction : Direction.values()) {
            quads(pose, out, model.getQuads(null, direction, random), light, alpha);
        }
        quads(pose, out, model.getQuads(null, null, random), light, alpha);
        pose.popPose();
    }

    private static void quads(PoseStack pose, VertexConsumer out, List<BakedQuad> quads, int light, float alpha) {
        for (BakedQuad quad : quads) {
            out.putBulkData(pose.last(), quad, 1.0F, 1.0F, 1.0F, alpha, light, OverlayTexture.NO_OVERLAY);
        }
    }

    /** Лента за остриём: снаружи голубая, внутри фиолетовая, гаснет к хвосту. */
    private static void trail(PoseStack pose, MultiBufferSource buffers, int side, float[][] track, float age,
                              float time, float equip, float alpha) {
        int steps = 12;
        float span = 3.5F; // тиков
        Vector3f[] tip = new Vector3f[steps + 1];
        Vector3f[] mid = new Vector3f[steps + 1];
        Vector3f[] low = new Vector3f[steps + 1];
        float tipX = (side > 0 ? 13.0F : 3.0F) / 16.0F;
        for (int i = 0; i <= steps; i++) {
            float[] f = sample(track, Math.max(0, age - span * i / steps));
            pose.pushPose();
            transform(pose, side, f, time, equip);
            tip[i] = pose.last().pose().transformPosition(new Vector3f(tipX, 29.0F / 16.0F, 0.5F));
            mid[i] = pose.last().pose().transformPosition(new Vector3f(0.5F, 22.0F / 16.0F, 0.5F));
            low[i] = pose.last().pose().transformPosition(new Vector3f(0.5F, 13.0F / 16.0F, 0.5F));
            pose.popPose();
        }
        VertexConsumer out = buffers.getBuffer(RenderType.lightning());
        for (int i = 0; i < steps; i++) {
            float a = alpha * 0.65F * (1.0F - (float) i / steps);
            ribbon(out, tip[i], tip[i + 1], mid[i + 1], mid[i], 0x58C8F0, a);
            ribbon(out, mid[i], mid[i + 1], low[i + 1], low[i], 0x7A3CE0, a * 0.8F);
        }
    }

    private static void ribbon(VertexConsumer out, Vector3f a, Vector3f b, Vector3f c, Vector3f d, int rgb, float alpha) {
        int r = rgb >> 16 & 255;
        int g = rgb >> 8 & 255;
        int bl = rgb & 255;
        int al = (int) (alpha * 255);
        // обе стороны, чтобы лента не пропадала при развороте
        for (Vector3f v : new Vector3f[] {a, b, c, d, d, c, b, a}) {
            out.addVertex(v.x(), v.y(), v.z()).setColor(r, g, bl, al);
        }
    }
}
