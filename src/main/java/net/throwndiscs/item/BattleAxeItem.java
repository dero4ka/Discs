package net.throwndiscs.item;

import java.util.List;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LightningBolt;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.AxeItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.Tiers;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.UseAnim;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/**
 * Секира: топор уровня незерита со спецэффектами.
 *  - урон в ближнем бою 30 (1 базовый + 4 тир + 25 предмет);
 *  - ПКМ (зажать): полёт по направлению взгляда, секира плавно выдвигается вперёд (анимация - ClientEvents.onRenderHand);
 *  - приземление с высоты 3+ блоков при зажатой ПКМ: удар молний по площади (см. slam, вызывается из BattleAxeEvents);
 *  - удар в падении (ЛКМ, как у булавы): дополнительный урон и вторая молния;
 *  - обычный сильный удар: молния в цель и дуга на ближайших существ;
 *  - в руке трещат электрические искры.
 */
public class BattleAxeItem extends AxeItem {
    public static final float BOLT_DAMAGE = 6.0F;
    public static final float CHAIN_DAMAGE = 4.0F;
    public static final double CHAIN_RADIUS = 4.5;
    public static final int CHAIN_TARGETS = 3;

    public static final float SLAM_MIN_FALL = 3.0F;     // минимальная высота падения для удара молний
    public static final float SLAM_BASE_DAMAGE = 30.0F;
    public static final double SLAM_RADIUS = 5.0;
    public static final int SLAM_COOLDOWN = 40 * 20;    // 40 секунд
    public static final double FLY_SPEED = 0.9;         // блоков за тик (около 18 блоков в секунду)

    public BattleAxeItem() {
        super(Tiers.NETHERITE, new Item.Properties()
                .attributes(AxeItem.createAttributes(Tiers.NETHERITE, 25.0F, -3.1F)) // итого 30 урона
                .fireResistant()
                .rarity(Rarity.EPIC));
    }

