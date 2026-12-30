package net.throwndiscs.client;

import java.util.Random;

/** Карты для неба (чистая Java): гидроэрозия, грамматика трещин и splat-веса. Пиксели в формате ABGR. */
public final class SkyMaps {
    public static final int N = 256;
    public final int[] data = new int[N * N];
    public final int[] noise = new int[N * N];
    public final int[] splat = new int[N * N];
    private final float[] height = new float[N * N];
    private final float[] flow = new float[N * N];
    private final float[] cracks = new float[N * N];

    public SkyMaps(long seed) {
        Random r = new Random(seed);
        terrain(r);
        erode(r, 45000);
        for (int i = 0; i < 11; i++) {
            crack(r, 128, 128, i * Math.PI * 2 / 11 + r.nextDouble() * 0.4, 21, 1.8F, 7);
        }
        pack(r);
    }

    private static int at(int x, int y) {
        return (y & (N - 1)) * N + (x & (N - 1));
    }

    private static float smooth(float e0, float e1, float x) {
        float t = Math.max(0, Math.min(1, (x - e0) / (e1 - e0)));
        return t * t * (3 - 2 * t);
    }

    /** Бесшовный фрактальный шум - исходный рельеф. */
    private void terrain(Random r) {
        float amp = 0.5F;
        for (int period = 4; period <= 64; period *= 2, amp *= 0.55F) {
            float[] g = new float[period * period];
            for (int i = 0; i < g.length; i++) g[i] = r.nextFloat();
            for (int y = 0; y < N; y++) {
                for (int x = 0; x < N; x++) {
                    float fx = x * period / (float) N, fy = y * period / (float) N;
                    int ix = (int) fx, iy = (int) fy;
                    float u = smooth(0, 1, fx - ix), v = smooth(0, 1, fy - iy);
                    int x1 = (ix + 1) % period, y1 = (iy + 1) % period;
                    float a = g[iy * period + ix] * (1 - u) + g[iy * period + x1] * u;
                    float b = g[y1 * period + ix] * (1 - u) + g[y1 * period + x1] * u;
                    height[y * N + x] += amp * (a * (1 - v) + b * v);
                }
            }
        }
    }

    private float sample(float[] m, float x, float y) {
        int ix = (int) Math.floor(x), iy = (int) Math.floor(y);
        float u = x - ix, v = y - iy;
        return (m[at(ix, iy)] * (1 - u) + m[at(ix + 1, iy)] * u) * (1 - v)
                + (m[at(ix, iy + 1)] * (1 - u) + m[at(ix + 1, iy + 1)] * u) * v;
    }

    private void splash(float x, float y, float amount) {
        int ix = (int) Math.floor(x), iy = (int) Math.floor(y);
        float u = x - ix, v = y - iy;
        height[at(ix, iy)] += amount * (1 - u) * (1 - v);
        height[at(ix + 1, iy)] += amount * u * (1 - v);
        height[at(ix, iy + 1)] += amount * (1 - u) * v;
        height[at(ix + 1, iy + 1)] += amount * u * v;
    }

    /** Гидравлическая эрозия каплями: капля течёт вниз, размывает склон и откладывает осадок. */
    private void erode(Random r, int drops) {
        for (int d = 0; d < drops; d++) {
            float x = r.nextFloat() * N, y = r.nextFloat() * N, dx = 0, dy = 0;
            float speed = 1, water = 1, sediment = 0;
            for (int life = 0; life < 32; life++) {
                float old = sample(height, x, y);
                float gx = sample(height, x + 1, y) - sample(height, x - 1, y);
                float gy = sample(height, x, y + 1) - sample(height, x, y - 1);
                dx = dx * 0.1F - gx * 0.9F;
                dy = dy * 0.1F - gy * 0.9F;
                float len = (float) Math.sqrt(dx * dx + dy * dy);
                if (len < 1e-6F) break;
                dx /= len;
                dy /= len;
                float nx = x + dx, ny = y + dy;
                float drop = sample(height, nx, ny) - old;
                float capacity = Math.max(-drop, 0.005F) * speed * water * 6;
                if (drop > 0 || sediment > capacity) {
                    float put = drop > 0 ? Math.min(drop, sediment) : (sediment - capacity) * 0.3F;
                    sediment -= put;
                    splash(x, y, put);
                } else {
                    float take = Math.min((capacity - sediment) * 0.35F, -drop);
                    sediment += take;
                    splash(x, y, -take);
                }
                flow[at((int) x, (int) y)] += water;
                speed = (float) Math.sqrt(Math.max(0, speed * speed - drop * 8));
                water *= 0.97F;
                x = nx;
                y = ny;
            }
        }
    }

