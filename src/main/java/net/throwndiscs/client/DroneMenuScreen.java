package net.throwndiscs.client;

import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.PacketDistributor;
import net.throwndiscs.ThrownDiscs;
import net.throwndiscs.entity.DroneType;
import net.throwndiscs.item.DroneRemoteItem;
import net.throwndiscs.network.DroneMenuPayload;

/**
 * Меню выбора дрона (Shift+ПКМ с пультом): карточка на каждый вид дрона с картинкой, названием, описанием
 * и полосками характеристик. Клик по карточке выбирает дрон (выбор хранится в пульте), кнопка "Убрать дрон"
 * убирает уже выпущенный.
 */
public class DroneMenuScreen extends Screen {
    private static final int GOLD = 0xFFFFC832;
    private static final int GAP = 10;

    private DroneType selected = DroneType.HORNET;
    private int cardW, cardH, startX, cardY;

    public DroneMenuScreen() {
        super(Component.translatable("screen.throwndiscs.drone_menu.title"));
    }

    public static void open() {
        Minecraft.getInstance().setScreen(new DroneMenuScreen());
    }

    @Override
    protected void init() {
        LocalPlayer player = Minecraft.getInstance().player;
        if (player != null) {
            ItemStack stack = player.getMainHandItem();
            if (!(stack.getItem() instanceof DroneRemoteItem)) stack = player.getOffhandItem();
            selected = DroneRemoteItem.selected(stack);
        }
        int n = DroneType.values().length;
        cardW = Math.max(60, Math.min(104, (width - 40 - GAP * (n - 1)) / n));
        cardH = Math.max(120, Math.min(176, height - 90));
        startX = (width - (n * cardW + GAP * (n - 1))) / 2;
        cardY = Math.max(40, (height - cardH) / 2 - 6);
        int by = cardY + cardH + 12;
        addRenderableWidget(Button.builder(Component.translatable("screen.throwndiscs.drone_menu.dismiss"), b -> {
            PacketDistributor.sendToServer(new DroneMenuPayload(1, 0));
            onClose();
        }).bounds(width / 2 - 105, by, 100, 20).build());
        addRenderableWidget(Button.builder(Component.translatable("gui.done"), b -> onClose())
                .bounds(width / 2 + 5, by, 100, 20).build());
    }

    private int cardX(int i) {
        return startX + i * (cardW + GAP);
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        // super.render сам рисует размытый фон и кнопки; карточки - только после него, иначе они размоются
        super.render(g, mouseX, mouseY, partialTick);
        g.drawCenteredString(font, title, width / 2, 14, 0xFFFFFFFF);
        g.drawCenteredString(font, Component.translatable("screen.throwndiscs.drone_menu.subtitle"), width / 2, 26, 0xFFAAB4C2);
        DroneType[] types = DroneType.values();
        for (int i = 0; i < types.length; i++) {
            drawCard(g, types[i], cardX(i), cardY, mouseX, mouseY);
        }
    }

    private void drawCard(GuiGraphics g, DroneType t, int x, int y, int mx, int my) {
        boolean hover = mx >= x && mx < x + cardW && my >= y && my < y + cardH;
        boolean sel = t == selected;
        g.fill(x - 2, y - 2, x + cardW + 2, y + cardH + 2, sel ? GOLD : (hover ? 0xFF8899AA : 0xFF3A3F48));
        g.fill(x, y, x + cardW, y + cardH, hover ? 0xFF2B313B : 0xFF1B1F26);

        int icon = cardW - 16;
        ResourceLocation tex = ResourceLocation.fromNamespaceAndPath(ThrownDiscs.MODID, "textures/gui/drone/" + t.id + ".png");
        g.blit(tex, x + 8, y + 6, icon, icon, 0.0F, 0.0F, 64, 64, 64, 64);

        int ty = y + icon + 10;
        g.drawCenteredString(font, Component.translatable(t.nameKey()), x + cardW / 2, ty, sel ? GOLD : 0xFFFFFFFF);
        List<FormattedCharSequence> lines = font.split(Component.translatable(t.descKey()), cardW - 10);
        ty += 12;
        for (int i = 0; i < Math.min(2, lines.size()); i++) {
            g.drawString(font, lines.get(i), x + 5, ty + i * 9, 0xFF9AA4B2, false);
        }
        int by = y + cardH - 34;
        bar(g, x, by, "screen.throwndiscs.drone_menu.stat.speed", (float) (t.maxSpeed / 1.6));
        bar(g, x, by + 11, "screen.throwndiscs.drone_menu.stat.endurance", t.flightTicks / (float) DroneType.Const.BATTERY);
        bar(g, x, by + 22, "screen.throwndiscs.drone_menu.stat.agility", t.agility);
    }

    private void bar(GuiGraphics g, int x, int y, String labelKey, float value) {
        g.drawString(font, Component.translatable(labelKey), x + 5, y, 0xFFB8C2D0, false);
        int bx = x + 5 + 28;
        int bw = cardW - 10 - 28;
        g.fill(bx, y + 1, bx + bw, y + 7, 0xFF0E1014);
        g.fill(bx, y + 1, bx + Math.round(bw * Math.max(0.05F, Math.min(1.0F, value))), y + 7, 0xFF4FB6FF);
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (button == 0) {
            DroneType[] types = DroneType.values();
            for (int i = 0; i < types.length; i++) {
                int x = cardX(i);
                if (mouseX >= x && mouseX < x + cardW && mouseY >= cardY && mouseY < cardY + cardH) {
                    Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0F));
                    selected = types[i];
                    PacketDistributor.sendToServer(new DroneMenuPayload(0, types[i].ordinal()));
                    onClose();
                    return true;
                }
            }
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
