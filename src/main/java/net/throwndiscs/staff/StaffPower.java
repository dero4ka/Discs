package net.throwndiscs.staff;

import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.throwndiscs.registry.ModBlocks;

/**
 * Что умеет Посох Короля с тем или иным блоком внутри. Любой блок (в том числе из других модов) работает:
 * если для него нет особой записи ниже, действует "Ударная волна", сила которой растёт с прочностью блока.
 *
 * Сила каждой способности и список блоков - здесь, правьте как угодно.
 * Для каждого блока: способность на ПКМ (ability), перезарядка в тиках (cooldown), даёт ли полёт (flight)
 * и постоянные эффекты, пока посох в руке (passive).
 */
public final class StaffPower {
    private StaffPower() {
    }

    public enum Ability {
        COMMAND,    // выполнить команду, введённую в строку
        SHOCKWAVE,  // ударная волна вокруг (сила зависит от прочности блока)
        SMASH,      // мощный удар молотом
        TNT,        // взрыв в точке, куда смотрите
        LIGHTNING,  // молния в точку прицела
        BLINK,      // телепорт вперёд
        FROST,      // ледяная вспышка вокруг
        LEAP,       // огромный прыжок вперёд
        WEB,        // липкая паутина вокруг
        FLAME,      // огненное дыхание
        BLESS,      // благословение: бонусы себе и союзникам рядом
        REVEAL,     // подсветить всех существ вокруг
        SOUL,       // вытянуть жизнь из цели
        SONIC,      // звуковой удар лучом
        GROW,       // быстро вырастить растения вокруг точки прицела
        PULL        // притянуть всех к себе
    }

    public record Eff(Holder<MobEffect> effect, int amplifier) {
    }

    public record Power(Ability ability, int cooldown, boolean flight, List<Eff> passive) {
    }

    private static Eff e(Holder<MobEffect> effect, int amplifier) {
        return new Eff(effect, amplifier);
    }

    private static Power p(Ability ability, int cooldown, Eff... passive) {
        return new Power(ability, cooldown, false, List.of(passive));
    }

    /** Прочность блока для расчёта силы по умолчанию (неразрушимые считаем очень прочными). */
    public static float hardness(Block block) {
        float h = block.defaultBlockState().getDestroySpeed(EmptyBlockGetter.INSTANCE, BlockPos.ZERO);
        return h < 0.0F ? 50.0F : h;
    }

