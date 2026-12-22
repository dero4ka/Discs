package net.throwndiscs.client;

import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.resources.ResourceLocation;
import net.throwndiscs.ThrownDiscs;

/**
 * Модель FPV-дрона (квадрокоптер): карбоновая рама с золотыми стойками, X-образные лучи, 4 мотора с колоколами,
 * 3-лопастные винты (вращаются, см. DroneRenderer), стек электроники, аккумулятор с ремнями и XT60, камера спереди, антенна.
 * Файл сгенерирован скриптом вместе с текстурой textures/entity/drone.png: править размеры руками неудобно,
 * проще попросить перегенерировать. Координаты в пикселях (16 = 1 блок), +z - перед (камера), +x - правая сторона.
 */
public class DroneModel {
    public static final ModelLayerLocation LAYER =
            new ModelLayerLocation(ResourceLocation.fromNamespaceAndPath(ThrownDiscs.MODID, "drone"), "main");
    public static final int PROP_COUNT = 4;

    public static LayerDefinition createBodyLayer() {
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition root = mesh.getRoot();

        CubeListBuilder body = CubeListBuilder.create()
                .texOffs(0, 0).addBox(-3.400F, 1.800F, -6.000F, 6.800F, 0.600F, 10.600F)
                .texOffs(37, 0).addBox(-3.400F, -2.000F, -6.000F, 6.800F, 0.600F, 10.600F)
                .texOffs(106, 13).addBox(-2.950F, -1.400F, -5.300F, 0.700F, 3.200F, 0.700F)
                .texOffs(106, 13).addBox(-2.950F, -1.400F, 3.900F, 0.700F, 3.200F, 0.700F)
                .texOffs(106, 13).addBox(2.250F, -1.400F, -5.300F, 0.700F, 3.200F, 0.700F)
                .texOffs(106, 13).addBox(2.250F, -1.400F, 3.900F, 0.700F, 3.200F, 0.700F)
                .texOffs(32, 13).addBox(-2.200F, 0.600F, -4.200F, 4.400F, 1.000F, 6.000F)
                .texOffs(55, 13).addBox(-2.200F, -0.400F, -3.800F, 4.400F, 0.800F, 5.200F)
                .texOffs(111, 13).addBox(-2.000F, -1.200F, -3.000F, 4.000F, 0.600F, 3.600F)
                .texOffs(74, 0).addBox(-2.700F, -4.600F, -5.200F, 5.400F, 2.600F, 8.600F)
                .texOffs(78, 13).addBox(-2.780F, -4.000F, -3.600F, 5.560F, 1.300F, 3.800F)
                .texOffs(37, 26).addBox(-2.850F, -4.700F, -4.200F, 5.700F, 2.800F, 1.000F)
                .texOffs(37, 26).addBox(-2.850F, -4.700F, 1.000F, 5.700F, 2.800F, 1.000F)
                .texOffs(78, 26).addBox(-0.900F, -3.800F, -6.300F, 1.800F, 1.000F, 1.100F)
                .texOffs(0, 26).addBox(-1.500F, -2.200F, 4.400F, 3.000F, 2.400F, 1.600F)
                .texOffs(87, 26).addBox(-0.800F, -1.600F, 6.000F, 1.600F, 1.200F, 0.800F)
                .texOffs(117, 26).addBox(-0.300F, -1.400F, 6.800F, 0.600F, 0.400F, 0.100F)
                .texOffs(99, 13).addBox(-2.000F, -2.600F, 4.200F, 0.500F, 3.200F, 1.600F)
                .texOffs(99, 13).addBox(1.500F, -2.600F, 4.200F, 0.500F, 3.200F, 1.600F)
                .texOffs(94, 26).addBox(1.200F, -2.600F, -6.200F, 1.200F, 0.600F, 1.200F)
                .texOffs(27, 13).addBox(1.550F, -10.500F, -5.850F, 0.500F, 7.900F, 0.500F)
                .texOffs(103, 26).addBox(1.500F, -11.600F, -5.900F, 0.600F, 1.100F, 0.600F)
                .texOffs(122, 26).addBox(-2.800F, 0.600F, -6.300F, 1.000F, 0.600F, 0.300F)
                .texOffs(0, 32).addBox(1.800F, 0.600F, -6.300F, 1.000F, 0.600F, 0.300F)
                .texOffs(5, 32).addBox(-3.400F, 2.400F, -5.600F, 0.800F, 0.800F, 1.000F)
                .texOffs(5, 32).addBox(-3.400F, 2.400F, 3.400F, 0.800F, 0.800F, 1.000F)
                .texOffs(5, 32).addBox(2.600F, 2.400F, -5.600F, 0.800F, 0.800F, 1.000F)
                .texOffs(5, 32).addBox(2.600F, 2.400F, 3.400F, 0.800F, 0.800F, 1.000F)
                .texOffs(52, 26).addBox(5.218F, 0.900F, 5.218F, 3.000F, 0.200F, 3.000F)
                .texOffs(11, 26).addBox(5.418F, -0.900F, 5.418F, 2.600F, 1.800F, 2.600F)
                .texOffs(65, 26).addBox(5.618F, -1.700F, 5.618F, 2.200F, 0.800F, 2.200F)
                .texOffs(52, 26).addBox(5.218F, 0.900F, -8.218F, 3.000F, 0.200F, 3.000F)
                .texOffs(11, 26).addBox(5.418F, -0.900F, -8.018F, 2.600F, 1.800F, 2.600F)
                .texOffs(65, 26).addBox(5.618F, -1.700F, -7.818F, 2.200F, 0.800F, 2.200F)
                .texOffs(52, 26).addBox(-8.218F, 0.900F, -8.218F, 3.000F, 0.200F, 3.000F)
                .texOffs(11, 26).addBox(-8.018F, -0.900F, -8.018F, 2.600F, 1.800F, 2.600F)
                .texOffs(65, 26).addBox(-7.818F, -1.700F, -7.818F, 2.200F, 0.800F, 2.200F)
                .texOffs(52, 26).addBox(-8.218F, 0.900F, 5.218F, 3.000F, 0.200F, 3.000F)
                .texOffs(11, 26).addBox(-8.018F, -0.900F, 5.418F, 2.600F, 1.800F, 2.600F)
                .texOffs(65, 26).addBox(-7.818F, -1.700F, 5.618F, 2.200F, 0.800F, 2.200F)
                ;
        root.addOrReplaceChild("body", body, PartPose.ZERO);

        root.addOrReplaceChild("arm_0", CubeListBuilder.create().texOffs(0, 13).addBox(-1.200F, -0.200F, 0.500F, 2.400F, 1.200F, 9.400F),
                PartPose.rotation(0.0F, 0.785F, 0.0F));
        root.addOrReplaceChild("arm_1", CubeListBuilder.create().texOffs(0, 13).addBox(-1.200F, -0.200F, 0.500F, 2.400F, 1.200F, 9.400F),
                PartPose.rotation(0.0F, 2.356F, 0.0F));
        root.addOrReplaceChild("arm_2", CubeListBuilder.create().texOffs(0, 13).addBox(-1.200F, -0.200F, 0.500F, 2.400F, 1.200F, 9.400F),
                PartPose.rotation(0.0F, 3.927F, 0.0F));
        root.addOrReplaceChild("arm_3", CubeListBuilder.create().texOffs(0, 13).addBox(-1.200F, -0.200F, 0.500F, 2.400F, 1.200F, 9.400F),
                PartPose.rotation(0.0F, 5.498F, 0.0F));

        PartDefinition prop0 = root.addOrReplaceChild("prop_0", CubeListBuilder.create().texOffs(108, 26).addBox(-0.700F, -0.600F, -0.700F, 1.400F, 0.600F, 1.400F),
                PartPose.offset(6.718F, -1.700F, 6.718F));
        prop0.addOrReplaceChild("blade_0_0", CubeListBuilder.create().texOffs(24, 26).addBox(-0.550F, -0.350F, 0.500F, 1.100F, 0.200F, 3.100F),
                PartPose.rotation(0.0F, 0.000F, 0.0F));
        prop0.addOrReplaceChild("blade_0_1", CubeListBuilder.create().texOffs(24, 26).addBox(-0.550F, -0.350F, 0.500F, 1.100F, 0.200F, 3.100F),
                PartPose.rotation(0.0F, 2.094F, 0.0F));
        prop0.addOrReplaceChild("blade_0_2", CubeListBuilder.create().texOffs(24, 26).addBox(-0.550F, -0.350F, 0.500F, 1.100F, 0.200F, 3.100F),
                PartPose.rotation(0.0F, 4.189F, 0.0F));
        PartDefinition prop1 = root.addOrReplaceChild("prop_1", CubeListBuilder.create().texOffs(108, 26).addBox(-0.700F, -0.600F, -0.700F, 1.400F, 0.600F, 1.400F),
                PartPose.offset(6.718F, -1.700F, -6.718F));
        prop1.addOrReplaceChild("blade_1_0", CubeListBuilder.create().texOffs(24, 26).addBox(-0.550F, -0.350F, 0.500F, 1.100F, 0.200F, 3.100F),
                PartPose.rotation(0.0F, 0.000F, 0.0F));
        prop1.addOrReplaceChild("blade_1_1", CubeListBuilder.create().texOffs(24, 26).addBox(-0.550F, -0.350F, 0.500F, 1.100F, 0.200F, 3.100F),
                PartPose.rotation(0.0F, 2.094F, 0.0F));
        prop1.addOrReplaceChild("blade_1_2", CubeListBuilder.create().texOffs(24, 26).addBox(-0.550F, -0.350F, 0.500F, 1.100F, 0.200F, 3.100F),
                PartPose.rotation(0.0F, 4.189F, 0.0F));
        PartDefinition prop2 = root.addOrReplaceChild("prop_2", CubeListBuilder.create().texOffs(108, 26).addBox(-0.700F, -0.600F, -0.700F, 1.400F, 0.600F, 1.400F),
                PartPose.offset(-6.718F, -1.700F, -6.718F));
        prop2.addOrReplaceChild("blade_2_0", CubeListBuilder.create().texOffs(24, 26).addBox(-0.550F, -0.350F, 0.500F, 1.100F, 0.200F, 3.100F),
                PartPose.rotation(0.0F, 0.000F, 0.0F));
        prop2.addOrReplaceChild("blade_2_1", CubeListBuilder.create().texOffs(24, 26).addBox(-0.550F, -0.350F, 0.500F, 1.100F, 0.200F, 3.100F),
                PartPose.rotation(0.0F, 2.094F, 0.0F));
        prop2.addOrReplaceChild("blade_2_2", CubeListBuilder.create().texOffs(24, 26).addBox(-0.550F, -0.350F, 0.500F, 1.100F, 0.200F, 3.100F),
                PartPose.rotation(0.0F, 4.189F, 0.0F));
        PartDefinition prop3 = root.addOrReplaceChild("prop_3", CubeListBuilder.create().texOffs(108, 26).addBox(-0.700F, -0.600F, -0.700F, 1.400F, 0.600F, 1.400F),
                PartPose.offset(-6.718F, -1.700F, 6.718F));
        prop3.addOrReplaceChild("blade_3_0", CubeListBuilder.create().texOffs(24, 26).addBox(-0.550F, -0.350F, 0.500F, 1.100F, 0.200F, 3.100F),
                PartPose.rotation(0.0F, 0.000F, 0.0F));
        prop3.addOrReplaceChild("blade_3_1", CubeListBuilder.create().texOffs(24, 26).addBox(-0.550F, -0.350F, 0.500F, 1.100F, 0.200F, 3.100F),
                PartPose.rotation(0.0F, 2.094F, 0.0F));
        prop3.addOrReplaceChild("blade_3_2", CubeListBuilder.create().texOffs(24, 26).addBox(-0.550F, -0.350F, 0.500F, 1.100F, 0.200F, 3.100F),
                PartPose.rotation(0.0F, 4.189F, 0.0F));

        return LayerDefinition.create(mesh, 128, 128);
    }
}
