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
public class DroneModelLance {
    public static final ModelLayerLocation LAYER =
            new ModelLayerLocation(ResourceLocation.fromNamespaceAndPath(ThrownDiscs.MODID, "drone_lance"), "main");
    public static final int PROP_COUNT = 0;
    public static final int PUSHER_COUNT = 1;
    /** Насколько низко (в пикселях) модель опускается ниже своего центра. */
    public static final float FEET = 4.600F;

    public static LayerDefinition createBodyLayer() {
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition root = mesh.getRoot();

        CubeListBuilder body = CubeListBuilder.create()
                .texOffs(97, 0).addBox(-2.600F, -2.000F, -24.000F, 5.200F, 4.000F, 44.000F)
                .texOffs(0, 0).addBox(-2.000F, -2.600F, -24.000F, 4.000F, 5.200F, 44.000F)
                .texOffs(65, 61).addBox(-2.200F, -1.800F, 20.000F, 4.400F, 3.600F, 2.000F)
                .texOffs(242, 51).addBox(-1.800F, -2.200F, 20.000F, 3.600F, 4.400F, 2.000F)
                .texOffs(102, 61).addBox(-1.600F, -1.300F, 22.000F, 3.200F, 2.600F, 2.000F)
                .texOffs(80, 61).addBox(-1.300F, -1.600F, 22.000F, 2.600F, 3.200F, 2.000F)
                .texOffs(150, 61).addBox(-0.900F, -0.800F, 24.000F, 1.800F, 1.600F, 1.400F)
                .texOffs(159, 61).addBox(-0.800F, -0.900F, 24.000F, 1.600F, 1.800F, 1.400F)
                .texOffs(115, 61).addBox(-1.800F, -1.500F, -26.000F, 3.600F, 3.000F, 2.000F)
                .texOffs(91, 61).addBox(-1.500F, -1.800F, -26.000F, 3.000F, 3.600F, 2.000F)
                .texOffs(168, 61).addBox(-1.200F, -1.000F, -27.500F, 2.400F, 2.000F, 1.500F)
                .texOffs(128, 61).addBox(-1.000F, -1.200F, -27.500F, 2.000F, 2.400F, 1.500F)
                .texOffs(0, 51).addBox(2.600F, -0.700F, -5.991F, 2.000F, 0.900F, 7.911F)
                .texOffs(0, 51).addBox(-4.600F, -0.700F, -5.991F, 2.000F, 0.900F, 7.911F)
                .texOffs(21, 51).addBox(4.600F, -0.700F, -5.972F, 2.000F, 0.900F, 7.732F)
                .texOffs(21, 51).addBox(-6.600F, -0.700F, -5.972F, 2.000F, 0.900F, 7.732F)
                .texOffs(42, 51).addBox(6.600F, -0.700F, -5.954F, 2.000F, 0.900F, 7.554F)
                .texOffs(42, 51).addBox(-8.600F, -0.700F, -5.954F, 2.000F, 0.900F, 7.554F)
                .texOffs(63, 51).addBox(8.600F, -0.700F, -5.935F, 2.000F, 0.900F, 7.375F)
                .texOffs(63, 51).addBox(-10.600F, -0.700F, -5.935F, 2.000F, 0.900F, 7.375F)
                .texOffs(84, 51).addBox(10.600F, -0.700F, -5.916F, 2.000F, 0.900F, 7.196F)
                .texOffs(84, 51).addBox(-12.600F, -0.700F, -5.916F, 2.000F, 0.900F, 7.196F)
                .texOffs(105, 51).addBox(12.600F, -0.700F, -5.898F, 2.000F, 0.900F, 7.018F)
                .texOffs(105, 51).addBox(-14.600F, -0.700F, -5.898F, 2.000F, 0.900F, 7.018F)
                .texOffs(126, 51).addBox(14.600F, -0.700F, -5.879F, 2.000F, 0.900F, 6.839F)
                .texOffs(126, 51).addBox(-16.600F, -0.700F, -5.879F, 2.000F, 0.900F, 6.839F)
                .texOffs(147, 51).addBox(16.600F, -0.700F, -5.861F, 2.000F, 0.900F, 6.661F)
                .texOffs(147, 51).addBox(-18.600F, -0.700F, -5.861F, 2.000F, 0.900F, 6.661F)
                .texOffs(166, 51).addBox(18.600F, -0.700F, -5.842F, 2.000F, 0.900F, 6.482F)
                .texOffs(166, 51).addBox(-20.600F, -0.700F, -5.842F, 2.000F, 0.900F, 6.482F)
                .texOffs(185, 51).addBox(20.600F, -0.700F, -5.824F, 2.000F, 0.900F, 6.304F)
                .texOffs(185, 51).addBox(-22.600F, -0.700F, -5.824F, 2.000F, 0.900F, 6.304F)
                .texOffs(204, 51).addBox(22.600F, -0.700F, -5.805F, 2.000F, 0.900F, 6.125F)
                .texOffs(204, 51).addBox(-24.600F, -0.700F, -5.805F, 2.000F, 0.900F, 6.125F)
                .texOffs(0, 61).addBox(24.600F, -0.700F, -5.786F, 2.000F, 0.900F, 5.946F)
                .texOffs(0, 61).addBox(-26.600F, -0.700F, -5.786F, 2.000F, 0.900F, 5.946F)
                .texOffs(17, 61).addBox(26.600F, -0.700F, -5.768F, 2.000F, 0.900F, 5.768F)
                .texOffs(17, 61).addBox(-28.600F, -0.700F, -5.768F, 2.000F, 0.900F, 5.768F)
                .texOffs(34, 61).addBox(28.600F, -0.700F, -5.749F, 2.000F, 0.900F, 5.589F)
                .texOffs(34, 61).addBox(-30.600F, -0.700F, -5.749F, 2.000F, 0.900F, 5.589F)
                .texOffs(137, 61).addBox(2.600F, -0.800F, -25.500F, 2.000F, 0.700F, 4.000F)
                .texOffs(137, 61).addBox(-4.600F, -0.800F, -25.500F, 2.000F, 0.700F, 4.000F)
                .texOffs(137, 61).addBox(4.600F, -0.800F, -25.500F, 2.000F, 0.700F, 4.000F)
                .texOffs(137, 61).addBox(-6.600F, -0.800F, -25.500F, 2.000F, 0.700F, 4.000F)
                .texOffs(137, 61).addBox(6.600F, -0.800F, -25.500F, 2.000F, 0.700F, 4.000F)
                .texOffs(137, 61).addBox(-8.600F, -0.800F, -25.500F, 2.000F, 0.700F, 4.000F)
                .texOffs(137, 61).addBox(8.600F, -0.800F, -25.500F, 2.000F, 0.700F, 4.000F)
                .texOffs(137, 61).addBox(-10.600F, -0.800F, -25.500F, 2.000F, 0.700F, 4.000F)
                .texOffs(227, 0).addBox(8.600F, -7.500F, -25.500F, 0.800F, 7.400F, 2.500F)
                .texOffs(227, 0).addBox(-9.400F, -7.500F, -25.500F, 0.800F, 7.400F, 2.500F)
                .texOffs(51, 61).addBox(8.600F, -5.000F, -23.000F, 0.800F, 4.900F, 1.500F)
                .texOffs(51, 61).addBox(-9.400F, -5.000F, -23.000F, 0.800F, 4.900F, 1.500F)
                .texOffs(179, 61).addBox(-0.900F, -3.400F, -13.000F, 1.800F, 0.800F, 3.000F)
                .texOffs(223, 51).addBox(-1.600F, -6.200F, -14.500F, 3.200F, 2.800F, 5.000F)
                .texOffs(199, 61).addBox(-0.900F, -5.400F, -9.500F, 1.800F, 1.400F, 0.700F)
                .texOffs(198, 0).addBox(-0.700F, 3.800F, -17.000F, 1.400F, 0.800F, 12.000F)
                .texOffs(206, 61).addBox(-0.400F, 2.600F, -16.000F, 0.800F, 1.200F, 0.800F)
                .texOffs(206, 61).addBox(-0.400F, 2.600F, -7.000F, 0.800F, 1.200F, 0.800F)
                ;
        root.addOrReplaceChild("body", body, PartPose.ZERO);

        PartDefinition pusher0 = root.addOrReplaceChild("pusher_0", CubeListBuilder.create()
                .texOffs(190, 61).addBox(-1.000F, -1.000F, -0.700F, 2.000F, 2.000F, 1.400F)
                .texOffs(211, 61).addBox(-0.600F, -0.600F, 0.700F, 1.200F, 1.200F, 1.000F),
                PartPose.offset(0.000F, 0.000F, -27.700F));
        pusher0.addOrReplaceChild("pblade_0_0", CubeListBuilder.create().texOffs(58, 61).addBox(-0.700F, -6.200F, -0.200F, 1.400F, 5.500F, 0.400F),
                PartPose.rotation(0.0F, 0.0F, 0.000F));
        pusher0.addOrReplaceChild("pblade_0_1", CubeListBuilder.create().texOffs(58, 61).addBox(-0.700F, -6.200F, -0.200F, 1.400F, 5.500F, 0.400F),
                PartPose.rotation(0.0F, 0.0F, 3.142F));

        return LayerDefinition.create(mesh, 256, 256);
    }
}