    /** Shape grammar: Трещина -> отрезок, затем Трещина(короче, тоньше) и иногда боковая Ветвь. */
    private void crack(Random r, double x, double y, double angle, double len, float width, int depth) {
        if (depth <= 0) return;
        double mx = x + Math.cos(angle) * len * 0.5 + (r.nextDouble() - 0.5) * len * 0.35;
        double my = y + Math.sin(angle) * len * 0.5 + (r.nextDouble() - 0.5) * len * 0.35;
        double ex = x + Math.cos(angle) * len, ey = y + Math.sin(angle) * len;
        line(x, y, mx, my, width);
        line(mx, my, ex, ey, width * 0.85F);
        crack(r, ex, ey, angle + (r.nextDouble() - 0.5) * 0.7, len * 0.84, width * 0.76F, depth - 1);
        if (r.nextDouble() < 0.6) {
            double turn = (r.nextBoolean() ? 1 : -1) * (0.6 + r.nextDouble() * 0.6);
            crack(r, mx, my, angle + turn, len * 0.6, width * 0.55F, depth - 2);
        }
    }

    private void line(double x0, double y0, double x1, double y1, float width) {
        int steps = (int) (Math.hypot(x1 - x0, y1 - y0) * 2) + 1;
        int reach = (int) Math.ceil(width * 0.5F) + 6;
        for (int s = 0; s <= steps; s++) {
            double px = x0 + (x1 - x0) * s / steps, py = y0 + (y1 - y0) * s / steps;
            for (int y = (int) py - reach; y <= (int) py + reach; y++) {
                for (int x = (int) px - reach; x <= (int) px + reach; x++) {
                    if (x < 0 || y < 0 || x >= N || y >= N) continue;
                    float dist = (float) Math.hypot(x - px, y - py);
                    // поле расстояний: тонкие ветви тоже получают гладкий край
                    float v = 1 - Math.max(0, dist - width * 0.5F) / (3.5F + width * 1.5F);
                    v *= Math.min(1, 0.72F + width * 0.25F);
                    cracks[y * N + x] = Math.max(cracks[y * N + x], v);
                }
            }
        }
    }

    private static int abgr(float r, float g, float b, float a) {
        return ((int) (Math.min(1, a) * 255) << 24) | ((int) (Math.min(1, b) * 255) << 16)
                | ((int) (Math.min(1, g) * 255) << 8) | (int) (Math.min(1, r) * 255);
    }

    private void pack(Random r) {
        float min = Float.MAX_VALUE, max = -Float.MAX_VALUE, wet = 0;
        for (int i = 0; i < N * N; i++) {
            min = Math.min(min, height[i]);
            max = Math.max(max, height[i]);
            wet = Math.max(wet, flow[i]);
        }
        for (int i = 0; i < N * N; i++) height[i] = (height[i] - min) / (max - min);
        int[] random = new int[N * N];
        for (int i = 0; i < N * N; i++) random[i] = r.nextInt(256);
        for (int y = 0; y < N; y++) {
            for (int x = 0; x < N; x++) {
                int i = y * N + x;
                float e = height[i];
                float f = (float) (Math.log1p(flow[i]) / Math.log1p(wet));
                float slope = Math.min(1, (Math.abs(height[at(x + 1, y)] - e) + Math.abs(height[at(x, y + 1)] - e)) * 9);
                data[i] = abgr(e, f, cracks[i], 1);
                noise[i] = 0xFF000000 | (random[at(x + 37, y + 17)] << 8) | random[i];
                // веса материалов по высоте, склону и руслам
                splat[i] = abgr(smooth(0.42F, 0.22F, e),
                        smooth(0.25F, 0.42F, e) * smooth(0.66F, 0.48F, e) + f * 0.35F,
                        smooth(0.45F, 0.6F, e) * smooth(0.86F, 0.7F, e) + slope * 0.3F,
                        smooth(0.68F, 0.86F, e));
            }
        }
    }
}
