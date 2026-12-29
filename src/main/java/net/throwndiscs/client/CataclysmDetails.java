package net.throwndiscs.client;

import java.util.Random;
import net.minecraft.client.Minecraft;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.ViewportEvent;
import net.throwndiscs.staff.ClientCataclysmState;
import net.throwndiscs.staff.StaffCataclysm;

/** Мелкие детали "Раскола небес": руны, трещины, камни, спирали, след от взмахов, частицы и звуки. */
@EventBusSubscriber(modid = net.throwndiscs.ThrownDiscs.MODID, value = Dist.CLIENT)
public class CataclysmDetails {
    private static final Vec3 ORB = new Vec3(0, 2.9, 0);

    private static int alpha(float a) {
        return (int) Mth.clamp(a, 0, 255);
    }

    private static float fade(float t) {
        return Mth.clamp((StaffCataclysm.END - t) / 20F, 0, 1);
    }

    static void black(CataclysmClient.Painter paint, Vec3 feet, float t) {
        float f = fade(t);
        float grow = Mth.clamp(t / StaffCataclysm.BURST, 0, 1);
        // трещины в земле
        Random r = new Random(42);
        for (int i = 0; i < 14; i++) {
            double a = i * Math.PI * 2 / 14 + r.nextDouble() * 0.3;
            Vec3 prev = feet.add(0, 0.04, 0);
            for (int s = 1; s <= 6; s++) {
                a += r.nextDouble() * 0.8 - 0.4;
                Vec3 next = prev.add(Math.cos(a) * 1.6 * grow, 0, Math.sin(a) * 1.6 * grow);
                paint.prism(prev, next, 0.09F * (1 - s / 8F), 0, alpha(220 * f));
                prev = next;
            }
        }
        // камни поднимаются, кружат и в финале разлетаются
        for (int i = 0; i < 48; i++) {
            double speed = 0.01 + r.nextDouble() * 0.025;
            double a = r.nextDouble() * Math.PI * 2 + t * speed;
            double dist = 2 + r.nextDouble() * 6 + Math.max(0, t - StaffCataclysm.FINALE) * 0.5;
            double h = grow * grow * (0.3 + r.nextDouble() * 4) + Math.sin(t * 0.08 + i) * 0.25;
            float size = 0.08F + r.nextFloat() * 0.2F;
            Vec3 at = feet.add(Math.cos(a) * dist, h, Math.sin(a) * dist);
            paint.prism(at, at.add(Math.sin(t * speed * 5) * size, size * 1.6, 0), size * 0.8F,
                    30 + r.nextInt(35), alpha(255 * f));
        }
    }

