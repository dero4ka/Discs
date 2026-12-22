package net.throwndiscs.entity;

import net.throwndiscs.ThrownDiscs;

/**
 * Виды дронов. Все числа здесь можно менять: скорости в блоках за тик (20 тиков = 1 с), время полёта в тиках,
 * радиусы в блоках. Дрон-самолёт (PLANE) не умеет висеть на месте: он летит вперёд с тягой от minSpeed до maxSpeed,
 * W/S - тяга, мышь - курс и высота. Квадрокоптер (QUAD) висит и летит куда скажут WASD, Пробел и Shift.
 */
public enum DroneType {
    //          id          entity            управление       макс.   мин.   верт.  разгон поворот поворот  заряд      удар   урон   полный  радиус  размеры     звук  манёвр
    //                                                         скор.   скор.  скор.         курс/т  наклон/т (тиков)   (разр.)        радиус          (ш x в)     (тон)
    HORNET("hornet",   "drone",          Control.QUAD,   1.10, 0.00, 0.55, 0.16, 0.0F, 0.0F, Const.BATTERY,  0.45, 200.0F, 3.0, 7.0, 0.70F, 0.35F, 1.35F, 1.00F),
    HAWK("hawk",       "drone_hawk",     Control.QUAD,   1.40, 0.00, 0.45, 0.09, 0.0F, 0.0F, Const.BATTERY,  0.55, 200.0F, 3.5, 8.0, 1.20F, 0.45F, 1.05F, 0.70F),
    SCORPION("scorpion", "drone_scorpion", Control.PLANE, 1.60, 0.90, 0.00, 0.20, 5.0F, 3.5F, Const.BATTERY, 0.45, 200.0F, 4.0, 9.0, 0.90F, 0.30F, 0.80F, 0.45F),
    LANCE("lance",     "drone_lance",    Control.PLANE,  1.30, 0.70, 0.00, 0.22, 7.0F, 5.0F, Const.BATTERY, 0.45, 200.0F, 3.5, 8.0, 0.80F, 0.35F, 0.90F, 0.60F);

    /** Общие числа. Заряд батареи у всех дронов: 10 минут (20 тиков = 1 с). */
    public static final class Const {
        public static final int BATTERY = 10 * 60 * 20;

        private Const() {
        }
    }

    public enum Control {
        QUAD, PLANE
    }

    public final String id;
    public final String entityPath;
    public final Control control;
    public final double maxSpeed;
    public final double minSpeed;
    public final double vertSpeed;
    public final double accel;
    public final float turnYaw;
    public final float turnPitch;
    public final int flightTicks;
    public final double crashSpeed;
    public final float damage;
    public final double fullRadius;
    public final double radius;
    public final float width;
    public final float height;
    public final float soundPitch;
    public final float agility;

    DroneType(String id, String entityPath, Control control, double maxSpeed, double minSpeed, double vertSpeed,
              double accel, float turnYaw, float turnPitch, int flightTicks, double crashSpeed, float damage,
              double fullRadius, double radius, float width, float height, float soundPitch, float agility) {
        this.id = id;
        this.entityPath = entityPath;
        this.control = control;
        this.maxSpeed = maxSpeed;
        this.minSpeed = minSpeed;
        this.vertSpeed = vertSpeed;
        this.accel = accel;
        this.turnYaw = turnYaw;
        this.turnPitch = turnPitch;
        this.flightTicks = flightTicks;
        this.crashSpeed = crashSpeed;
        this.damage = damage;
        this.fullRadius = fullRadius;
        this.radius = radius;
        this.width = width;
        this.height = height;
        this.soundPitch = soundPitch;
        this.agility = agility;
    }

    public boolean isPlane() {
        return control == Control.PLANE;
    }

    /** Ключ названия в lang (совпадает с названием сущности). */
    public String nameKey() {
        return "entity." + ThrownDiscs.MODID + "." + entityPath;
    }

    /** Ключ описания в lang. */
    public String descKey() {
        return "drone." + ThrownDiscs.MODID + "." + id + ".desc";
    }

    public static DroneType byId(String id) {
        for (DroneType t : values()) {
            if (t.id.equals(id)) return t;
        }
        return HORNET;
    }

    public static DroneType byIndex(int index) {
        DroneType[] all = values();
        return index >= 0 && index < all.length ? all[index] : HORNET;
    }
}
