package local.rpgpatrol;

import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.Minecraft;

public class PatrolButton extends GuiButton {
    public PatrolButton(int id, int x, int y, int width, int height, String text) {
        super(id, x, y, width, height, text);
    }

    @Override
    public void drawButton(Minecraft minecraft, int mouseX, int mouseY, float partialTicks) {
        if (!visible) {
            return;
        }

        hovered = mouseX >= x && mouseY >= y && mouseX < x + width && mouseY < y + height;
        int background = !enabled ? 0xFF404040 : hovered ? 0xFF505050 : 0xFF707070;
        int border = enabled && hovered ? 0xFFAAAAAA : 0xFF101010;
        paintRectangle(x, y, x + width, y + height, border);
        if (width > 2 && height > 2)
            paintRectangle(x + 1, y + 1, x + width - 1, y + height - 1, background);
        int color = enabled ? 0xFFE0E0E0 : 0xFF777777;
        String text = minecraft.fontRenderer.trimStringToWidth(displayString, Math.max(0, width - 8));
        minecraft.fontRenderer.drawString(text, x + (width - minecraft.fontRenderer.getStringWidth(text)) / 2,
                y + (height - 8) / 2, color);
    }

    protected void paintRectangle(int left, int top, int right, int bottom, int color) {
        drawRect(left, top, right, bottom, color);
    }
}
