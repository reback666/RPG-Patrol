package local.rpgpatrol;

import java.io.IOException;
import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.GuiScreen;
import org.lwjgl.input.Mouse;

public final class AutomationRulesScreen extends GuiScreen {
    private final PatrolMod mod;
    private int left, panelWidth, offset, visibleRows;
    private String error = "";
    public AutomationRulesScreen(PatrolMod mod) { this.mod = mod; }
    @Override public void initGui() {
        buttonList.clear();
        panelWidth = PatrolScreen.panelWidth(width); left = (width - panelWidth) / 2;
        visibleRows = Math.max(1, (height - 132) / 36);
        offset = Math.max(0, Math.min(offset, Math.max(0, mod.store.automationRules.size() - visibleRows)));
        for (int row = 0; row < visibleRows && offset + row < mod.store.automationRules.size(); row++) {
            int index = offset + row, y = 42 + row * 36;
            AutomationRule rule = mod.store.automationRules.get(index);
            addButton(button(1000 + index * 4, left, y, 44, rule.enabled ? "开" : "关"));
            addButton(button(1001 + index * 4, left + 50, y, panelWidth - 150, rule.name));
            addButton(button(1002 + index * 4, left + panelWidth - 44, y, 44, "删除"));
            addButton(button(1003 + index * 4, left + panelWidth - 94, y, 44, "规则码"));
        }
        GuiButton previous = button(1, left, height - 80, 42, "上页");
        previous.enabled = offset > 0; addButton(previous);
        GuiButton next = button(2, left + panelWidth - 42, height - 80, 42, "下页");
        next.enabled = offset + visibleRows < mod.store.automationRules.size(); addButton(next);
        addButton(button(6, left + 48, height - 80, 72, "导入规则码"));
        GuiButton cancel = button(3, left, height - 54, panelWidth, "停止正在执行的自动化");
        cancel.enabled = mod.automation != null && mod.automation.busy(); addButton(cancel);
        int third = (panelWidth - 12) / 3;
        addButton(button(4, left, height - 28, third, "新增规则"));
        addButton(button(7, left + third + 6, height - 28, third, "自动登录预设"));
        addButton(button(5, left + (third + 6) * 2, height - 28, third, "返回"));
    }
    private GuiButton button(int id, int x, int y, int w, String label) {
        return new PatrolButton(id, x, y, w, 20, label);
    }
    @Override protected void actionPerformed(GuiButton button) throws IOException {
        if (!button.enabled) return;
        try {
            if (button.id >= 1000) {
                int index = (button.id - 1000) / 4;
                if (index >= mod.store.automationRules.size()) return;
                AutomationRule rule = mod.store.automationRules.get(index);
                switch ((button.id - 1000) % 4) {
                    case 0:
                        boolean before = rule.enabled;
                        rule.enabled = !rule.enabled;
                        try { rule.validate(); mod.store.save(); }
                        catch (RuntimeException e) { rule.enabled = before; throw e; }
                        break;
                    case 1: mc.displayGuiScreen(new AutomationRuleScreen(mod, rule)); return;
                    case 2:
                        mod.store.automationRules.remove(index);
                        try { mod.store.save(); }
                        catch (RuntimeException e) { mod.store.automationRules.add(index, rule); throw e; }
                        break;
                    case 3: mc.displayGuiScreen(new AutomationCodeScreen(mod, this, rule)); return;
                    default: break;
                }
            } else switch (button.id) {
                case 1: offset -= visibleRows; break;
                case 2: offset += visibleRows; break;
                case 3: mod.automation.cancel("自动化已手动停止"); break;
                case 4: mc.displayGuiScreen(new AutomationRuleScreen(mod, null)); return;
                case 5: mc.displayGuiScreen(new AutomationScreen(mod)); return;
                case 6: mc.displayGuiScreen(new AutomationCodeScreen(mod, this, null)); return;
                case 7: mc.displayGuiScreen(AutomationRuleScreen.loginPreset(mod)); return;
                default: break;
            }
            error = "";
        } catch (RuntimeException e) { error = e.getMessage(); }
        initGui();
    }
    @Override public void handleMouseInput() throws IOException {
        super.handleMouseInput();
        int wheel = Mouse.getEventDWheel();
        if (wheel != 0) { offset += wheel < 0 ? 1 : -1; initGui(); }
    }
    @Override protected void keyTyped(char ch, int key) throws IOException {
        if (key == 1) mc.displayGuiScreen(new AutomationScreen(mod));
        else super.keyTyped(ch, key);
    }
    @Override public void updateScreen() {
        for (GuiButton button : buttonList) if (button.id == 3)
            button.enabled = mod.automation != null && mod.automation.busy();
    }
    @Override public void drawScreen(int mouseX, int mouseY, float ticks) {
        drawDefaultBackground();
        drawString(fontRenderer, "自定义自动化", left, 10, 0xFFFFFF);
        drawString(fontRenderer, "每条独立开关，操作按顺序执行", left, 25, 0xAAAAAA);
        for (int row = 0; row < visibleRows && offset + row < mod.store.automationRules.size(); row++) {
            AutomationRule rule = mod.store.automationRules.get(offset + row);
            String detail = rule.trigger.label + " → " + rule.actions.size() + " 个操作";
            drawString(fontRenderer, fontRenderer.trimStringToWidth(detail, panelWidth - 50),
                    left + 50, 65 + row * 36, 0xBBBBBB);
        }
        if (mod.store.automationRules.isEmpty()) drawString(fontRenderer, "点击新增规则，选择条件和操作", left, 49, 0xAAAAAA);
        String count = "共 " + mod.store.automationRules.size() + " 条";
        drawString(fontRenderer, count, left + 126, height - 75, 0xAAAAAA);
        if (!error.isEmpty()) drawString(fontRenderer, fontRenderer.trimStringToWidth(error, panelWidth), left, height - 94, 0xFF7777);
        super.drawScreen(mouseX, mouseY, ticks);
    }
    @Override public boolean doesGuiPauseGame() { return false; }
}
