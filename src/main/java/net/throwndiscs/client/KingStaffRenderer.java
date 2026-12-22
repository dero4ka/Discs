package net.throwndiscs.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.BlockEntityWithoutLevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.Sheets;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockState;
import net.throwndiscs.ThrownDiscs;
import net.throwndiscs.item.KingStaffItem;

/**
 * Рисует Посох Короля: древко (модель item/king_staff_shaft.json) и в голове - вставленный блок, любой, какой есть.
 * Сам предмет king_staff.json - заглушка "builtin/entity", в нём только позы для рук, GUI и т.д.
 */
public class KingStaffRenderer extends BlockEntityWithoutLevelRenderer {
    public static final ResourceLocation SHAFT = ResourceLocation.fromNamespaceAndPath(ThrownDiscs.MODID, "item/king_staff_shaft");
    public static final ModelResourceLocation SHAFT_MODEL = ModelResourceLocation.standalone(SHAFT);

    public KingStaffRenderer() {
        super(Minecraft.getInstance().getBlockEntityRenderDispatcher(), Minecraft.getInstance().getEntityModels());
    }

    @Override
    public void renderByItem(ItemStack stack, ItemDisplayContext context, PoseStack pose, MultiBufferSource buffer,
                             int light, int overlay) {
        Minecraft mc = Minecraft.getInstance();
        try { // древко
            BakedModel shaft = mc.getModelManager().getModel(SHAFT_MODEL);
            VertexConsumer consumer = buffer.getBuffer(Sheets.cutoutBlockSheet());
            mc.getItemRenderer().renderModelLists(shaft, stack, light, overlay, pose, consumer);
        } catch (Throwable ignored) {
        }
        Block block = KingStaffItem.getBlock(stack);
        if (block == Blocks.AIR) return;
        // блок размером 8 пикселей между плечами скобы, прижат к её вертикальной планке
        pose.pushPose();
        try {
            pose.translate(3.0F / 16.0F, 20.2F / 16.0F, 4.0F / 16.0F);
            pose.scale(0.5F, 0.5F, 0.5F);
            BlockState state = block.defaultBlockState();
            if (state.getRenderShape() == RenderShape.MODEL) {
                mc.getBlockRenderer().renderSingleBlock(state, pose, buffer, light, overlay);
            } else { // сундуки, головы и прочее, что рисуется не моделью блока: рисуем как предмет
                mc.getItemRenderer().renderStatic(new ItemStack(block), ItemDisplayContext.FIXED, light, overlay,
                        pose, buffer, mc.level, 0);
            }
        } catch (Throwable ignored) {
        } finally {
            pose.popPose();
        }
    }
}
