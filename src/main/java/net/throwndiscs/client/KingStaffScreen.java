package net.throwndiscs.client;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.network.PacketDistributor;
import net.throwndiscs.network.StaffCommandPayload;

/** Окно Посоха Короля с командным блоком: строка для команд (несколько через ";"), сохранить, вынуть блок. */
public class KingStaffScreen extends Screen {
    private final String initial;
    private EditBox box;

    public KingStaffScreen(String initial) {
        super(Component.translatable("screen.throwndiscs.staff.title"));
        this.initial = initial;
    }

    public static void open(String current) {
        Minecraft.getInstance().setScreen(new KingStaffScreen(current));
    }

    @Override
    protected void init() {
        box = new EditBox(font, width / 2 - 160, height / 2 - 10, 320, 20, Component.translatable("screen.throwndiscs.staff.title"));
        box.setMaxLength(256);
        box.setValue(initial);
        addRenderableWidget(box);
        setInitialFocus(box);
        int by = height / 2 + 18;
        addRenderableWidget(Button.builder(Component.translatable("screen.throwndiscs.staff.save"), b -> save())
                .bounds(width / 2 - 160, by, 100, 20).build());
        addRenderableWidget(Button.builder(Component.translatable("screen.throwndiscs.staff.eject"), b -> {
            PacketDistributor.sendToServer(new StaffCommandPayload(1, ""));
            onClose();
        }).bounds(width / 2 - 50, by, 100, 20).build());
        addRenderableWidget(Button.builder(Component.translatable("gui.cancel"), b -> onClose())
                .bounds(width / 2 + 60, by, 100, 20).build());
    }

    private void save() {
        PacketDistributor.sendToServer(new StaffCommandPayload(0, box.getValue()));
        onClose();
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (keyCode == InputConstants.KEY_RETURN || keyCode == InputConstants.KEY_NUMPADENTER) {
            save();
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        // super.render сам рисует размытый фон и кнопки; текст - только после него, иначе он размоется вместе с фоном
        super.render(g, mouseX, mouseY, partialTick);
        g.drawCenteredString(font, title, width / 2, height / 2 - 44, 0xFFFFC832);
        g.drawCenteredString(font, Component.translatable("screen.throwndiscs.staff.hint"), width / 2, height / 2 - 30, 0xFFAAB4C2);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
