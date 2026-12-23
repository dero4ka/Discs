package net.throwndiscs.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.RenderType;
import org.joml.Matrix4f;

/**
 * Примитивы экрана локатора: линии под любым углом, дуги и градиенты, которых нет в GuiGraphics.fill.
 * Всё идёт четырёхугольниками в RenderType.gui(); порядок вершин выравнивается сам, иначе грань отсечётся.
 */
final class LocatorDraw {
    static final int BRIGHT = 0xFF8CFF96;
    static final int MAIN = 0xFF33EE4F;
    static final int DIM = 0xFF1F9A34;
    static final int FAINT = 0xFF0F5520;

    private final GuiGraphics g;
    private final Font font;

    LocatorDraw(GuiGraphics g, Font font) {
        this.g = g;
        this.font = font;
    }

    static int alpha(int color, float alpha) {
        int a = Math.max(0, Math.min(255, Math.round(((color >>> 24) & 255) * alpha)));
        return (a << 24) | (color & 0xFFFFFF);
    }

    // ------------------------------------------------------------------ геометрия

    void quad(float x0, float y0, int c0, float x1, float y1, int c1,
              float x2, float y2, int c2, float x3, float y3, int c3) {
        Matrix4f m = g.pose().last().pose();
        VertexConsumer vc = g.bufferSource().getBuffer(RenderType.gui());
        float area = x0 * y1 - x1 * y0 + x1 * y2 - x2 * y1 + x2 * y3 - x3 * y2 + x3 * y0 - x0 * y3;
        if (area <= 0.0F) {
            vc.addVertex(m, x0, y0, 0.0F).setColor(c0);
            vc.addVertex(m, x1, y1, 0.0F).setColor(c1);
            vc.addVertex(m, x2, y2, 0.0F).setColor(c2);
            vc.addVertex(m, x3, y3, 0.0F).setColor(c3);
        } else {
            vc.addVertex(m, x3, y3, 0.0F).setColor(c3);
            vc.addVertex(m, x2, y2, 0.0F).setColor(c2);
            vc.addVertex(m, x1, y1, 0.0F).setColor(c1);
            vc.addVertex(m, x0, y0, 0.0F).setColor(c0);
        }
    }

    void rect(float x, float y, float w, float h, int color) {
        quad(x, y, color, x, y + h, color, x + w, y + h, color, x + w, y, color);
    }

    void gradientV(float x, float y, float w, float h, int top, int bottom) {
        quad(x, y, top, x, y + h, bottom, x + w, y + h, bottom, x + w, y, top);
    }

    void gradientH(float x, float y, float w, float h, int left, int right) {
        quad(x, y, left, x, y + h, left, x + w, y + h, right, x + w, y, right);
    }

    void line(float x0, float y0, float x1, float y1, float width, int color) {
        float dx = x1 - x0;
        float dy = y1 - y0;
        float len = (float) Math.sqrt(dx * dx + dy * dy);
        if (len < 0.001F) return;
        float nx = -dy / len * width * 0.5F;
        float ny = dx / len * width * 0.5F;
        quad(x0 + nx, y0 + ny, color, x1 + nx, y1 + ny, color, x1 - nx, y1 - ny, color, x0 - nx, y0 - ny, color);
    }

    /** Линия со свечением, как на люминофоре. */
    void glow(float x0, float y0, float x1, float y1, float width, int color) {
        line(x0, y0, x1, y1, width * 3.5F, alpha(color, 0.14F));
        line(x0, y0, x1, y1, width, color);
    }

    void triangle(float x0, float y0, float x1, float y1, float x2, float y2, int color) {
        quad(x0, y0, color, x1, y1, color, x2, y2, color, x2, y2, color);
    }

    /** Точка на окружности: угол в градусах, 0 - вверх, по часовой стрелке. */
    static float px(float cx, float radius, double deg) {
        return cx + (float) Math.sin(Math.toRadians(deg)) * radius;
    }

    static float py(float cy, float radius, double deg) {
        return cy - (float) Math.cos(Math.toRadians(deg)) * radius;
    }

    void ring(float cx, float cy, float radius, float width, int color) {
        int steps = Math.max(16, Math.min(180, (int) (radius * 1.2F)));
        float in = radius - width * 0.5F;
        float out = radius + width * 0.5F;
        for (int i = 0; i < steps; i++) {
            double a = i * 360.0 / steps;
            double b = (i + 1) * 360.0 / steps;
            quad(px(cx, out, a), py(cy, out, a), color, px(cx, in, a), py(cy, in, a), color,
                    px(cx, in, b), py(cy, in, b), color, px(cx, out, b), py(cy, out, b), color);
        }
    }

    void disc(float cx, float cy, float radius, int center, int edge) {
        int steps = Math.max(12, Math.min(96, (int) radius));
        for (int i = 0; i < steps; i++) {
            double a = i * 360.0 / steps;
            double b = (i + 1) * 360.0 / steps;
            quad(cx, cy, center, px(cx, radius, a), py(cy, radius, a), edge,
                    px(cx, radius, b), py(cy, radius, b), edge, cx, cy, center);
        }
    }

    /** Контур с тонким вторым краем и срезанными углами. */
    void frame(float x, float y, float w, float h, int color) {
        float c = 4.0F;
        outline(x, y, w, h, c, 1.2F, color);
        outline(x + 2.5F, y + 2.5F, w - 5.0F, h - 5.0F, c - 1.5F, 0.6F, alpha(color, 0.4F));
    }

    private void outline(float x, float y, float w, float h, float c, float width, int color) {
        line(x + c, y, x + w - c, y, width, color);
        line(x + w - c, y, x + w, y + c, width, color);
        line(x + w, y + c, x + w, y + h - c, width, color);
        line(x + w, y + h - c, x + w - c, y + h, width, color);
        line(x + w - c, y + h, x + c, y + h, width, color);
        line(x + c, y + h, x, y + h - c, width, color);
        line(x, y + h - c, x, y + c, width, color);
        line(x, y + c, x + c, y, width, color);
    }

    // ------------------------------------------------------------------ текст

    float width(String s, float scale) {
        return font.width(s) * scale;
    }

    void text(String s, float x, float y, float scale, int color) {
        if ((color >>> 24) < 8) return; // почти нулевую прозрачность Minecraft рисует непрозрачной
        PoseStack ps = g.pose();
        ps.pushPose();
        ps.translate(x, y, 0.0F);
        ps.scale(scale, scale, 1.0F);
        g.drawString(font, s, 0, 0, color, false);
        ps.popPose();
    }

    void textC(String s, float cx, float y, float scale, int color) {
        text(s, cx - width(s, scale) * 0.5F, y, scale, color);
    }

    void textR(String s, float right, float y, float scale, int color) {
        text(s, right - width(s, scale), y, scale, color);
    }

    /** Текст, ужатый по ширине: длинные подписи (ники, переводы) не вылезают из рамки. */
    void textFit(String s, float x, float y, float scale, float maxWidth, int color) {
        float w = width(s, scale);
        text(s, x, y, w > maxWidth ? scale * maxWidth / w : scale, color);
    }

    void textFitC(String s, float cx, float y, float scale, float maxWidth, int color) {
        float w = width(s, scale);
        float k = w > maxWidth ? scale * maxWidth / w : scale;
        textC(s, cx, y, k, color);
    }
}
