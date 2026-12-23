package net.throwndiscs.client;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.levelgen.Heightmap;

/**
 * "Surface Thermoscan": настоящий рельеф вокруг игрока. Сетка повёрнута по взгляду: верхние ряды - впереди.
 * Берутся только загруженные чанки; в измерениях с потолком (Незер) высота ищется вниз от игрока.
 */
final class LocatorTerrain {
    static final int COLS = 52;
    static final int ROWS = 20;
    static final double COL_STEP = 2.0;
    static final double ROW_STEP = 3.0;
    static final int UNKNOWN = Integer.MIN_VALUE;

    final int[][] height = new int[ROWS][COLS];
    double originX, originY, originZ, heading;
    boolean ready;

    void sample(ClientLevel level, LocalPlayer player, double headingDeg) {
        originX = player.getX();
        originY = player.getY();
        originZ = player.getZ();
        heading = headingDeg;
        double fx = Math.sin(Math.toRadians(headingDeg));
        double fz = -Math.cos(Math.toRadians(headingDeg));
        double rx = -fz;
        double rz = fx;
        boolean ceiling = level.dimensionType().hasCeiling();
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (int row = 0; row < ROWS; row++) {
            double forward = ((ROWS - 1) * 0.5 - row) * ROW_STEP;
            for (int col = 0; col < COLS; col++) {
                double side = (col - (COLS - 1) * 0.5) * COL_STEP;
                int x = (int) Math.floor(originX + fx * forward + rx * side);
                int z = (int) Math.floor(originZ + fz * forward + rz * side);
                if (!level.hasChunk(x >> 4, z >> 4)) {
                    height[row][col] = UNKNOWN;
                } else if (ceiling) {
                    int y = (int) originY + 8;
                    int bottom = (int) originY - 32;
                    while (y > bottom && level.getBlockState(pos.set(x, y, z)).isAir()) y--;
                    height[row][col] = y + 1;
                } else {
                    height[row][col] = level.getHeight(Heightmap.Types.WORLD_SURFACE, x, z);
                }
            }
        }
        ready = true;
    }
}
