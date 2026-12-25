package net.throwndiscs.client;

import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import net.minecraft.client.resources.PlayerSkin;
import net.minecraft.world.entity.player.Player;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.minecraft.client.renderer.BlockEntityWithoutLevelRenderer;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.ModelEvent;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.client.extensions.common.IClientItemExtensions;
import net.neoforged.neoforge.client.extensions.common.RegisterClientExtensionsEvent;
import net.throwndiscs.ThrownDiscs;
import net.throwndiscs.entity.DroneType;
import net.throwndiscs.registry.ModEntities;
import net.throwndiscs.registry.ModItems;

@EventBusSubscriber(modid = ThrownDiscs.MODID, bus = EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public class ClientSetup {
    @SubscribeEvent
    public static void registerRenderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerEntityRenderer(ModEntities.DISC.get(), DiscRenderer::new);
        event.registerEntityRenderer(ModEntities.PHANTOM_CLONE.get(), PhantomCloneRenderer::new);
        for (DroneType type : DroneType.values()) {
            DroneModels.Spec spec = DroneModels.of(type);
            event.registerEntityRenderer(ModEntities.of(type).get(), context -> new DroneRenderer(context, spec));
        }
    }

    @SubscribeEvent
    public static void registerLayerDefinitions(EntityRenderersEvent.RegisterLayerDefinitions event) {
        for (DroneType type : DroneType.values()) {
            DroneModels.Spec spec = DroneModels.of(type);
            event.registerLayerDefinition(spec.layer(), spec.definition());
        }
    }

    /** Экран FPV-дрона рисуется поверх всего интерфейса (сам проверяет, включён ли режим). */
    @SubscribeEvent
    public static void registerGuiLayers(RegisterGuiLayersEvent event) {
        event.registerAboveAll(DroneOsd.ID, DroneOsd::render);
    }

    @SubscribeEvent
    public static void registerKeys(RegisterKeyMappingsEvent event) {
        event.register(DroneFpv.EXIT_KEY);
    }

    /** Посох Короля рисуется особым рендерером: древко + вставленный блок в голове. */
    @SubscribeEvent
    public static void registerClientExtensions(RegisterClientExtensionsEvent event) {
        event.registerItem(new IClientItemExtensions() {
            private KingStaffRenderer renderer;

            @Override
            public BlockEntityWithoutLevelRenderer getCustomRenderer() {
                if (renderer == null) renderer = new KingStaffRenderer();
                return renderer;
            }
        }, ModItems.KING_STAFF.get());
    }

    /** Модель древка подгружается отдельно (она не привязана ни к какому предмету). */
    @SubscribeEvent
    public static void registerAdditionalModels(ModelEvent.RegisterAdditional event) {
        event.register(KingStaffRenderer.SHAFT_MODEL);
        event.register(PhantomBladesClient.LEFT_MODEL);
        event.register(PhantomBladesClient.RIGHT_MODEL);
    }

    /** Второй клинок в свободной руке у всех игроков (вид от третьего лица). */
    @SubscribeEvent
    public static void addPlayerLayers(EntityRenderersEvent.AddLayers event) {
        for (PlayerSkin.Model skin : event.getSkins()) {
            EntityRenderer<? extends Player> renderer = event.getSkin(skin);
            if (renderer instanceof PlayerRenderer playerRenderer) {
                playerRenderer.addLayer(new PhantomOffhandLayer(playerRenderer));
            }
        }
    }
}
