package local.rpgpatrol;

import java.io.IOException;
import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.gui.GuiTextField;
import org.lwjgl.input.Keyboard;

public final class AutomationScreen extends GuiScreen {
    private static final int CONTROL_HEIGHT = 20;
    private final PatrolMod mod;
    private GuiTextField healthField;
    private GuiTextField distanceField;
    private GuiTextField waitField;
    private int left;
    private int panelWidth;
    private int settingLabelY;
    private int errorY;
    private String error = "";

    public AutomationScreen(PatrolMod mod) {
        this.mod = mod;
    }

    @Override
    public void initGui() {
        buttonList.clear();
        panelWidth = PatrolScreen.panelWidth(width);
        left = (width - panelWidth) / 2;
        int gap = PatrolScreen.CONTROL_GAP;
        int tabGap = gap;
        int tabWidth = (panelWidth - tabGap) / 2;
        GuiButton patrolTab = button(20, left, 8, tabWidth, "自动巡路");
        patrolTab.enabled = true;
        addButton(patrolTab);
        GuiButton automationTab = button(21, left + panelWidth - tabWidth, 8,
                tabWidth, "自动化");
        automationTab.enabled = false;
        addButton(automationTab);

        int toggleWidth = Math.max(1, (panelWidth - gap) / 2);
        addButton(button(1, left, 38, toggleWidth, toggleLabel("自动重连", mod.store.autoReconnectEnabled)));
        addButton(button(3, left + toggleWidth + gap, 38, toggleWidth, toggleLabel("自动重生", mod.store.autoRespawnEnabled)));
        addButton(button(4, left, 62, panelWidth,
                toggleLabel("紧急脱战", mod.store.emergencyEscapeEnabled)));

        addButton(button(22, left, 86, panelWidth, "自定义自动化规则"));
        settingLabelY = 120;
        int columnWidth = panelWidth / 3;
        int fieldWidth = PatrolScreen.numericFieldWidth(panelWidth);
        healthField = field(0, left + 3, settingLabelY + 13, fieldWidth,
                Double.toString(mod.store.emergencyHealthPercent));
        distanceField = field(1, left + columnWidth + 3, settingLabelY + 13, fieldWidth,
                Integer.toString(mod.store.emergencyDistance));
        waitField = field(2, left + columnWidth * 2 + 3, settingLabelY + 13, fieldWidth,
                Integer.toString(mod.store.emergencyWaitSeconds));

        int buttonY = height - 28;
        int buttonGap = gap;
        int buttonWidth = (panelWidth - buttonGap * 2) / 3;
        addButton(button(10, left, buttonY, buttonWidth, "保存设置"));
        GuiButton cancel = button(12, left + buttonWidth + buttonGap, buttonY, buttonWidth, "取消脱战");
        cancel.enabled = mod.emergencyEscape.active();
        addButton(cancel);
        addButton(button(11, left + (buttonWidth + buttonGap) * 2, buttonY,
                buttonWidth, "返回"));
        errorY = buttonY - 13;
    }

    private GuiButton button(int id, int x, int y, int buttonWidth, String label) {
        return new PatrolButton(id, x, y, buttonWidth, CONTROL_HEIGHT, label);
    }

    private GuiTextField field(int id, int x, int y, int fieldWidth, String value) {
        GuiTextField field = new GuiTextField(id, fontRenderer, x, y, fieldWidth, 18);
        field.setMaxStringLength(id == 0 ? 32 : 8);
        field.setText(value);
        return field;
    }

    private static String toggleLabel(String name, boolean enabled) {
        return name + "：" + (enabled ? "开" : "关");
    }

    @Override
    protected void actionPerformed(GuiButton button) throws IOException {
        if (!button.enabled) return;
        switch (button.id) {
            case 20:
                returnToMenu();
                break;
            case 21:
                break;
            case 22:
                saveSettings();
                if (error.equals("设置已保存")) mc.displayGuiScreen(new AutomationRulesScreen(mod));
                break;
            case 1:
                mod.store.autoReconnectEnabled = !mod.store.autoReconnectEnabled;
                button.displayString = toggleLabel("自动重连", mod.store.autoReconnectEnabled);
                mod.store.save();
                break;
            case 3:
                mod.store.autoRespawnEnabled = !mod.store.autoRespawnEnabled;
                button.displayString = toggleLabel("自动重生", mod.store.autoRespawnEnabled);
                mod.store.save();
                break;
            case 4:
                mod.store.emergencyEscapeEnabled = !mod.store.emergencyEscapeEnabled;
                button.displayString = toggleLabel("紧急脱战", mod.store.emergencyEscapeEnabled);
                mod.store.save();
                break;
            case 10:
                saveSettings();
                break;
            case 11:
                returnToMenu();
                break;
            case 12:
                mod.emergencyEscape.cancelManually(true);
                error = "已取消脱战";
                updateCancelButton();
                break;
            default:
                break;
        }
    }

