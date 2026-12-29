package net.throwndiscs.network;

import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;
import net.throwndiscs.GrappleEvents;
import net.throwndiscs.ThrownDiscs;
import net.throwndiscs.client.ClientBlast;
import net.throwndiscs.client.DroneFpv;
import net.throwndiscs.dome.ClientDomeState;
import net.throwndiscs.entity.DroneEntity;
import net.throwndiscs.item.DroneRemoteItem;
import net.throwndiscs.item.KingStaffItem;
import net.throwndiscs.locator.ClientLocatorState;
import net.throwndiscs.locator.LocatorServer;
import net.throwndiscs.phantom.ClientPhantomState;
import net.throwndiscs.phantom.PhantomEvents;
import net.throwndiscs.item.SunBlessingItem;
import net.throwndiscs.staff.ClientBeamState;
import net.throwndiscs.staff.ClientCataclysmState;
import net.throwndiscs.staff.StaffCataclysm;
import net.throwndiscs.staff.StaffBeam;
import net.throwndiscs.sun.ClientSunState;
import net.throwndiscs.sun.SunAbilities;

@EventBusSubscriber(modid = ThrownDiscs.MODID, bus = EventBusSubscriber.Bus.MOD)
public class ModNetwork {
    @SubscribeEvent
    public static void register(RegisterPayloadHandlersEvent event) {
        PayloadRegistrar registrar = event.registrar("1");
        registrar.playToServer(GrapplePayload.TYPE, GrapplePayload.STREAM_CODEC, (payload, context) ->
                context.enqueueWork(() -> {
                    if (context.player() instanceof ServerPlayer player) {
                        GrappleEvents.activate(player);
                    }
                }));
        // Попадание в купол: клиенты рядом запускают волну по сфере (ClientDomeState не использует клиентских классов)
        registrar.playToClient(DomeHitPayload.TYPE, DomeHitPayload.STREAM_CODEC, (payload, context) ->
                context.enqueueWork(() -> ClientDomeState.addHit(payload.entityId(),
                        payload.dx(), payload.dy(), payload.dz(), context.player().level().getGameTime())));
        // Сам купол: эффекты чужих игроков клиент не получает, поэтому сервер сообщает о куполе отдельно
        registrar.playToClient(DomeSyncPayload.TYPE, DomeSyncPayload.STREAM_CODEC, (payload, context) ->
                context.enqueueWork(() -> ClientDomeState.sync(payload.entityId(), payload.remaining(),
                        context.player().level().getGameTime())));
        // FPV-дрон: ввод пилота (клиент -> сервер) и начало/конец управления (сервер -> клиент)
        registrar.playToServer(DroneInputPayload.TYPE, DroneInputPayload.STREAM_CODEC, (payload, context) ->
                context.enqueueWork(() -> {
                    if (context.player() instanceof ServerPlayer player) {
                        DroneEntity drone = DroneEntity.registered(player.getUUID());
                        if (drone != null && drone.isControlled() && drone.level() == player.level()) {
                            drone.applyInput(payload.forward(), payload.strafe(), payload.vertical(),
                                    payload.yaw(), payload.pitch(),
                                    (payload.flags() & DroneInputPayload.FLAG_DETONATE) != 0,
                                    (payload.flags() & DroneInputPayload.FLAG_EXIT) != 0);
                        }
                    }
                }));
        registrar.playToClient(DroneStatePayload.TYPE, DroneStatePayload.STREAM_CODEC, (payload, context) ->
                context.enqueueWork(() -> DroneFpv.onState(payload)));
        registrar.playToClient(DroneBlastPayload.TYPE, DroneBlastPayload.STREAM_CODEC, (payload, context) ->
                context.enqueueWork(() -> ClientBlast.add(payload)));
        registrar.playToServer(DroneMenuPayload.TYPE, DroneMenuPayload.STREAM_CODEC, (payload, context) ->
                context.enqueueWork(() -> {
                    if (context.player() instanceof ServerPlayer player) {
                        DroneRemoteItem.handleMenu(player, payload.action(), payload.typeIndex());
                    }
                }));
        // Фантомные клинки: взмах (клиент -> сервер), невидимость и анимация (сервер -> клиент)
        registrar.playToServer(PhantomSwingPayload.TYPE, PhantomSwingPayload.STREAM_CODEC, (payload, context) ->
                context.enqueueWork(() -> {
                    if (context.player() instanceof ServerPlayer player) {
                        PhantomEvents.handleSwing(player);
                    }
                }));
        registrar.playToServer(PhantomClonePayload.TYPE, PhantomClonePayload.STREAM_CODEC, (payload, context) ->
                context.enqueueWork(() -> {
                    if (context.player() instanceof ServerPlayer player) {
                        PhantomEvents.summonClones(player);
                    }
                }));
        registrar.playToClient(PhantomStatePayload.TYPE, PhantomStatePayload.STREAM_CODEC, (payload, context) ->
                context.enqueueWork(() -> ClientPhantomState.accept(payload, context.player().level().getGameTime())));
        // Благословение Солнца: ЛКМ (клиент -> сервер) и эффекты (сервер -> клиент)
        registrar.playToServer(SunCastPayload.TYPE, SunCastPayload.STREAM_CODEC, (payload, context) ->
                context.enqueueWork(() -> {
                    if (context.player() instanceof ServerPlayer player
                            && player.getMainHandItem().getItem() instanceof SunBlessingItem) {
                        SunAbilities.cast(player, player.isShiftKeyDown() ? SunAbilities.CROWN : SunAbilities.BEAM);
                    }
                }));
        registrar.playToClient(SunFxPayload.TYPE, SunFxPayload.STREAM_CODEC, (payload, context) ->
                context.enqueueWork(() -> ClientSunState.add(payload, context.player().level().getGameTime())));
        registrar.playToServer(StaffCommandPayload.TYPE, StaffCommandPayload.STREAM_CODEC, (payload, context) ->
                context.enqueueWork(() -> {
                    if (context.player() instanceof ServerPlayer player) {
                        KingStaffItem.handleScreen(player, payload.action(), payload.command());
                    }
                }));
        // Локатор игроков: запрос открытого экрана (клиент -> сервер) и список игроков (сервер -> клиент)
        registrar.playToServer(LocatorRequestPayload.TYPE, LocatorRequestPayload.STREAM_CODEC, (payload, context) ->
                context.enqueueWork(() -> {
                    if (context.player() instanceof ServerPlayer player) {
                        LocatorServer.handleRequest(player);
                    }
                }));
        registrar.playToClient(LocatorDataPayload.TYPE, LocatorDataPayload.STREAM_CODEC, (payload, context) ->
                context.enqueueWork(() -> ClientLocatorState.accept(payload)));
        // "Раскол небес": в обе стороны один пакет
        registrar.playBidirectional(CataclysmPayload.TYPE, CataclysmPayload.STREAM_CODEC,
                new net.neoforged.neoforge.network.handling.DirectionalPayloadHandler<>(
                        (payload, context) -> context.enqueueWork(() -> {
                            ClientCataclysmState.accept(payload, context.player().level());
                        }),
                        (payload, context) -> context.enqueueWork(() -> {
                            if (context.player() instanceof ServerPlayer player) {
                                StaffCataclysm.start(player);
                            }
                        })));
        registrar.playToServer(StaffAbilityPayload.TYPE, StaffAbilityPayload.STREAM_CODEC, (payload, context) ->
                context.enqueueWork(() -> {
                    if (context.player() instanceof ServerPlayer player) {
                        net.throwndiscs.staff.StaffExtras.use(player, payload.ability());
                    }
                }));
        // Белый луч посоха: ЛКМ зажата (клиент -> сервер) и отрисовка (сервер -> клиент)
        registrar.playToServer(StaffBeamInputPayload.TYPE, StaffBeamInputPayload.STREAM_CODEC, (payload, context) ->
                context.enqueueWork(() -> {
                    if (context.player() instanceof ServerPlayer player) {
                        StaffBeam.fire(player);
                    }
                }));
        registrar.playToClient(StaffBeamPayload.TYPE, StaffBeamPayload.STREAM_CODEC, (payload, context) ->
                context.enqueueWork(() -> ClientBeamState.ACTIVE.put(payload.entityId(),
                        context.player().level().getGameTime() + 3)));
    }
}
