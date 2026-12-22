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
public class DroneModelDelta {
    public static final ModelLayerLocation LAYER =
            new ModelLayerLocation(ResourceLocation.fromNamespaceAndPath(ThrownDiscs.MODID, "drone_delta"), "main");
    public static final int PROP_COUNT = 0;
    public static final int PUSHER_COUNT = 1;
    /** Насколько низко (в пикселях) модель опускается ниже своего центра. */
    public static final float FEET = 5.000F;

    public static LayerDefinition createBodyLayer() {
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition root = mesh.getRoot();

        CubeListBuilder body = CubeListBuilder.create()
                .texOffs(0, 31).addBox(-16.589F, -0.500F, -14.000F, 33.177F, 0.900F, 1.500F)
                .texOffs(73, 31).addBox(-15.766F, -0.500F, -12.500F, 31.532F, 0.900F, 1.500F)
                .texOffs(142, 31).addBox(-14.944F, -0.500F, -11.000F, 29.887F, 0.900F, 1.500F)
                .texOffs(0, 35).addBox(-14.121F, -0.500F, -9.500F, 28.242F, 0.900F, 1.500F)
                .texOffs(63, 35).addBox(-13.298F, -0.500F, -8.000F, 26.597F, 0.900F, 1.500F)
                .texOffs(122, 35).addBox(-12.476F, -0.500F, -6.500F, 24.952F, 0.900F, 1.500F)
                .texOffs(177, 35).addBox(-11.653F, -0.500F, -5.000F, 23.306F, 0.900F, 1.500F)
                .texOffs(0, 39).addBox(-10.831F, -0.500F, -3.500F, 21.661F, 0.900F, 1.500F)
                .texOffs(49, 39).addBox(-10.008F, -0.500F, -2.000F, 20.016F, 0.900F, 1.500F)
                .texOffs(96, 39).addBox(-9.185F, -0.500F, -0.500F, 18.371F, 0.900F, 1.500F)
                .texOffs(139, 39).addBox(-8.363F, -0.500F, 1.000F, 16.726F, 0.900F, 1.500F)
                .texOffs(178, 39).addBox(-7.540F, -0.500F, 2.500F, 15.081F, 0.900F, 1.500F)
                .texOffs(215, 39).addBox(-6.718F, -0.500F, 4.000F, 13.435F, 0.900F, 1.500F)
                .texOffs(0, 43).addBox(-5.895F, -0.500F, 5.500F, 11.790F, 0.900F, 1.500F)
                .texOffs(29, 43).addBox(-5.073F, -0.500F, 7.000F, 10.145F, 0.900F, 1.500F)
                .texOffs(56, 43).addBox(-4.250F, -0.500F, 8.500F, 8.500F, 0.900F, 1.500F)
                .texOffs(79, 43).addBox(-3.427F, -0.500F, 10.000F, 6.855F, 0.900F, 1.500F)
                .texOffs(98, 43).addBox(-2.605F, -0.500F, 11.500F, 5.210F, 0.900F, 1.500F)
                .texOffs(115, 43).addBox(-1.782F, -0.500F, 13.000F, 3.565F, 0.900F, 1.500F)
                .texOffs(0, 0).addBox(-1.700F, -1.900F, -16.000F, 3.400F, 3.400F, 26.000F)
                .texOffs(122, 0).addBox(-1.500F, -1.700F, 10.000F, 3.000F, 3.000F, 2.000F)
                .texOffs(133, 0).addBox(-1.100F, -1.300F, 12.000F, 2.200F, 2.200F, 2.000F)
                .texOffs(172, 0).addBox(-0.700F, -0.900F, 14.000F, 1.400F, 1.400F, 1.400F)
                .texOffs(90, 0).addBox(-1.300F, -1.600F, -18.200F, 2.600F, 2.800F, 2.200F)
                .texOffs(61, 0).addBox(16.200F, -5.200F, -14.000F, 0.800F, 10.200F, 4.000F)
                .texOffs(61, 0).addBox(-17.000F, -5.200F, -14.000F, 0.800F, 10.200F, 4.000F)
                .texOffs(72, 0).addBox(16.200F, -3.800F, -10.000F, 0.800F, 7.400F, 3.000F)
                .texOffs(72, 0).addBox(-17.000F, -3.800F, -10.000F, 0.800F, 7.400F, 3.000F)
                .texOffs(81, 0).addBox(17.000F, -0.600F, -13.400F, 0.070F, 3.200F, 2.800F)
                .texOffs(81, 0).addBox(-17.070F, -0.600F, -13.400F, 0.070F, 3.200F, 2.800F)
                .texOffs(103, 0).addBox(-6.500F, -0.680F, -5.000F, 4.000F, 0.180F, 5.000F)
                .texOffs(103, 0).addBox(2.500F, -0.680F, -3.000F, 4.000F, 0.180F, 5.000F)
                .texOffs(144, 0).addBox(-3.000F, -0.680F, -10.500F, 6.000F, 0.180F, 3.500F)
                .texOffs(181, 0).addBox(-10.000F, -0.680F, -11.000F, 4.500F, 0.180F, 3.000F)
                .texOffs(181, 0).addBox(5.500F, -0.680F, -11.000F, 4.500F, 0.180F, 3.000F)
                ;
        root.addOrReplaceChild("body", body, PartPose.ZERO);

        PartDefinition pusher0 = root.addOrReplaceChild("pusher_0", CubeListBuilder.create()
                .texOffs(198, 0).addBox(-1.000F, -1.000F, -0.700F, 2.000F, 2.000F, 1.400F)
                .texOffs(128, 43).addBox(-0.600F, -0.600F, 0.700F, 1.200F, 1.200F, 1.000F),
                PartPose.offset(0.000F, -0.200F, -18.400F));
        pusher0.addOrReplaceChild("pblade_0_0", CubeListBuilder.create().texOffs(165, 0).addBox(-0.600F, -4.200F, -0.200F, 1.200F, 3.500F, 0.400F),
                PartPose.rotation(0.0F, 0.0F, 0.000F));
        pusher0.addOrReplaceChild("pblade_0_1", CubeListBuilder.create().texOffs(165, 0).addBox(-0.600F, -4.200F, -0.200F, 1.200F, 3.500F, 0.400F),
                PartPose.rotation(0.0F, 0.0F, 3.142F));

        return LayerDefinition.create(mesh, 256, 256);
    }
}
