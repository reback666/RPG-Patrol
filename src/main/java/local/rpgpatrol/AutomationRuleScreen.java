package local.rpgpatrol;

import java.io.IOException;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.Map;
import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.gui.GuiTextField;
import org.lwjgl.input.Keyboard;
import org.lwjgl.input.Mouse;

public final class AutomationRuleScreen extends GuiScreen {
    private final PatrolMod mod;
    private final AutomationRule original;
    private final AutomationRule draft;
    private final boolean prepend;
    private final String server;
    private final Map<AutomationRule.Action, String> timeouts = new IdentityHashMap<>();
    private GuiTextField nameField, triggerField, valueField, contextField, timeoutField;
    private int left, panelWidth, selected = -1, offset, visibleRows;
    private String error = "";
    public AutomationRuleScreen(PatrolMod mod, AutomationRule original) {
        this(mod, original, original == null ? new AutomationRule() : original, false);
    }
    public static AutomationRuleScreen loginPreset(PatrolMod mod) {
        return new AutomationRuleScreen(mod, null, AutomationRule.loginPreset(), true);
    }
    private AutomationRuleScreen(PatrolMod mod, AutomationRule original, AutomationRule initial, boolean prepend) {
        this.mod = mod; this.original = original; this.server = mod.serverKey();
        this.prepend = prepend;
        draft = initial.copy();
        if (!draft.actions.isEmpty()) selected = 0;
    }
    private AutomationRule.Action selectedAction() {
        return selected >= 0 && selected < draft.actions.size() ? draft.actions.get(selected) : null;
    }
    @Override public void initGui() {
        capture(); buttonList.clear();
        panelWidth = PatrolScreen.panelWidth(width); left = (width - panelWidth) / 2;
        visibleRows = Math.max(1, (height - 220) / 22);
        offset = Math.max(0, Math.min(offset, Math.max(0, draft.actions.size() - visibleRows)));
        addButton(button(1, left, 30, 44, draft.enabled ? "开" : "关"));
        addButton(button(2, left + 50, 30, 104, draft.trigger.label));
        nameField = field(0, left + 160, 31, panelWidth - 160, draft.name, 40, true);
        triggerField = field(1, left + 56, 59, panelWidth - 56, draft.triggerValue, 256, draft.trigger.needsValue());
        for (int row = 0; row < visibleRows && offset + row < draft.actions.size(); row++) {
            int index = offset + row;
            AutomationRule.Action action = draft.actions.get(index);
            String label = (index == selected ? "§a▶ " : "") + (index + 1) + ". " + action.summary();
            addButton(button(1000 + index, left, 86 + row * 22, panelWidth, label));
        }
        AutomationRule.Action action = selectedAction();
        int half = (panelWidth - 6) / 2;
        valueField = field(2, left, height - 116, half, action == null ? "" : action.value, 256,
                action != null && action.type.needsValue());
        contextField = field(3, left + half + 6, height - 116, half, action == null ? "" : action.context, 256,
                action != null && action.type.needsContext());
        addButton(button(3, left, height - 92, 108, action == null ? "选择操作" : action.type.label));
        addButton(button(4, left + 114, height - 92, 30, "上移"));
        addButton(button(5, left + 150, height - 92, 30, "下移"));
        addButton(button(6, left + 186, height - 92, 38, "删除"));
        addButton(button(7, left + 230, height - 92, panelWidth - 230, "添加"));
        String timeout = action == null ? "30" : timeouts.getOrDefault(action, Double.toString(action.timeoutSeconds));
        timeoutField = field(4, left + 68, height - 63, 54, timeout, 16, action != null);
        addButton(button(8, left + panelWidth - 90, height - 64, 42, "上页"));
        addButton(button(9, left + panelWidth - 42, height - 64, 42, "下页"));
        addButton(button(10, left, height - 28, half, "保存规则"));
        addButton(button(11, left + half + 6, height - 28, half, "取消返回"));
        for (GuiButton button : buttonList) {
            if (button.id >= 3 && button.id <= 6) button.enabled = action != null;
            if (button.id == 4) button.enabled = action != null && selected > 0;
            if (button.id == 5) button.enabled = action != null && selected + 1 < draft.actions.size();
            if (button.id == 8) button.enabled = offset > 0;
            if (button.id == 9) button.enabled = offset + visibleRows < draft.actions.size();
        }
    }
    private GuiButton button(int id, int x, int y, int w, String label) {
        return new PatrolButton(id, x, y, w, 20, label);
    }
    private GuiTextField field(int id, int x, int y, int w, String text, int length, boolean enabled) {
        GuiTextField field = new GuiTextField(id, fontRenderer, x, y, w, 18);
        field.setMaxStringLength(length); field.setText(text == null ? "" : text);
        field.setEnabled(enabled); field.setTextColor(enabled ? 0xFFFFFF : 0x777777);
        return field;
    }
    private void capture() {
        if (nameField == null) return;
        draft.name = nameField.getText(); draft.triggerValue = triggerField.getText();
        AutomationRule.Action action = selectedAction();
        if (action != null && valueField != null) {
            action.value = valueField.getText(); action.context = contextField.getText();
            timeouts.put(action, timeoutField.getText());
        }
    }
    private void rebuild() {
        nameField = null; triggerField = null; valueField = null; contextField = null; timeoutField = null;
        initGui();
    }
    @Override protected void actionPerformed(GuiButton button) throws IOException {
        if (!button.enabled) return;
        capture(); error = "";
        AutomationRule.Action action = selectedAction();
        if (button.id >= 1000) selected = button.id - 1000;
        else switch (button.id) {
            case 1: draft.enabled = !draft.enabled; break;
            case 2:
                draft.trigger = draft.trigger.next();
                draft.triggerValue = draft.trigger == AutomationRule.Trigger.LOW_HEALTH ? "50" : "";
                break;
            case 3:
                action.type = action.type.next(); action.value = action.type.initialValue; action.context = "";
                break;
            case 4: Collections.swap(draft.actions, selected, selected - 1); selected--; break;
            case 5: Collections.swap(draft.actions, selected, selected + 1); selected++; break;
            case 6:
                timeouts.remove(action); draft.actions.remove(selected);
                selected = Math.min(selected, draft.actions.size() - 1); break;
            case 7: draft.actions.add(new AutomationRule.Action()); selected = draft.actions.size() - 1; break;
            case 8: offset -= visibleRows; break;
            case 9: offset += visibleRows; break;
            case 10:
                if (saveRule()) { mc.displayGuiScreen(new AutomationRulesScreen(mod)); return; }
                break;
            case 11: mc.displayGuiScreen(new AutomationRulesScreen(mod)); return;
            default: break;
        }
        if ((button.id >= 3 && button.id <= 7) && selected >= 0) {
            if (selected < offset) offset = selected;
            if (selected >= offset + visibleRows) offset = selected - visibleRows + 1;
        }
        rebuild();
    }
    private boolean saveRule() {
        try {
            if (!server.equals(mod.serverKey())) throw new IllegalArgumentException("服务器已变化，请重新打开设置");
            for (AutomationRule.Action action : draft.actions)
                action.timeoutSeconds = AutomationRule.number(timeouts.getOrDefault(action,
                        Double.toString(action.timeoutSeconds)), "操作超时秒数", 0.1, 3600);
            draft.validate();
            int index = original == null ? -1 : mod.store.automationRules.indexOf(original);
            if (original != null && index < 0) throw new IllegalArgumentException("原规则已删除，请重新打开设置");
            AutomationRule saved = draft.copy();
            if (index < 0) mod.store.automationRules.add(prepend ? 0 : mod.store.automationRules.size(), saved);
            else mod.store.automationRules.set(index, saved);
            try { mod.store.save(); }
            catch (RuntimeException e) {
                if (index < 0) mod.store.automationRules.remove(saved);
                else mod.store.automationRules.set(index, original);
                throw e;
            }
            return true;
        } catch (RuntimeException e) { error = e.getMessage(); return false; }
    }
    @Override protected void mouseClicked(int x, int y, int button) throws IOException {
        for (GuiTextField field : fields()) field.mouseClicked(x, y, button);
        super.mouseClicked(x, y, button);
    }
    @Override protected void keyTyped(char ch, int key) throws IOException {
        if (key == Keyboard.KEY_ESCAPE) { mc.displayGuiScreen(new AutomationRulesScreen(mod)); return; }
        if (key == Keyboard.KEY_TAB) {
            GuiTextField[] fields = fields();
            int focused = -1;
            for (int i = 0; i < fields.length; i++) if (fields[i].isFocused()) focused = i;
            for (GuiTextField field : fields) field.setFocused(false);
            fields[(focused + 1) % fields.length].setFocused(true); return;
        }
        for (GuiTextField field : fields()) if (field.textboxKeyTyped(ch, key)) return;
        super.keyTyped(ch, key);
    }
    private GuiTextField[] fields() { return new GuiTextField[] {nameField, triggerField, valueField, contextField, timeoutField}; }
    @Override public void updateScreen() { for (GuiTextField field : fields()) field.updateCursorCounter(); }
    @Override public void handleMouseInput() throws IOException {
        super.handleMouseInput();
        int wheel = Mouse.getEventDWheel();
        if (wheel != 0) { capture(); offset += wheel < 0 ? 1 : -1; rebuild(); }
    }
    @Override public void drawScreen(int x, int y, float ticks) {
        drawDefaultBackground();
        drawString(fontRenderer, "规则编辑 · 点击类型按钮切换条件或操作", left, 10, 0xFFFFFF);
        drawString(fontRenderer, "触发参数", left, 63, 0xBBBBBB);
        AutomationRule.Action action = selectedAction();
        int half = (panelWidth - 6) / 2;
        if (draft.actions.isEmpty()) drawString(fontRenderer, "点击添加，自定义操作顺序", left, 90, 0xAAAAAA);
        drawString(fontRenderer, fontRenderer.trimStringToWidth(action == null ? "操作参数" : action.type.valueHint, half),
                left, height - 128, 0xBBBBBB);
        drawString(fontRenderer, fontRenderer.trimStringToWidth(action == null ? "关联菜单或道具" : action.type.contextHint, half),
                left + half + 6, height - 128, 0xBBBBBB);
        drawString(fontRenderer, "超时秒数", left, height - 59, 0xBBBBBB);
        for (GuiTextField field : fields()) field.drawTextBox();
        if (!error.isEmpty()) drawString(fontRenderer, fontRenderer.trimStringToWidth(error, panelWidth), left, height - 42, 0xFF7777);
        super.drawScreen(x, y, ticks);
        if (y >= 58 && y < 78 && x >= left && x < left + panelWidth)
            drawHoveringText(java.util.Arrays.asList(draft.trigger.hint, "死亡和复活各触发一次，低血量恢复后可再次触发"), x, y);
        if (y >= height - 130 && y < height - 98 && action != null)
            drawHoveringText(java.util.Arrays.asList(action.type.valueHint, action.type.contextHint,
                    "当前菜单标题填写界面顶部文字，例如主菜单",
                    "目标副本名称填在物品名称中，格子编号从 1 开始",
                    "菜单标题按包含匹配，物品名称按完整文字匹配，忽略颜色代码"), x, y);
    }
    @Override public boolean doesGuiPauseGame() { return false; }
}