    static void white(CataclysmClient.Painter paint, Vec3 feet, float yaw, float t) {
        float f = fade(t);
        Vec3 orb = feet.add(ORB);
        float grow = Mth.clamp(t / StaffCataclysm.BURST, 0, 1);

        // круг рун под ногами
        double radius = 3.6 * grow;
        Vec3 floor = feet.add(0, 0.07, 0);
        paint.ring(floor, radius - 0.1, radius, 0, alpha(200 * f));
        paint.ring(floor, radius * 0.62, radius * 0.66, 0, alpha(140 * f));
        for (int i = 0; i < 12; i++) {
            double a = i * Math.PI / 6 + t * 0.04;
            Vec3 out = new Vec3(Math.cos(a), 0, Math.sin(a));
            Vec3 side = new Vec3(-out.z, 0, out.x).scale(0.22);
            Vec3 c = floor.add(out.scale(radius * 0.82));
            paint.prism(c.subtract(out.scale(0.3)), c.add(out.scale(0.3)), 0.025F, 255, alpha(230 * f));
            paint.prism(c.subtract(side), c.add(side).add(out.scale(i % 3 * 0.15 - 0.15)), 0.025F, 255, alpha(230 * f));
        }

        Random r = new Random(9);
        // энергия стягивается в шар
        if (t < StaffCataclysm.BURST) {
            for (int i = 0; i < 40; i++) {
                Vec3 dir = new Vec3(r.nextDouble() - 0.5, r.nextDouble() - 0.5, r.nextDouble() - 0.5).normalize();
                double phase = (t * 0.06 + r.nextDouble()) % 1;
                double d = 6 * (1 - phase);
                paint.prism(orb.add(dir.scale(d)), orb.add(dir.scale(d * 0.8)), 0.025F, 255, alpha(255 * (float) phase));
            }
            return;
        }

        // три кольца вокруг шара
        for (int ring = 0; ring < 3; ring++) {
            double spin = t * (0.09 + ring * 0.04) + ring * 2.1;
            Vec3 u = new Vec3(Math.cos(spin), 0, Math.sin(spin));
            Vec3 v = new Vec3(-u.z * 0.5, Math.sin(spin * 0.7 + ring), u.x * 0.5).normalize();
            double size = 1.0 + ring * 0.45;
            Vec3 prev = orb.add(u.scale(size));
            for (int s = 1; s <= 32; s++) {
                double a = s * Math.PI / 16;
                Vec3 next = orb.add(u.scale(Math.cos(a) * size)).add(v.scale(Math.sin(a) * size));
                paint.prism(prev, next, 0.022F, 255, alpha(170 * f));
                prev = next;
            }
        }
        // лучи-звезда из шара
        for (int i = 0; i < 10; i++) {
            double a = i * Math.PI / 5 + t * 0.02;
            double len = (1.4 + (i % 2) * 1.2) * (1 + 0.25 * Math.sin(t * 0.6 + i));
            Vec3 tip = orb.add(Math.cos(a) * len, Math.sin(a) * len * 0.6, Math.sin(a) * len * 0.5);
            paint.prism(orb, tip, 0.018F, 255, alpha(150 * f));
        }
        // разряды по телу
        if (t < StaffCataclysm.FINALE) {
            Random zap = new Random((long) t);
            for (int i = 0; i < 4; i++) {
                Vec3 end = feet.add(zap.nextDouble() - 0.5, zap.nextDouble() * 1.8, zap.nextDouble() - 0.5);
                paint.bolt(orb, end, 0.45, 0.014F, zap, 255, 230);
            }
        }

        Vec3 up = StaffCataclysm.beamDir(yaw, t);
        if (t >= StaffCataclysm.PILLAR) {
            Vec3 x = up.cross(new Vec3(0, 0, 1)).normalize();
            Vec3 z = up.cross(x).normalize();
            // двойная спираль вокруг столба
            for (int strand = 0; strand < 2; strand++) {
                Vec3 prev = null;
                for (int s = 0; s <= 64; s++) {
                    double a = s * 0.35 - t * 0.35 + strand * Math.PI;
                    double wide = 0.6 + s * 0.02;
                    Vec3 next = orb.add(up.scale(s * 0.6)).add(x.scale(Math.cos(a) * wide)).add(z.scale(Math.sin(a) * wide));
                    if (prev != null) paint.prism(prev, next, 0.04F, 255, alpha((190 - s * 2) * f));
                    prev = next;
                }
            }
            // импульсы, бегущие в небо
            for (int i = 0; i < 5; i++) {
                double s = (t * 2.5 + i * 16) % StaffCataclysm.BEAM_LENGTH;
                paint.prism(orb.add(up.scale(s)), orb.add(up.scale(s + 2.5)), 0.55F, 255, alpha(120 * f));
            }
        }
        // веер-след от взмаха
        if (t > StaffCataclysm.SWEEP && t < StaffCataclysm.FINALE) {
            for (int i = 1; i <= 8; i++) {
                Vec3 a = orb.add(StaffCataclysm.beamDir(yaw, t - (i - 1) * 2).scale(StaffCataclysm.BEAM_LENGTH));
                Vec3 b = orb.add(StaffCataclysm.beamDir(yaw, t - i * 2).scale(StaffCataclysm.BEAM_LENGTH));
                paint.quad(orb, a, b, orb, 255, alpha(65 - i * 7));
                paint.prism(orb, b, 0.12F, 255, alpha(110 - i * 12));
            }
        }
        // финал: купол и шипы
        float dt = t - StaffCataclysm.FINALE;
        if (dt >= 0 && dt < 30) {
            double big = 1 + dt;
            int a = alpha(230 * (1 - dt / 30));
            for (int m = 0; m < 12; m++) {
                double turn = m * Math.PI / 6;
                Vec3 prev = feet.add(Math.cos(turn) * big, 0, Math.sin(turn) * big);
                for (int s = 1; s <= 10; s++) {
                    double e = s * Math.PI / 20;
                    Vec3 next = feet.add(Math.cos(turn) * Math.cos(e) * big, Math.sin(e) * big,
                            Math.sin(turn) * Math.cos(e) * big);
                    paint.prism(prev, next, 0.09F, 255, a);
                    prev = next;
                }
                paint.prism(feet, feet.add(Math.cos(turn + 0.26) * big * 1.5, 0.1,
                        Math.sin(turn + 0.26) * big * 1.5), 0.15F, 255, a);
            }
        }
    }

