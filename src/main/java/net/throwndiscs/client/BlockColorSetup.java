package net.throwndiscs.client;

import net.minecraft.client.renderer.BiomeColors;
import net.minecraft.world.level.GrassColor;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterColorHandlersEvent;
import net.throwndiscs.ThrownDiscs;
import net.throwndiscs.registry.ModBlocks;

/** Окраска травы по биому, как у обычного дёрна. */
@EventBusSubscriber(modid = ThrownDiscs.MODID, bus = EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public class BlockColorSetup {
    @SubscribeEvent
    public static void blocks(RegisterColorHandlersEvent.Block event) {
        event.register((state, level, pos, tint) -> level != null && pos != null
                        ? BiomeColors.getAverageGrassColor(level, pos)
                        : GrassColor.getDefaultColor(),
                ModBlocks.CREATIVE_GRASS.get(), ModBlocks.FUSED_CREATIVE_GRASS.get());
    }

    @SubscribeEvent
    public static void items(RegisterColorHandlersEvent.Item event) {
        event.register((stack, tint) -> GrassColor.getDefaultColor(),
                ModBlocks.CREATIVE_GRASS.get(), ModBlocks.FUSED_CREATIVE_GRASS.get());
    }
}