    // ---------------------------------------------------------------- ПКМ: стойка "секира вперёд"

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        player.startUsingItem(hand);
        return InteractionResultHolder.consume(stack);
    }

    /** Чтобы ПКМ по бревну не снимал кору, а запускал способность. */
    @Override
    public InteractionResult useOn(UseOnContext context) {
        return InteractionResult.PASS;
    }

    @Override
    public UseAnim getUseAnimation(ItemStack stack) {
        return UseAnim.NONE; // анимацию выдвижения рисует ClientEvents (RenderHandEvent)
    }

    @Override
    public int getUseDuration(ItemStack stack, LivingEntity entity) {
        return 72000;
    }

    /** Пока ПКМ зажата, игрок летит туда, куда смотрит. Вызывается и на клиенте (движение), и на сервере. */
    @Override
    public void onUseTick(Level level, LivingEntity living, ItemStack stack, int remainingUseDuration) {
        if (!(living instanceof Player player) || player.isPassenger()) return;
        Vec3 look = player.getLookAngle();
        // плавный разгон и поворот вслед за взглядом
        player.setDeltaMovement(player.getDeltaMovement().lerp(look.scale(FLY_SPEED), 0.35));
        // набор высоты и горизонтальный полёт не копят падение, пикирование вниз копит (для удара молний)
        if (look.y > -0.1) player.resetFallDistance();
    }

    @Override
    public void appendHoverText(ItemStack stack, Item.TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("tooltip.throwndiscs.battle_axe.use"));
        tooltip.add(Component.translatable("tooltip.throwndiscs.battle_axe.slam"));
    }

    // ---------------------------------------------------------------- искры в руке

    @Override
    public void inventoryTick(ItemStack stack, Level level, Entity entity, int slotId, boolean isSelected) {
        super.inventoryTick(stack, level, entity, slotId, isSelected);
        if (!level.isClientSide || !isSelected || !(entity instanceof LivingEntity living)) return;
        if (living.getMainHandItem() != stack) return;
        RandomSource r = level.random;
        int chance = living.isUsingItem() ? 1 : 2; // в стойке искр больше
        if (r.nextInt(chance) == 0) {
            double yaw = Math.toRadians(living.getYRot());
            double ox = -Math.sin(yaw) * 0.55 + Math.cos(yaw) * -0.35;
            double oz = Math.cos(yaw) * 0.55 + Math.sin(yaw) * -0.35;
            level.addParticle(ParticleTypes.ELECTRIC_SPARK,
                    living.getX() + ox + (r.nextDouble() - 0.5) * 0.7,
                    living.getY() + 0.9 + r.nextDouble() * 0.9,
                    living.getZ() + oz + (r.nextDouble() - 0.5) * 0.7,
                    (r.nextDouble() - 0.5) * 0.15, (r.nextDouble() - 0.5) * 0.15, (r.nextDouble() - 0.5) * 0.15);
        }
    }

    // ---------------------------------------------------------------- обычный удар и удар в падении

    private static boolean isSmashAttack(LivingEntity attacker) {
        return !attacker.onGround() && attacker.fallDistance > 1.5F;
    }

    @Override
    public boolean hurtEnemy(ItemStack stack, LivingEntity target, LivingEntity attacker) {
        boolean result = super.hurtEnemy(stack, target, attacker);
        if (!(attacker.level() instanceof ServerLevel level)) return result;
        boolean smash = isSmashAttack(attacker);
        // молния только при почти полностью заряженном ударе, чтобы не спамить
        if (!smash && attacker instanceof Player p && p.getAttackStrengthScale(0.5F) < 0.85F) return result;

        strike(level, target, attacker);
        float extra = BOLT_DAMAGE;
        if (smash) {
            strike(level, target, attacker); // вторая молния
            extra += Math.min(20.0F, attacker.fallDistance * 1.5F); // как у булавы: чем выше падение, тем больнее
            attacker.fallDistance = 0.0F;                           // и урона от падения нет
            playById(level, target.getX(), target.getY(), target.getZ(), "item.mace.smash_ground", 1.0F, 1.0F);
        }
        target.invulnerableTime = 0; // иначе кадры неуязвимости после основного удара съедят урон молнии
        target.hurt(level.damageSources().lightningBolt(), extra);
        target.setRemainingFireTicks(80);
        chain(level, target, attacker);
        return result;
    }

    private static void chain(ServerLevel level, LivingEntity target, LivingEntity attacker) {
        List<LivingEntity> near = level.getEntitiesOfClass(LivingEntity.class,
                target.getBoundingBox().inflate(CHAIN_RADIUS),
                e -> e != target && e != attacker && e.isAlive() && !e.isAlliedTo(attacker));
        near.sort((a, b) -> Double.compare(a.distanceToSqr(target), b.distanceToSqr(target)));
        Entity from = target;
        for (int i = 0; i < Math.min(CHAIN_TARGETS, near.size()); i++) {
            LivingEntity e = near.get(i);
            arc(level, from, e);
            e.hurt(level.damageSources().lightningBolt(), CHAIN_DAMAGE);
            e.setRemainingFireTicks(40);
            from = e;
        }
    }

    // ---------------------------------------------------------------- удар при приземлении (ПКМ зажата)

    /** Вызывается из BattleAxeEvents при приземлении игрока, у которого зажата ПКМ с секирой. */
    public static void slam(ServerPlayer player, ItemStack stack, float fall) {
        ServerLevel level = player.serverLevel();
        float damage = SLAM_BASE_DAMAGE + Math.min(20.0F, fall * 1.5F);

        List<LivingEntity> targets = level.getEntitiesOfClass(LivingEntity.class,
                player.getBoundingBox().inflate(SLAM_RADIUS, 2.0, SLAM_RADIUS),
                e -> e != player && e.isAlive() && !e.isAlliedTo(player));
        for (LivingEntity e : targets) {
            strike(level, e, player);
            strike(level, e, player); // две молнии в каждую цель
            e.invulnerableTime = 0;
            e.hurt(level.damageSources().playerAttack(player), damage);
            e.setRemainingFireTicks(80);
            e.knockback(1.0, player.getX() - e.getX(), player.getZ() - e.getZ());
        }

        // ударная волна: кольца искр и пыли вокруг места приземления
        for (int ring = 1; ring <= 3; ring++) {
            double rad = ring * 1.6;
            for (int a = 0; a < 360; a += 18) {
                double rx = Math.cos(Math.toRadians(a)) * rad, rz = Math.sin(Math.toRadians(a)) * rad;
                level.sendParticles(ParticleTypes.ELECTRIC_SPARK, player.getX() + rx, player.getY() + 0.1, player.getZ() + rz,
                        2, 0.1, 0.2, 0.1, 0.08);
                if (ring == 2) level.sendParticles(ParticleTypes.CLOUD, player.getX() + rx, player.getY() + 0.1, player.getZ() + rz,
                        1, 0.1, 0.05, 0.1, 0.02);
            }
        }
        playById(level, player.getX(), player.getY(), player.getZ(), "item.mace.smash_ground_heavy", 1.0F, 0.9F);
        level.playSound(null, player.getX(), player.getY(), player.getZ(),
                SoundEvents.LIGHTNING_BOLT_THUNDER, SoundSource.PLAYERS, 1.0F, 1.0F);

        player.getCooldowns().addCooldown(stack.getItem(), SLAM_COOLDOWN);
        stack.hurtAndBreak(3, player, EquipmentSlot.MAINHAND);
        player.stopUsingItem();
    }

    // ---------------------------------------------------------------- эффекты

    private static void strike(ServerLevel level, LivingEntity target, LivingEntity attacker) {
        LightningBolt bolt = EntityType.LIGHTNING_BOLT.create(level);
        if (bolt != null) {
            bolt.moveTo(target.getX(), target.getY(), target.getZ());
            bolt.setVisualOnly(true); // без поджога блоков и урона владельцу, урон наносим сами
            if (attacker instanceof ServerPlayer sp) bolt.setCause(sp);
            level.addFreshEntity(bolt);
        }
        level.sendParticles(ParticleTypes.ELECTRIC_SPARK, target.getX(), target.getY() + target.getBbHeight() * 0.5,
                target.getZ(), 30, 0.5, 0.6, 0.5, 0.3);
        level.playSound(null, target.getX(), target.getY(), target.getZ(),
                SoundEvents.LIGHTNING_BOLT_THUNDER, SoundSource.PLAYERS, 0.8F, 1.3F);
    }

    /** Дуга молнии между двумя существами: цепочка искр по прямой. */
    private static void arc(ServerLevel level, Entity a, Entity b) {
        double ax = a.getX(), ay = a.getY() + a.getBbHeight() * 0.5, az = a.getZ();
        double bx = b.getX(), by = b.getY() + b.getBbHeight() * 0.5, bz = b.getZ();
        int steps = 10;
        for (int i = 0; i <= steps; i++) {
            double t = i / (double) steps;
            level.sendParticles(ParticleTypes.ELECTRIC_SPARK,
                    ax + (bx - ax) * t, ay + (by - ay) * t, az + (bz - az) * t,
                    2, 0.12, 0.12, 0.12, 0.02);
        }
        level.playSound(null, bx, by, bz, SoundEvents.LIGHTNING_BOLT_IMPACT, SoundSource.PLAYERS, 0.6F, 1.6F);
    }

    /** Звук по id (ванильные звуки булавы), если такого нет в этой версии - ничего не играет. */
    private static void playById(ServerLevel level, double x, double y, double z, String path, float vol, float pitch) {
        SoundEvent ev = BuiltInRegistries.SOUND_EVENT.get(ResourceLocation.withDefaultNamespace(path));
        if (ev != null) level.playSound(null, x, y, z, ev, SoundSource.PLAYERS, vol, pitch);
    }
}
