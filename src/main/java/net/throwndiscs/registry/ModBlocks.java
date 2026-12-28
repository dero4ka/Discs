package net.throwndiscs.registry;

import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.throwndiscs.ThrownDiscs;

/** Творческая трава: обычная и объединённая. Молнии и градиент заданы в models/block/*.json. */
public class ModBlocks {
    public static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(ThrownDiscs.MODID);

    public static final DeferredBlock<Block> CREATIVE_GRASS = grass("creative_grass");
    public static final DeferredBlock<Block> FUSED_CREATIVE_GRASS = grass("fused_creative_grass");

    private static DeferredBlock<Block> grass(String name) {
        DeferredBlock<Block> block = BLOCKS.registerSimpleBlock(name, BlockBehaviour.Properties.of()
                .mapColor(MapColor.GRASS).strength(0.6F).sound(SoundType.GRASS));
        ModItems.ITEMS.registerSimpleBlockItem(block);
        return block;
    }
}
