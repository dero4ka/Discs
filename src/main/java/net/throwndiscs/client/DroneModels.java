package net.throwndiscs.client;

import java.util.function.Supplier;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.resources.ResourceLocation;
import net.throwndiscs.ThrownDiscs;
import net.throwndiscs.entity.DroneType;

/** Для каждого вида дрона: слой модели, текстура, число винтов, масштаб рендера и "высота ног" модели. */
public final class DroneModels {
    private DroneModels() {
    }

    /** props - несущие винты (вращаются вокруг вертикали), pushers - толкающие винты (вокруг оси полёта). */
    public record Spec(ModelLayerLocation layer, Supplier<LayerDefinition> definition, ResourceLocation texture,
                       int props, int pushers, float scale, float feetPx) {
    }

    private static ResourceLocation tex(String name) {
        return ResourceLocation.fromNamespaceAndPath(ThrownDiscs.MODID, "textures/entity/" + name + ".png");
    }

    public static final Spec HORNET = new Spec(DroneModel.LAYER, DroneModel::createBodyLayer, tex("drone"),
            DroneModel.PROP_COUNT, 0, 0.8F, 3.2F);
    public static final Spec HAWK = new Spec(DroneModelVtol.LAYER, DroneModelVtol::createBodyLayer, tex("drone_vtol"),
            DroneModelVtol.PROP_COUNT, DroneModelVtol.PUSHER_COUNT, 0.55F, DroneModelVtol.FEET);
    public static final Spec SCORPION = new Spec(DroneModelDelta.LAYER, DroneModelDelta::createBodyLayer, tex("drone_delta"),
            DroneModelDelta.PROP_COUNT, DroneModelDelta.PUSHER_COUNT, 0.8F, DroneModelDelta.FEET);
    public static final Spec LANCE = new Spec(DroneModelLance.LAYER, DroneModelLance::createBodyLayer, tex("drone_lance"),
            DroneModelLance.PROP_COUNT, DroneModelLance.PUSHER_COUNT, 0.6F, DroneModelLance.FEET);

    public static Spec of(DroneType type) {
        return switch (type) {
            case HORNET -> HORNET;
            case HAWK -> HAWK;
            case SCORPION -> SCORPION;
            case LANCE -> LANCE;
        };
    }
}
