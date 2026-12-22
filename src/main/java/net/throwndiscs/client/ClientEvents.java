package net.throwndiscs.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.client.event.RenderHandEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import net.throwndiscs.ThrownDiscs;
import net.throwndiscs.entity.DiscEntity;
import net.throwndiscs.item.BattleAxeItem;
import net.throwndiscs.item.SunBlessingItem;
import net.throwndiscs.network.SunCastPayload;
import net.throwndiscs.network.GrapplePayload;
import net.throwndiscs.registry.ModEnchantments;

@EventBusSubscriber(modid = ThrownDiscs.MODID, value = Dist.CLIENT)
public class ClientEvents {
    /** Shift+ПКМ пустой рукой в воздух: сервер о таком клике не узнает сам, поэтому шлём пакет. */
    @SubscribeEvent
    public static void onRightClickEmpty(PlayerInteractEvent.RightClickEmpty event) {
        if (event.getHand() == InteractionHand.MAIN_HAND
                && event.getEntity().isShiftKeyDown() && event.getItemStack().isEmpty()) {
            PacketDistributor.sendToServer(new GrapplePayload());
        }
    }

    /** ЛКМ с Благословением Солнца (в воздух, по блоку или мобу): способность вместо обычного удара. */
    @SubscribeEvent
    public static void onAttackKey(InputEvent.InteractionKeyMappingTriggered event) {
        LocalPlayer player = Minecraft.getInstance().player;
        if (!event.isAttack() || player == null) return;
        if (!(player.getMainHandItem().getItem() instanceof SunBlessingItem)) return;
        PacketDistributor.sendToServer(new SunCastPayload(0));
        event.setCanceled(true);
        event.setSwingHand(true);
    }

    /** То же при наведении на блок: если в полёте свой диск с Крюком - тянемся, а блок не открываем. */
    @SubscribeEvent
    public static void onRightClickBlock(PlayerInteractEvent.RightClickBlock event) {
        if (!event.getLevel().isClientSide()) return;
        if (event.getHand() != InteractionHand.MAIN_HAND) return;
        Player player = event.getEntity();
        if (player.isShiftKeyDown() && event.getItemStack().isEmpty() && hasGrappleDisc(player)) {
            PacketDistributor.sendToServer(new GrapplePayload());
            event.setCanceled(true);
        }
    }

    private static boolean hasGrappleDisc(Player player) {
        for (DiscEntity d : player.level().getEntitiesOfClass(DiscEntity.class,
                player.getBoundingBox().inflate(128.0), e -> e.getOwner() == player)) {
            if (ModEnchantments.level(player.level(), d.getItem(), ModEnchantments.GRAPPLE) > 0) return true;
        }
        return false;
    }

    // ---- секира: плавное выдвижение вперёд при зажатой ПКМ (только смещение, чтобы легко откатить для второй руки)
    private static float appliedY = 0F;
    private static float appliedZ = 0F;
    private static final int EXTEND_TICKS = 10;

    @SubscribeEvent
    public static void onRenderHand(RenderHandEvent event) {
        PoseStack ps = event.getPoseStack();
        if (event.getHand() == InteractionHand.OFF_HAND) {
            if (appliedY != 0F || appliedZ != 0F) {
                ps.translate(0.0F, -appliedY, -appliedZ);
                appliedY = 0F;
                appliedZ = 0F;
            }
            return;
        }
        appliedY = 0F;
        appliedZ = 0F;
        if (!(event.getItemStack().getItem() instanceof BattleAxeItem)) return;
        LocalPlayer player = Minecraft.getInstance().player;
        if (player == null || !player.isUsingItem() || player.getUsedItemHand() != InteractionHand.MAIN_HAND) return;

        float t = Math.min(1.0F, (player.getTicksUsingItem() + event.getPartialTick()) / EXTEND_TICKS);
        float ease = t * t * (3.0F - 2.0F * t); // плавное начало и конец
        float dz = -0.75F * ease;               // вперёд
        float dy = 0.05F * ease;                // и чуть вверх, к линии взгляда
        ps.translate(0.0F, dy, dz);
        appliedY = dy;
        appliedZ = dz;
    }
}