    /** Частицы и звуки по ходу анимации. */
    @SubscribeEvent
    public static void tick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.isPaused()) return;
        for (var entry : ClientCataclysmState.ACTIVE.entrySet()) {
            if (!(mc.level.getEntity(entry.getKey()) instanceof Player p)) continue;
            int t = (int) (mc.level.getGameTime() - entry.getValue().start());
            var rnd = mc.level.random;
            Vec3 orb = p.position().add(ORB);
            for (int i = 0; i < 3; i++) {
                mc.level.addParticle(ParticleTypes.END_ROD, orb.x, orb.y, orb.z, (rnd.nextDouble() - 0.5) * 0.3,
                        (rnd.nextDouble() - 0.5) * 0.3, (rnd.nextDouble() - 0.5) * 0.3);
            }
            BlockState ground = mc.level.getBlockState(p.blockPosition().below());
            if (t < StaffCataclysm.PILLAR && !ground.isAir()) {
                for (int i = 0; i < 8; i++) {
                    mc.level.addParticle(new BlockParticleOption(ParticleTypes.BLOCK, ground),
                            p.getX() + (rnd.nextDouble() - 0.5) * 7, p.getY() + 0.1,
                            p.getZ() + (rnd.nextDouble() - 0.5) * 7, 0, 3, 0);
                }
            }
            if (t < StaffCataclysm.BURST && t % 6 == 0) {
                play(mc, orb, SoundEvents.BEACON_AMBIENT, 2, 0.5F + t / 30F);
                play(mc, orb, SoundEvents.AMETHYST_BLOCK_CHIME, 2, 0.5F + t / 40F);
            }
            // свист на крайних точках взмаха и когда берётся второй рукой
            int quarter = (StaffCataclysm.FINALE - StaffCataclysm.SWEEP) / 4;
            if (t == StaffCataclysm.SWEEP - 8 || t == StaffCataclysm.SWEEP + quarter
                    || t == StaffCataclysm.SWEEP + quarter * 3 || t == StaffCataclysm.FINALE + 4) {
                play(mc, orb, SoundEvents.PLAYER_ATTACK_SWEEP, 4, 0.5F);
                play(mc, orb, SoundEvents.ENDER_DRAGON_FLAP, 3, 0.6F);
            }
        }
    }

    private static void play(Minecraft mc, Vec3 at, net.minecraft.sounds.SoundEvent sound, float volume, float pitch) {
        mc.level.playLocalSound(at.x, at.y, at.z, sound, SoundSource.PLAYERS, volume, pitch, false);
    }

    /** Камера короля: наезд во время заряда и отдача на взрыве и ударе. */
    @SubscribeEvent
    public static void fov(ViewportEvent.ComputeFov event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) return;
        float t = CataclysmPose.age(mc.player, (float) event.getPartialTick());
        if (t < 0) return;
        float zoom = t < StaffCataclysm.BURST ? -0.15F * t / StaffCataclysm.BURST : 0;
        for (int at : new int[] {StaffCataclysm.BURST, StaffCataclysm.FINALE}) {
            if (t >= at && t < at + 25) zoom = 0.25F * (1 - (t - at) / 25F);
        }
        event.setFOV(event.getFOV() * (1 + zoom));
    }
}
