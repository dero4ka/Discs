package net.throwndiscs.client;

import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.resources.ResourceLocation;
import net.throwndiscs.ThrownDiscs;

/** Модель дрона, сгенерирована скриптом вместе с текстурой (см. README). Пиксели: 16 = 1 блок, +z - перёд, +x - правая сторона. */
public class DroneModelVtol {
    public static final ModelLayerLocation LAYER =
            new ModelLayerLocation(ResourceLocation.fromNamespaceAndPath(ThrownDiscs.MODID, "drone_vtol"), "main");
    public static final int PROP_COUNT = 4;
    public static final int PUSHER_COUNT = 1;
    /** Насколько низко (в пикселях) модель опускается ниже своего центра. */
    public static final float FEET = 6.600F;

    public static LayerDefinition createBodyLayer() {
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition root = mesh.getRoot();

        CubeListBuilder body = CubeListBuilder.create()
                .texOffs(87, 0).addBox(-3.000F, -2.500F, -14.000F, 6.000F, 5.000F, 26.000F)
                .texOffs(155, 58).addBox(-2.700F, -2.000F, 12.000F, 5.400F, 4.400F, 2.000F)
                .texOffs(172, 58).addBox(-2.200F, -1.400F, 14.000F, 4.400F, 3.600F, 2.000F)
                .texOffs(87, 69).addBox(-1.600F, -0.800F, 16.000F, 3.200F, 2.800F, 2.000F)
                .texOffs(127, 69).addBox(-1.000F, -0.300F, 18.000F, 2.000F, 2.000F, 1.500F)
                .texOffs(155, 58).addBox(-2.700F, -2.200F, -16.000F, 5.400F, 4.400F, 2.000F)
                .texOffs(187, 58).addBox(-2.000F, -1.800F, -18.000F, 4.000F, 3.600F, 2.000F)
                .texOffs(100, 69).addBox(-1.300F, -1.400F, -20.000F, 2.600F, 2.800F, 2.000F)
                .texOffs(46, 58).addBox(-1.600F, -3.300F, 0.000F, 3.200F, 0.800F, 8.000F)
                .texOffs(111, 69).addBox(-1.000F, 2.500F, 12.000F, 2.000F, 1.100F, 3.000F)
                .texOffs(181, 69).addBox(-0.600F, 2.700F, 15.000F, 1.200F, 0.600F, 0.300F)
                .texOffs(163, 0).addBox(3.000F, -1.700F, -5.032F, 2.000F, 0.900F, 12.812F)
                .texOffs(163, 0).addBox(-5.000F, -1.700F, -5.032F, 2.000F, 0.900F, 12.812F)
                .texOffs(194, 0).addBox(5.000F, -1.700F, -5.098F, 2.000F, 0.900F, 12.438F)
                .texOffs(194, 0).addBox(-7.000F, -1.700F, -5.098F, 2.000F, 0.900F, 12.438F)
                .texOffs(225, 0).addBox(7.000F, -1.700F, -5.162F, 2.000F, 0.900F, 12.062F)
                .texOffs(225, 0).addBox(-9.000F, -1.700F, -5.162F, 2.000F, 0.900F, 12.062F)
                .texOffs(0, 44).addBox(9.000F, -1.700F, -5.228F, 2.000F, 0.900F, 11.688F)
                .texOffs(0, 44).addBox(-11.000F, -1.700F, -5.228F, 2.000F, 0.900F, 11.688F)
                .texOffs(29, 44).addBox(11.000F, -1.700F, -5.293F, 2.000F, 0.900F, 11.312F)
                .texOffs(29, 44).addBox(-13.000F, -1.700F, -5.293F, 2.000F, 0.900F, 11.312F)
                .texOffs(58, 44).addBox(13.000F, -1.700F, -5.357F, 2.000F, 0.900F, 10.938F)
                .texOffs(58, 44).addBox(-15.000F, -1.700F, -5.357F, 2.000F, 0.900F, 10.938F)
                .texOffs(85, 44).addBox(15.000F, -1.700F, -5.422F, 2.000F, 0.900F, 10.562F)
                .texOffs(85, 44).addBox(-17.000F, -1.700F, -5.422F, 2.000F, 0.900F, 10.562F)
                .texOffs(112, 44).addBox(17.000F, -1.700F, -5.487F, 2.000F, 0.900F, 10.188F)
                .texOffs(112, 44).addBox(-19.000F, -1.700F, -5.487F, 2.000F, 0.900F, 10.188F)
                .texOffs(139, 44).addBox(19.000F, -1.700F, -5.553F, 2.000F, 0.900F, 9.812F)
                .texOffs(139, 44).addBox(-21.000F, -1.700F, -5.553F, 2.000F, 0.900F, 9.812F)
                .texOffs(164, 44).addBox(21.000F, -1.700F, -5.617F, 2.000F, 0.900F, 9.438F)
                .texOffs(164, 44).addBox(-23.000F, -1.700F, -5.617F, 2.000F, 0.900F, 9.438F)
                .texOffs(189, 44).addBox(23.000F, -1.700F, -5.683F, 2.000F, 0.900F, 9.062F)
                .texOffs(189, 44).addBox(-25.000F, -1.700F, -5.683F, 2.000F, 0.900F, 9.062F)
                .texOffs(0, 58).addBox(25.000F, -1.700F, -5.747F, 2.000F, 0.900F, 8.688F)
                .texOffs(0, 58).addBox(-27.000F, -1.700F, -5.747F, 2.000F, 0.900F, 8.688F)
                .texOffs(23, 58).addBox(27.000F, -1.700F, -5.812F, 2.000F, 0.900F, 8.312F)
                .texOffs(23, 58).addBox(-29.000F, -1.700F, -5.812F, 2.000F, 0.900F, 8.312F)
                .texOffs(71, 58).addBox(29.000F, -1.700F, -5.878F, 2.000F, 0.900F, 7.938F)
                .texOffs(71, 58).addBox(-31.000F, -1.700F, -5.878F, 2.000F, 0.900F, 7.938F)
                .texOffs(92, 58).addBox(31.000F, -1.700F, -5.942F, 2.000F, 0.900F, 7.562F)
                .texOffs(92, 58).addBox(-33.000F, -1.700F, -5.942F, 2.000F, 0.900F, 7.562F)
                .texOffs(113, 58).addBox(33.000F, -1.700F, -6.008F, 2.000F, 0.900F, 7.188F)
                .texOffs(113, 58).addBox(-35.000F, -1.700F, -6.008F, 2.000F, 0.900F, 7.188F)
                .texOffs(214, 44).addBox(34.200F, -5.000F, -6.040F, 0.800F, 4.000F, 7.000F)
                .texOffs(214, 44).addBox(-35.000F, -5.000F, -6.040F, 0.800F, 4.000F, 7.000F)
                .texOffs(0, 0).addBox(13.400F, -1.400F, -26.500F, 1.200F, 1.200F, 40.500F)
                .texOffs(0, 0).addBox(-14.600F, -1.400F, -26.500F, 1.200F, 1.200F, 40.500F)
                .texOffs(136, 69).addBox(13.000F, -3.400F, 11.000F, 2.000F, 2.000F, 2.000F)
                .texOffs(136, 69).addBox(-15.000F, -3.400F, 11.000F, 2.000F, 2.000F, 2.000F)
                .texOffs(145, 69).addBox(13.300F, -1.400F, 10.700F, 1.400F, 0.500F, 2.600F)
                .texOffs(145, 69).addBox(-14.700F, -1.400F, 10.700F, 1.400F, 0.500F, 2.600F)
                .texOffs(136, 69).addBox(13.000F, -3.400F, -13.000F, 2.000F, 2.000F, 2.000F)
                .texOffs(136, 69).addBox(-15.000F, -3.400F, -13.000F, 2.000F, 2.000F, 2.000F)
                .texOffs(145, 69).addBox(13.300F, -1.400F, -13.300F, 1.400F, 0.500F, 2.600F)
                .texOffs(145, 69).addBox(-14.700F, -1.400F, -13.300F, 1.400F, 0.500F, 2.600F)
                .texOffs(152, 0).addBox(13.600F, -11.000F, -27.000F, 0.800F, 10.600F, 4.000F)
                .texOffs(152, 0).addBox(-14.400F, -11.000F, -27.000F, 0.800F, 10.600F, 4.000F)
                .texOffs(231, 44).addBox(13.600F, -8.000F, -23.000F, 0.800F, 7.600F, 3.000F)
                .texOffs(231, 44).addBox(-14.400F, -8.000F, -23.000F, 0.800F, 7.600F, 3.000F)
                .texOffs(0, 69).addBox(-14.000F, -10.200F, -26.500F, 28.000F, 0.600F, 4.500F)
                .texOffs(74, 69).addBox(2.200F, 6.200F, 6.000F, 0.800F, 0.400F, 5.000F)
                .texOffs(74, 69).addBox(-3.000F, 6.200F, 6.000F, 0.800F, 0.400F, 5.000F)
                .texOffs(122, 69).addBox(2.200F, 2.500F, 8.000F, 0.600F, 3.700F, 1.000F)
                .texOffs(122, 69).addBox(-2.800F, 2.500F, 8.000F, 0.600F, 3.700F, 1.000F)
                .texOffs(74, 69).addBox(2.200F, 6.200F, -10.000F, 0.800F, 0.400F, 5.000F)
                .texOffs(74, 69).addBox(-3.000F, 6.200F, -10.000F, 0.800F, 0.400F, 5.000F)
                .texOffs(122, 69).addBox(2.200F, 2.500F, -8.000F, 0.600F, 3.700F, 1.000F)
                .texOffs(122, 69).addBox(-2.800F, 2.500F, -8.000F, 0.600F, 3.700F, 1.000F)
                ;
        root.addOrReplaceChild("body", body, PartPose.ZERO);

        PartDefinition prop0 = root.addOrReplaceChild("prop_0", CubeListBuilder.create().texOffs(165, 69).addBox(-0.900F, -0.800F, -0.900F, 1.800F, 0.800F, 1.800F),
                PartPose.offset(14.000F, -3.400F, 12.000F));
        prop0.addOrReplaceChild("blade_0_0", CubeListBuilder.create().texOffs(134, 58).addBox(-0.650F, -0.450F, 0.600F, 1.300F, 0.250F, 7.900F),
                PartPose.rotation(0.0F, 0.000F, 0.0F));
        prop0.addOrReplaceChild("blade_0_1", CubeListBuilder.create().texOffs(134, 58).addBox(-0.650F, -0.450F, 0.600F, 1.300F, 0.250F, 7.900F),
                PartPose.rotation(0.0F, 3.142F, 0.0F));
        PartDefinition prop1 = root.addOrReplaceChild("prop_1", CubeListBuilder.create().texOffs(165, 69).addBox(-0.900F, -0.800F, -0.900F, 1.800F, 0.800F, 1.800F),
                PartPose.offset(-14.000F, -3.400F, 12.000F));
        prop1.addOrReplaceChild("blade_1_0", CubeListBuilder.create().texOffs(134, 58).addBox(-0.650F, -0.450F, 0.600F, 1.300F, 0.250F, 7.900F),
                PartPose.rotation(0.0F, 0.000F, 0.0F));
        prop1.addOrReplaceChild("blade_1_1", CubeListBuilder.create().texOffs(134, 58).addBox(-0.650F, -0.450F, 0.600F, 1.300F, 0.250F, 7.900F),
                PartPose.rotation(0.0F, 3.142F, 0.0F));
        PartDefinition prop2 = root.addOrReplaceChild("prop_2", CubeListBuilder.create().texOffs(165, 69).addBox(-0.900F, -0.800F, -0.900F, 1.800F, 0.800F, 1.800F),
                PartPose.offset(14.000F, -3.400F, -12.000F));
        prop2.addOrReplaceChild("blade_2_0", CubeListBuilder.create().texOffs(134, 58).addBox(-0.650F, -0.450F, 0.600F, 1.300F, 0.250F, 7.900F),
                PartPose.rotation(0.0F, 0.000F, 0.0F));
        prop2.addOrReplaceChild("blade_2_1", CubeListBuilder.create().texOffs(134, 58).addBox(-0.650F, -0.450F, 0.600F, 1.300F, 0.250F, 7.900F),
                PartPose.rotation(0.0F, 3.142F, 0.0F));
        PartDefinition prop3 = root.addOrReplaceChild("prop_3", CubeListBuilder.create().texOffs(165, 69).addBox(-0.900F, -0.800F, -0.900F, 1.800F, 0.800F, 1.800F),
                PartPose.offset(-14.000F, -3.400F, -12.000F));
        prop3.addOrReplaceChild("blade_3_0", CubeListBuilder.create().texOffs(134, 58).addBox(-0.650F, -0.450F, 0.600F, 1.300F, 0.250F, 7.900F),
                PartPose.rotation(0.0F, 0.000F, 0.0F));
        prop3.addOrReplaceChild("blade_3_1", CubeListBuilder.create().texOffs(134, 58).addBox(-0.650F, -0.450F, 0.600F, 1.300F, 0.250F, 7.900F),
                PartPose.rotation(0.0F, 3.142F, 0.0F));
        PartDefinition pusher0 = root.addOrReplaceChild("pusher_0", CubeListBuilder.create()
                .texOffs(156, 69).addBox(-1.000F, -1.000F, -0.700F, 2.000F, 2.000F, 1.400F)
                .texOffs(174, 69).addBox(-0.600F, -0.600F, 0.700F, 1.200F, 1.200F, 1.000F),
                PartPose.offset(0.000F, 0.000F, -21.200F));
        pusher0.addOrReplaceChild("pblade_0_0", CubeListBuilder.create().texOffs(67, 69).addBox(-0.700F, -5.500F, -0.200F, 1.400F, 4.800F, 0.400F),
                PartPose.rotation(0.0F, 0.0F, 0.000F));
        pusher0.addOrReplaceChild("pblade_0_1", CubeListBuilder.create().texOffs(67, 69).addBox(-0.700F, -5.500F, -0.200F, 1.400F, 4.800F, 0.400F),
                PartPose.rotation(0.0F, 0.0F, 3.142F));

        return LayerDefinition.create(mesh, 256, 256);
    }
}
