package com.astrogreg.gregvaults.common.data.screen;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;

import java.util.List;

public final class VaultButton {

    public static final int TEXT_COLOR = 0xFF404040;

    private static final long PRESS_MILLIS = 100L;
    private static final int PANEL_COLOR = AbstractVaultScreen.VAULT_PANEL_COLOR;
    private static final int LIGHT_COLOR = AbstractVaultScreen.VAULT_EDGE_LIGHT_COLOR;
    private static final int DARK_COLOR = AbstractVaultScreen.VAULT_EDGE_DARK_COLOR;
    private static final int SUNKEN_DARK_COLOR = 0xFF373737;
    private static final int HOVER_TINT = 0x30FFFFFF;
    private static final int TEXT_HEIGHT = 8;

    private final int width;
    private final int height;
    private int x;
    private int y;
    private long pressedUntil;

    public VaultButton(int width, int height) {
        this.width = width;
        this.height = height;
    }

    // button state
    public void setPosition(int x, int y) {
        this.x = x;
        this.y = y;
    }

    public boolean isHovered(double mouseX, double mouseY) {
        return mouseX >= x && mouseX < x + width && mouseY >= y && mouseY < y + height;
    }

    public boolean isPressed() {
        return System.currentTimeMillis() < pressedUntil;
    }

    public void press() {
        pressedUntil = System.currentTimeMillis() + PRESS_MILLIS;
    }

    // drawing
    public void render(GuiGraphics graphics, Font font, int mouseX, int mouseY, String label, int textColor) {
        boolean pressed = isPressed();
        int right = x + width;
        int bottom = y + height;

        if (pressed) {
            graphics.fill(x, y, right, bottom, DARK_COLOR);
            graphics.fill(x, y, right, y + 1, SUNKEN_DARK_COLOR);
            graphics.fill(x, y, x + 1, bottom, SUNKEN_DARK_COLOR);
            graphics.fill(x, bottom - 1, right, bottom, LIGHT_COLOR);
            graphics.fill(right - 1, y, right, bottom, LIGHT_COLOR);
        } else {
            graphics.fill(x, y, right, bottom, PANEL_COLOR);
            graphics.fill(x, y, right, y + 1, LIGHT_COLOR);
            graphics.fill(x, y, x + 1, bottom, LIGHT_COLOR);
            graphics.fill(x, bottom - 1, right, bottom, DARK_COLOR);
            graphics.fill(right - 1, y, right, bottom, DARK_COLOR);
            if (isHovered(mouseX, mouseY)) graphics.fill(x + 1, y + 1, right - 1, bottom - 1, HOVER_TINT);
        }

        graphics.drawString(font, label, x + (width - font.width(label)) / 2,
                y + (height - TEXT_HEIGHT) / 2 + (pressed ? 1 : 0), textColor, false);
    }

    public void renderCross(GuiGraphics graphics, int color) {
        int innerX = x + 2;
        int innerY = y + 2;
        int innerWidth = width - 4;
        int innerHeight = height - 4;
        for (int column = 0; column < innerWidth; column++) {
            int row = innerWidth <= 1 ? 0 : column * (innerHeight - 2) / (innerWidth - 1);
            graphics.fill(innerX + column, innerY + row, innerX + column + 1, innerY + row + 2, color);
        }
    }

    public boolean renderTooltip(GuiGraphics graphics, Font font, int mouseX, int mouseY, List<Component> lines) {
        if (!isHovered(mouseX, mouseY)) return false;
        graphics.renderComponentTooltip(font, lines, mouseX, mouseY);
        return true;
    }
}
