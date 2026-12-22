package net.throwndiscs;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.throwndiscs.registry.ModEnchantments;

/**
 * Зачарование "Бур" на кирках: I - копает 2x2, II - копает 3x3 (плоскость перпендикулярно грани, по которой бьёшь).
 * Не работает при приседании. Каждый разрушенный блок тратит прочность. Блоки с содержимым (сундуки, спавнеры)
 * и слишком твёрдые по сравнению с целевым (обсидиан рядом с камнем) не трогаются.
 */
@EventBusSubscriber(modid = ThrownDiscs.MODID)
public class DrillEvents {
    private static boolean drilling = false;

    @SubscribeEvent
    public static void onBreak(BlockEvent.BreakEvent event) {
        if (drilling) return;
        if (!(event.getPlayer() instanceof ServerPlayer player)) return;
        if (player.isShiftKeyDown()) return;

        ItemStack tool = player.getMainHandItem();
        if (tool.isEmpty()) return;
        ServerLevel level = player.serverLevel();
        int lvl = ModEnchantments.level(level, tool, ModEnchantments.DRILL);
        if (lvl <= 0) return;

        BlockPos origin = event.getPos();
        float originHardness = event.getState().getDestroySpeed(level, origin);

        // грань, по которой бьёт игрок
        Direction face = null;
        Vec3 hitLoc = Vec3.atCenterOf(origin);
        HitResult hr = player.pick(player.blockInteractionRange(), 1.0F, false);
        if (hr instanceof BlockHitResult bhr && bhr.getType() == HitResult.Type.BLOCK && bhr.getBlockPos().equals(origin)) {
            face = bhr.getDirection();
            hitLoc = bhr.getLocation();
        }
        if (face == null) face = faceFromLook(player.getLookAngle());

        Direction.Axis a1;
        Direction.Axis a2;
        switch (face.getAxis()) {
            case X -> { a1 = Direction.Axis.Y; a2 = Direction.Axis.Z; }
            case Y -> { a1 = Direction.Axis.X; a2 = Direction.Axis.Z; }
            default -> { a1 = Direction.Axis.X; a2 = Direction.Axis.Y; }
        }

        int[] offs1;
        int[] offs2;
        if (lvl >= 2) {
            offs1 = new int[] {-1, 0, 1};
            offs2 = new int[] {-1, 0, 1};
        } else { // 2x2: в сторону ближайшей к точке удара четверти блока
            int s1 = hitLoc.get(a1) - origin.get(a1) >= 0.5 ? 1 : -1;
            int s2 = hitLoc.get(a2) - origin.get(a2) >= 0.5 ? 1 : -1;
            offs1 = new int[] {0, s1};
            offs2 = new int[] {0, s2};
        }

        int depth = lvl >= 3 ? 3 : 1; // III: три слоя вглубь
        Direction inward = face.getOpposite();

        drilling = true;
        try {
          for (int k = 0; k < depth; k++) {
            BlockPos layer = origin.relative(inward, k);
            for (int d1 : offs1) {
                for (int d2 : offs2) {
                    if (k == 0 && d1 == 0 && d2 == 0) continue;
                    if (tool.isEmpty() || player.getMainHandItem() != tool) return; // инструмент сломался
                    BlockPos p = shift(shift(layer, a1, d1), a2, d2);
                    BlockState st = level.getBlockState(p);
                    if (st.isAir() || st.hasBlockEntity()) continue;
                    float hardness = st.getDestroySpeed(level, p);
                    if (hardness < 0 || hardness > originHardness + 4.0F) continue;
                    if (!tool.isCorrectToolForDrops(st)) continue;
                    player.gameMode.destroyBlock(p);
                }
            }
          }
        } finally {
            drilling = false;
        }
    }

    private static BlockPos shift(BlockPos pos, Direction.Axis axis, int n) {
        if (n == 0) return pos;
        Direction dir = Direction.fromAxisAndDirection(axis,
                n > 0 ? Direction.AxisDirection.POSITIVE : Direction.AxisDirection.NEGATIVE);
        return pos.relative(dir, Math.abs(n));
    }

    /** Запасной вариант, если луч не попал в блок: грань, противоположная доминирующей оси взгляда. */
    private static Direction faceFromLook(Vec3 look) {
        double ax = Math.abs(look.x), ay = Math.abs(look.y), az = Math.abs(look.z);
        if (ay >= ax && ay >= az) return look.y > 0 ? Direction.DOWN : Direction.UP;
        if (ax >= az) return look.x > 0 ? Direction.WEST : Direction.EAST;
        return look.z > 0 ? Direction.NORTH : Direction.SOUTH;
    }
}