    private void updateCancelButton() {
        for (GuiButton button : buttonList) {
            if (button.id == 12) button.enabled = mod.emergencyEscape.active();
        }
    }

    private void saveSettings() {
        try {
            double health = HealthThreshold.parsePercent(healthField.getText());
            int distance = parseInteger(distanceField.getText(), "脱战距离", 1, 64);
            int waitSeconds = parseInteger(waitField.getText(), "返回等待", 0, 3600);
            mod.store.emergencyHealthPercent = health;
            mod.store.emergencyDistance = distance;
            mod.store.emergencyWaitSeconds = waitSeconds;
            mod.store.save();
            healthField.setText(Double.toString(health));
            distanceField.setText(Integer.toString(distance));
            waitField.setText(Integer.toString(waitSeconds));
            error = "设置已保存";
        } catch (IllegalArgumentException exception) {
            error = exception.getMessage();
        }
    }

    private static int parseInteger(String value, String label, int minimum, int maximum) {
        final int parsed;
        try {
            parsed = Integer.parseInt(value.trim());
        } catch (NumberFormatException exception) {
            throw new IllegalArgumentException(label + "请输入 " + minimum + " 到 " + maximum + " 的整数");
        }
        if (parsed < minimum || parsed > maximum) {
            throw new IllegalArgumentException(label + "需为 " + minimum + " 到 " + maximum);
        }
        return parsed;
    }

    private void returnToMenu() {
        mc.displayGuiScreen(new PatrolScreen(mod));
    }

    @Override
    protected void mouseClicked(int mouseX, int mouseY, int mouseButton) throws IOException {
        healthField.mouseClicked(mouseX, mouseY, mouseButton);
        distanceField.mouseClicked(mouseX, mouseY, mouseButton);
        waitField.mouseClicked(mouseX, mouseY, mouseButton);
        super.mouseClicked(mouseX, mouseY, mouseButton);
    }

    @Override
    protected void keyTyped(char typedChar, int keyCode) throws IOException {
        if (keyCode == Keyboard.KEY_ESCAPE) {
            returnToMenu();
            return;
        }
        if (healthField.textboxKeyTyped(typedChar, keyCode)
                || distanceField.textboxKeyTyped(typedChar, keyCode)
                || waitField.textboxKeyTyped(typedChar, keyCode)) return;
        super.keyTyped(typedChar, keyCode);
    }

    @Override
    public void updateScreen() {
        healthField.updateCursorCounter();
        distanceField.updateCursorCounter();
        waitField.updateCursorCounter();
        updateCancelButton();
    }

    @Override
    public void drawScreen(int mouseX, int mouseY, float partialTicks) {
        drawDefaultBackground();
        int col = panelWidth / 3;
        drawString(fontRenderer, "脱战血量（%）", left, settingLabelY, 0xFFFFFF);
        drawString(fontRenderer, "脱战距离（格）", left + col, settingLabelY, 0xFFFFFF);
        drawString(fontRenderer, "到达后等待（秒）", left + col * 2, settingLabelY, 0xFFFFFF);
        healthField.drawTextBox();
        distanceField.drawTextBox();
        waitField.drawTextBox();
        if (!error.isEmpty()) {
            int color = error.startsWith("设置已保存") || error.equals("已取消脱战") ? 0xFFAAFFAA : 0xFFFF7777;
            drawString(fontRenderer, fontRenderer.trimStringToWidth(error, panelWidth), left, errorY, color);
        }
        super.drawScreen(mouseX, mouseY, partialTicks);
        if (mouseX >= healthField.x && mouseX < healthField.x + healthField.getWidth()
                && mouseY >= healthField.y && mouseY < healthField.y + 18) {
            drawHoveringText(java.util.Arrays.asList("输入 0～100，支持小数，默认 50%",
                    "当前血量 / 最大血量低于此百分比，且扫描命中时触发",
                    "满血 200 时，25% 对应低于 50 血，50% 对应低于 100 血",
                    "等于阈值时不触发，0% 不触发"), mouseX, mouseY);
        }
    }

    @Override
    public boolean doesGuiPauseGame() {
        return false;
    }
}