    public static Power of(Block block) {
        ResourceLocation key = BuiltInRegistries.BLOCK.getKey(block);
        String id = "minecraft".equals(key.getNamespace()) ? key.getPath() : "";
        BlockState state = block.defaultBlockState();

        if (block == ModBlocks.CREATIVE_GRASS.get() || block == ModBlocks.FUSED_CREATIVE_GRASS.get()) {
            return new Power(Ability.COMMAND, 5, true, List.of());
        }
        if (state.is(BlockTags.ICE)) return p(Ability.FROST, 60);
        if (state.is(BlockTags.ANVIL)) return p(Ability.SMASH, 40);
        if (state.is(BlockTags.LOGS) || state.is(BlockTags.LEAVES) || state.is(BlockTags.FLOWERS)) return p(Ability.GROW, 30);

        switch (id) {
            // ---- командные блоки: полёт и команда
            case "command_block", "chain_command_block", "repeating_command_block":
                return new Power(Ability.COMMAND, 5, true, List.of());
            // ---- взрыв, молния, телепорт
            case "tnt":
                return p(Ability.TNT, 40);
            case "lightning_rod", "copper_block", "exposed_copper", "weathered_copper", "oxidized_copper",
                 "waxed_copper_block", "waxed_exposed_copper", "waxed_weathered_copper", "waxed_oxidized_copper":
                return p(Ability.LIGHTNING, 30);
            case "obsidian", "crying_obsidian", "ender_chest", "end_stone", "end_stone_bricks", "purpur_block",
                 "end_portal_frame", "respawn_anchor":
                return p(Ability.BLINK, 15);
            case "dragon_egg":
                return p(Ability.BLINK, 10, e(MobEffects.SLOW_FALLING, 0));
            // ---- молот
            case "iron_block":
                return p(Ability.SMASH, 40, e(MobEffects.DAMAGE_RESISTANCE, 0));
            case "smithing_table", "grindstone":
                return p(Ability.SMASH, 40);
            // ---- лёд, слизь, мёд, паутина
            case "snow_block", "snow", "powder_snow":
                return p(Ability.FROST, 60);
            case "slime_block":
                return p(Ability.LEAP, 30);
            case "honey_block", "cobweb":
                return p(Ability.WEB, 60);
            // ---- огонь
            case "magma_block", "netherrack", "campfire", "soul_campfire", "torch", "nether_bricks", "red_nether_bricks":
                return p(Ability.FLAME, 40);
            case "coal_block":
                return p(Ability.FLAME, 40, e(MobEffects.FIRE_RESISTANCE, 0));
            // ---- свет, души, звук, рост, притяжение
            case "beacon":
                return p(Ability.BLESS, 600);
            case "glowstone", "sea_lantern", "redstone_lamp", "shroomlight", "jack_o_lantern", "lantern", "soul_lantern",
                 "ochre_froglight", "verdant_froglight", "pearlescent_froglight":
                return p(Ability.REVEAL, 200, e(MobEffects.NIGHT_VISION, 0));
            case "soul_sand", "soul_soil", "wither_rose":
                return p(Ability.SOUL, 40);
            case "sculk", "sculk_catalyst", "sculk_sensor", "calibrated_sculk_sensor", "sculk_shrieker":
                return p(Ability.SONIC, 60);
            case "grass_block", "dirt", "podzol", "mycelium", "moss_block", "hay_block", "melon", "pumpkin", "bone_block":
                return p(Ability.GROW, 30);
            case "lodestone":
                return p(Ability.PULL, 50);
            // ---- драгоценные блоки: ударная волна + постоянные бонусы
            case "gold_block":
                return p(Ability.SHOCKWAVE, 30, e(MobEffects.DIG_SPEED, 1));
            case "diamond_block":
                return p(Ability.SHOCKWAVE, 30, e(MobEffects.DAMAGE_BOOST, 1), e(MobEffects.DAMAGE_RESISTANCE, 0));
            case "emerald_block":
                return p(Ability.SHOCKWAVE, 30, e(MobEffects.HERO_OF_THE_VILLAGE, 0), e(MobEffects.LUCK, 1));
            case "lapis_block":
                return p(Ability.SHOCKWAVE, 30, e(MobEffects.NIGHT_VISION, 0), e(MobEffects.WATER_BREATHING, 0),
                        e(MobEffects.DOLPHINS_GRACE, 0));
            case "netherite_block":
                return p(Ability.SHOCKWAVE, 30, e(MobEffects.DAMAGE_BOOST, 1), e(MobEffects.DAMAGE_RESISTANCE, 1),
                        e(MobEffects.FIRE_RESISTANCE, 0));
            case "redstone_block":
                return p(Ability.SHOCKWAVE, 30, e(MobEffects.MOVEMENT_SPEED, 1), e(MobEffects.DIG_SPEED, 0));
            case "amethyst_block":
                return p(Ability.SHOCKWAVE, 30, e(MobEffects.REGENERATION, 0), e(MobEffects.ABSORPTION, 0));
            case "quartz_block":
                return p(Ability.SHOCKWAVE, 30, e(MobEffects.ABSORPTION, 1));
            case "bedrock":
                return p(Ability.SHOCKWAVE, 30, e(MobEffects.DAMAGE_RESISTANCE, 2));
            default:
                return p(Ability.SHOCKWAVE, 30); // любой другой блок
        }
    }
}
