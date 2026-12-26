package local.rpgpatrol;

import java.io.IOException;
import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.gui.GuiTextField;
import org.lwjgl.input.Keyboard;

public abstract class ShareCodeScreen extends GuiScreen {

    private final GuiScreen parent;
    private GuiTextField codeField;
    private String status = "粘贴分享码后导入，也可复制对应分享码";
    private boolean failed;
    private int left;
    private int panelWidth;

    protected ShareCodeScreen(GuiScreen parent) { this.parent = parent; }
    protected abstract boolean automation();
    protected abstract String importCode(String code);
    protected abstract String exportCode();
    protected boolean canExport() { return true; }
    @Override
    public void initGui() {
        Keyboard.enableRepeatEvents(true);
        buttonList.clear();
        String previous = codeField == null ? "" : codeField.getText();
        panelWidth = PatrolScreen.panelWidth(width);
        left = (width - panelWidth) / 2;
        codeField = new GuiTextField(0, fontRenderer, left, height / 2 - 7, panelWidth, 18);
        codeField.setMaxStringLength(ShareCodeCodec.MAX_CODE_LENGTH);
        codeField.setText(previous);
        codeField.setFocused(true);
        int gap = PatrolScreen.CONTROL_GAP;
        int buttonWidth = Math.max(1, (panelWidth - gap * 3) / 4);
        int y = height - 34;
        buttonList.add(new PatrolButton(1, left, y, buttonWidth, 20, automation() ? "导入规则" : "导入路线"));
        buttonList.add(new PatrolButton(2, left + buttonWidth + gap, y, buttonWidth, 20, "粘贴剪贴板"));
        buttonList.add(new PatrolButton(3, left + (buttonWidth + gap) * 2, y, buttonWidth, 20, automation() ? "复制规则码" : "复制当前路线码"));
        buttonList.get(2).enabled = canExport();
        buttonList.add(new PatrolButton(4, left + (buttonWidth + gap) * 3, y, buttonWidth, 20, "返回"));
    }

    @Override
    protected void actionPerformed(GuiButton button) throws IOException {
        if (!button.enabled) return;
        try {
            if (button.id == 1) {
                status = importCode(codeField.getText());
                failed = false;
            } else if (button.id == 2) {
                codeField.setText(getClipboardString());
                status = "已粘贴，请点击导入";
                failed = false;
            } else if (button.id == 3) {
                String code = exportCode();
                codeField.setText(code);
                setClipboardString(code);
                status = "分享码已复制到剪贴板";
                failed = false;
            } else if (button.id == 4) {
                mc.displayGuiScreen(parent);
            }
        } catch (RuntimeException exception) {
            status = exception.getMessage() == null ? "分享码操作失败" : exception.getMessage();
            failed = true;
        }
    }

    @Override
    public void updateScreen() {
        codeField.updateCursorCounter();
    }

    @Override
    protected void mouseClicked(int mouseX, int mouseY, int mouseButton) throws IOException {
        codeField.mouseClicked(mouseX, mouseY, mouseButton);
        super.mouseClicked(mouseX, mouseY, mouseButton);
    }

    @Override
    protected void keyTyped(char typedChar, int keyCode) throws IOException {
        if (keyCode == Keyboard.KEY_ESCAPE) {
            mc.displayGuiScreen(parent);
            return;
        }
        codeField.textboxKeyTyped(typedChar, keyCode);
        super.keyTyped(typedChar, keyCode);
    }

    @Override
    public void drawScreen(int mouseX, int mouseY, float partialTicks) {
        drawDefaultBackground();
        drawCenteredString(fontRenderer, automation() ? "自动化规则码" : "路线分享码", width / 2, height / 2 - 48, 0xFFFFFF);
        drawString(fontRenderer, fontRenderer.trimStringToWidth(status, panelWidth),
                left, height / 2 - 25, failed ? 0xFF7777 : 0xDDDDDD);
        codeField.drawTextBox();
        super.drawScreen(mouseX, mouseY, partialTicks);
    }

    @Override
    public boolean doesGuiPauseGame() {
        return false;
    }

    @Override
    public void onGuiClosed() {
        Keyboard.enableRepeatEvents(false);
        super.onGuiClosed();
    }
}
