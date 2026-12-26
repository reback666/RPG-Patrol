package local.rpgpatrol;

import java.io.IOException;
import java.util.List;

import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.gui.GuiTextField;
import org.lwjgl.input.Keyboard;
import org.lwjgl.input.Mouse;

public final class PatrolScreen extends GuiScreen {
    static final int CONTROL_GAP = 3;
    private final PatrolMod mod;
    private GuiTextField nameField;
    private GuiTextField radiusField;
    private GuiTextField idleField;
    private GuiTextField walkingSlotField;
    private GuiTextField combatSlotField;
    private String error = "";
    private RouteStore.Route deleteCandidate;
    private int selectedPoint = -1;
    private int page;
    private int rows;
    private int left;
    private int panelWidth;
    private int listTop;
    private int rowHeight;
    private int statusY;
    private int idleLabelX;
    private int actionButtonWidth;

    private interface Operation {
        void run() throws Exception;
    }

    public PatrolScreen(PatrolMod mod) {
        this.mod = mod;
    }

    @Override
    public void initGui() {
        String name = nameField == null ? selectedName() : nameField.getText();
        String radius = radiusField == null
                ? Double.toString(mod.store.radius) : radiusField.getText();
        String idle = idleField == null
                ? Integer.toString(mod.store.idleSeconds) : idleField.getText();
        String walkingSlot = walkingSlotField == null
                ? Integer.toString(mod.store.walkingHotbarSlot) : walkingSlotField.getText();
        String combatSlot = combatSlotField == null
                ? Integer.toString(mod.store.combatHotbarSlot) : combatSlotField.getText();
        boolean nameFocused = nameField != null && nameField.isFocused();
        boolean radiusFocused = radiusField != null && radiusField.isFocused();
        boolean idleFocused = idleField != null && idleField.isFocused();
        boolean walkingSlotFocused = walkingSlotField != null && walkingSlotField.isFocused();
        boolean combatSlotFocused = combatSlotField != null && combatSlotField.isFocused();
        Keyboard.enableRepeatEvents(true);
        buttonList.clear();
        panelWidth = panelWidth(width);
        left = (width - panelWidth) / 2;
        rowHeight = 20;
        int top = 34;
        int gap = CONTROL_GAP;
        int sectionGap = height >= 300 ? 10 : 1;
        actionButtonWidth = Math.max(64, fontRenderer.getStringWidth("玩家和怪物") + 12);
        int navWidth = actionButtonWidth;
        int tabGap = gap;
        int tabWidth = (panelWidth - tabGap) / 2;
        button(20, left, 8, tabWidth, "自动巡路");
        button(21, left + panelWidth - tabWidth, 8, tabWidth, "自动化");
        button(1, left + panelWidth - navWidth * 2 - gap, top, navWidth, "上一条");
        button(2, left + panelWidth - navWidth, top, navWidth, "下一条");
        int codeWidth = actionButtonWidth;
        button(17, left + panelWidth - navWidth * 2 - gap * 2 - codeWidth,
                top, codeWidth, "路线码");

        int nameY = top + rowHeight + sectionGap;
        int actionWidth = actionButtonWidth;
        int nameWidth = Math.max(1, panelWidth - 3 * (actionWidth + gap));
        nameField = new GuiTextField(0, fontRenderer, left + 1, nameY + 1,
                Math.max(1, nameWidth - 2), rowHeight - 2);
        nameField.setMaxStringLength(64);
        nameField.setText(name);
        nameField.setFocused(nameFocused);
        button(3, left + nameWidth + gap, nameY, actionWidth, "创建");
        button(4, left + nameWidth + actionWidth + gap * 2, nameY, actionWidth, "重命名");
        button(5, left + nameWidth + actionWidth * 2 + gap * 3,
                nameY, actionWidth, "删除");

        int radiusY = nameY + rowHeight + sectionGap;
        int saveWidth = actionButtonWidth;
        int playerWidth = actionButtonWidth;
        int modeWidth = playerWidth;
        int settingFieldShift = 14;
        int settingLabelWidth = 54 - settingFieldShift;
        int settingFieldWidth = numericFieldWidth(panelWidth);
        int settingFieldX = left + settingLabelWidth;
        radiusField = new GuiTextField(1, fontRenderer, settingFieldX, radiusY + 1,
                settingFieldWidth, rowHeight - 2);
        radiusField.setMaxStringLength(32);
        radiusField.setText(radius);
        radiusField.setFocused(radiusFocused);
        idleLabelX = settingFieldX + settingFieldWidth + gap + settingFieldShift;
        idleField = new GuiTextField(2, fontRenderer, idleLabelX + settingLabelWidth, radiusY + 1,
                settingFieldWidth, rowHeight - 2);
        idleField.setMaxStringLength(5);
        idleField.setText(idle);
        idleField.setFocused(idleFocused);
        button(18, left + panelWidth - saveWidth - playerWidth - modeWidth - gap * 2,
                radiusY, modeWidth, mod.store.patrolMode.label);
        button(16, left + panelWidth - saveWidth - gap - playerWidth,
                radiusY, playerWidth, mod.store.detectionMode.label);
        button(6, left + panelWidth - saveWidth, radiusY, saveWidth, "保存设置");

        int slotsY = radiusY + rowHeight + sectionGap;
        int slotSaveWidth = actionButtonWidth;
        int slotFieldWidth = settingFieldWidth;
        walkingSlotField = new GuiTextField(3, fontRenderer, settingFieldX, slotsY + 1,
                slotFieldWidth, rowHeight - 2);
        walkingSlotField.setMaxStringLength(1);
        walkingSlotField.setText(walkingSlot);
        walkingSlotField.setFocused(walkingSlotFocused);
        int combatLabelX = idleLabelX;
        combatSlotField = new GuiTextField(4, fontRenderer, combatLabelX + settingLabelWidth, slotsY + 1,
                slotFieldWidth, rowHeight - 2);
        combatSlotField.setMaxStringLength(1);
        combatSlotField.setText(combatSlot);
        combatSlotField.setFocused(combatSlotFocused);
        button(19, left + panelWidth - slotSaveWidth, slotsY, slotSaveWidth, "保存栏位");

        listTop = slotsY + rowHeight + (sectionGap > gap ? 20 : 16);
        int runY = height - rowHeight - 6;
        statusY = runY - 13;
        int editY = statusY - rowHeight - gap;
        int pageY = editY - rowHeight - gap;
        rows = Math.max(1, (pageY - listTop - gap) / rowHeight);
        for (int i = 0; i < rows; i++) {
            button(1000 + i, left, listTop + i * rowHeight, panelWidth, "");
        }
        int pageWidth = actionButtonWidth;
        button(7, left, pageY, pageWidth, "上一页");
        button(8, left + panelWidth - pageWidth, pageY, pageWidth, "下一页");
        String[] edits = {"上移", "下移", "删除点", "当前位置添加"};
        int[] controlIds = {13, 14, 22, 15};
        String[] controls = {"开始 / 暂停", "停止", "跳过本站", "关闭"};
        int bottomWidth = (panelWidth - gap * 3) / 4;
        int bottomLeft = left + (panelWidth - bottomWidth * 4 - gap * 3) / 2;
        for (int i = 0; i < edits.length; i++) {
            int x = bottomLeft + i * (bottomWidth + gap);
            button(9 + i, x, editY, bottomWidth, edits[i]);
        }
        for (int i = 0; i < controls.length; i++) {
            int x = bottomLeft + i * (bottomWidth + gap);
            button(controlIds[i], x, runY, bottomWidth, controls[i]);
        }
        updateButtons();
    }

    private void button(int id, int x, int y, int buttonWidth, String text) {
        buttonList.add(new PatrolButton(id, x, y, Math.max(1, buttonWidth), rowHeight, text));
    }

    static int numericFieldWidth(int panelWidth) {
        int gap = 3;
        int saveWidth = Math.min(90, Math.max(70, panelWidth / 7));
        int playerWidth = Math.min(96, Math.max(68, panelWidth / 6));
        int previousRadiusWidth = Math.max(1,
                (panelWidth - 54 * 2 - saveWidth - playerWidth * 2 - gap * 5) / 2);
        return Math.max(1, previousRadiusWidth * 2 / 3);
    }

    static int panelWidth(int screenWidth) {
        return Math.max(1, Math.min(620, screenWidth - 16));
    }

    private String selectedName() {
        RouteStore.Route route = mod.store.selected();
        return route == null ? "" : route.name;
    }

    private int pointCount() {
        RouteStore.Route route = mod.store.selected();
        return route == null ? 0 : route.points.size();
    }

    private int pageCount() {
        return Math.max(1, (pointCount() + rows - 1) / rows);
    }

    private void updateButtons() {
        RouteStore.Route route = mod.store.selected();
        int count = pointCount();
        page = Math.max(0, Math.min(page, pageCount() - 1));
        if (selectedPoint >= count) {
            selectedPoint = -1;
        }
        if (deleteCandidate != route) {
            deleteCandidate = null;
        }
        for (GuiButton button : buttonList) {
            button.enabled = true;
            switch (button.id) {
                case 20:
                    button.enabled = false;
                    break;
                case 1:
                case 2:
                    button.enabled = mod.store.routes().size() > 1;
                    break;
                case 4:
                case 5:
                case 12:
                    button.enabled = route != null;
                    if (button.id == 5) {
                        button.displayString = deleteCandidate == null ? "删除" : "确认删除";
                    }
                    break;
                case 16:
                    button.displayString = mod.store.detectionMode.label;
                    break;
                case 18:
                    button.displayString = mod.store.patrolMode.label;
                    break;
                case 19:
                    button.enabled = route != null;
                    break;
                case 22:
                    button.enabled = mod.controller.canSkipCurrentPoint();
                    break;
                case 7:
                    button.enabled = page > 0;
                    break;
                case 8:
                    button.enabled = page + 1 < pageCount();
                    break;
                case 9:
                    button.enabled = selectedPoint > 0;
                    break;
                case 10:
                    button.enabled = selectedPoint >= 0 && selectedPoint + 1 < count;
                    break;
                case 11:
                    button.enabled = selectedPoint >= 0;
                    break;
                case 13:
                    button.enabled = count > 0;
                    break;
                default:
                    if (button.id >= 1000) {
                        int index = page * rows + button.id - 1000;
                        button.visible = index < count;
                        if (button.visible) {
                            RouteStore.Point point = route.points.get(index);
                            String text = (index == selectedPoint ? "▶ " : "")
                                    + (index + 1) + ".  " + point.x + ", " + point.y + ", "
                                    + point.z + "  维度 " + point.dimension;
                            button.displayString = fontRenderer.trimStringToWidth(text, panelWidth - 12);
                        }
                    }
                    break;
            }
        }
    }

    private void perform(Operation operation, boolean save) {
        error = "";
        try {
            operation.run();
            if (save) {
                mod.store.save();
            }
        } catch (Exception exception) {
            String detail = exception.getMessage();
            error = "操作失败：" + exception.getClass().getSimpleName()
                    + (detail == null || detail.isEmpty() ? "" : "：" + detail);
            error = error.replace('\n', ' ').replace('\r', ' ');
        }
        updateButtons();
    }

    private String enteredName() {
        String name = nameField.getText().trim();
        if (name.isEmpty()) {
            throw new IllegalArgumentException("请输入路线名称");
        }
        return name;
    }

    private void routeChanged() {
        selectedPoint = -1;
        page = 0;
        nameField.setText(selectedName());
    }

    void routeImported() {
        selectedPoint = -1;
        page = 0;
        nameField.setText(selectedName());
        updateButtons();
    }

    @Override
    protected void actionPerformed(GuiButton button) throws IOException {
        if (!button.enabled) {
            return;
        }
        if (button.id != 5) {
            deleteCandidate = null;
        }
        if (button.id >= 1000) {
            selectedPoint = page * rows + button.id - 1000;
            updateButtons();
            return;
        }
        switch (button.id) {
            case 1:
            case 2:
                perform(() -> {
                    List<RouteStore.Route> routes = mod.store.routes();
                    int index = routes.indexOf(mod.store.selected());
                    int next = (index + (button.id == 1 ? -1 : 1) + routes.size()) % routes.size();
                    mod.controller.stop();
                    mod.store.select(routes.get(next).name);
                    routeChanged();
                }, true);
                break;
            case 3:
                perform(() -> {
                    String name = enteredName();
                    mod.controller.stop();
                    mod.store.create(name);
                    mod.store.select(name);
                    routeChanged();
                }, true);
                break;
            case 4:
                perform(() -> {
                    String name = enteredName();
                    mod.controller.stop();
                    mod.store.rename(name);
                    nameField.setText(selectedName());
                }, true);
                break;
            case 5:
                if (deleteCandidate == null || deleteCandidate != mod.store.selected()) {
                    deleteCandidate = mod.store.selected();
                    updateButtons();
                    return;
                }
                deleteCandidate = null;
                perform(() -> {
                    mod.controller.stop();
                    mod.store.delete();
                    routeChanged();
                }, true);
                break;
            case 6:
                perform(() -> {
                    double radius;
                    try {
                        radius = Double.parseDouble(radiusField.getText().trim());
                    } catch (NumberFormatException exception) {
                        throw new IllegalArgumentException("检测半径请输入 0.5 到 64 的数字");
                    }
                    if (Double.isNaN(radius) || Double.isInfinite(radius) || radius < 0.5 || radius > 64) {
                        throw new IllegalArgumentException("检测半径必须在 0.5 到 64 之间");
                    }
                    int idleSeconds;
                    try {
                        idleSeconds = Integer.parseInt(idleField.getText().trim());
                    } catch (NumberFormatException exception) {
                        throw new IllegalArgumentException("空闲时长请输入 0 到 3600 的整数秒");
                    }
                    if (idleSeconds < 0 || idleSeconds > 3600) {
                        throw new IllegalArgumentException("空闲时长必须在 0 到 3600 秒之间");
                    }
                    mod.controller.stop();
                    mod.store.radius = radius;
                    mod.store.idleSeconds = idleSeconds;
                    radiusField.setText(Double.toString(radius));
                    idleField.setText(Integer.toString(idleSeconds));
                }, true);
                break;
            case 16:
                perform(() -> {
                    mod.store.detectionMode = mod.store.detectionMode.next();
                    mod.store.save();
                }, false);
                break;
            case 17:
                mc.displayGuiScreen(new RouteCodeScreen(mod, this));
                break;
            case 21:
                mc.displayGuiScreen(new AutomationScreen(mod));
                break;
            case 18:
                perform(() -> {
                    mod.store.patrolMode = mod.store.patrolMode.next();
                    mod.store.save();
                }, false);
                break;
            case 19:
                perform(() -> {
                    int walkingSlot = parseHotbarSlot(walkingSlotField.getText(), "行走栏位");
                    int combatSlot = parseHotbarSlot(combatSlotField.getText(), "战斗栏位");
                    mod.store.walkingHotbarSlot = walkingSlot;
                    mod.store.combatHotbarSlot = combatSlot;
                    mod.store.save();
                    walkingSlotField.setText(Integer.toString(walkingSlot));
                    combatSlotField.setText(Integer.toString(combatSlot));
                }, false);
                break;
            case 7:
                page--;
                updateButtons();
                break;
            case 8:
                page++;
                updateButtons();
                break;
            case 9:
            case 10:
                perform(() -> {
                    mod.controller.stop();
                    int delta = button.id == 9 ? -1 : 1;
                    mod.store.movePoint(selectedPoint, delta);
                    selectedPoint += delta;
                    page = selectedPoint / rows;
                }, true);
                break;
            case 11:
                perform(() -> {
                    mod.controller.stop();
                    mod.store.deletePoint(selectedPoint);
                    selectedPoint = Math.min(selectedPoint, pointCount() - 1);
                }, true);
                break;
            case 12:
                perform(() -> {
                    mod.controller.stop();
                    mod.recordPoint();
                    selectedPoint = pointCount() - 1;
                    page = Math.max(0, selectedPoint / rows);
                }, true);
                break;
            case 13:
                perform(() -> mod.controller.toggle(), false);
                break;
            case 14:
                perform(() -> mod.controller.stop(), false);
                break;
            case 22:
                perform(() -> mod.controller.skipCurrentPoint(), false);
                break;
            case 15:
                mc.displayGuiScreen(null);
                break;
            default:
                break;
        }
    }

    @Override
    public void updateScreen() {
        nameField.updateCursorCounter();
        radiusField.updateCursorCounter();
        idleField.updateCursorCounter();
        walkingSlotField.updateCursorCounter();
        combatSlotField.updateCursorCounter();
    }

    @Override
    protected void mouseClicked(int mouseX, int mouseY, int mouseButton) throws IOException {
        nameField.mouseClicked(mouseX, mouseY, mouseButton);
        radiusField.mouseClicked(mouseX, mouseY, mouseButton);
        idleField.mouseClicked(mouseX, mouseY, mouseButton);
        walkingSlotField.mouseClicked(mouseX, mouseY, mouseButton);
        combatSlotField.mouseClicked(mouseX, mouseY, mouseButton);
        if (nameField.isFocused() || radiusField.isFocused() || idleField.isFocused()
                || walkingSlotField.isFocused() || combatSlotField.isFocused()) {
            deleteCandidate = null;
            updateButtons();
        }
        super.mouseClicked(mouseX, mouseY, mouseButton);
    }

    @Override
    protected void keyTyped(char typedChar, int keyCode) throws IOException {
        if (keyCode == Keyboard.KEY_ESCAPE) {
            super.keyTyped(typedChar, keyCode);
            return;
        }
        if (keyCode == Keyboard.KEY_TAB) {
            if (nameField.isFocused()) {
                nameField.setFocused(false);
                radiusField.setFocused(true);
            } else if (radiusField.isFocused()) {
                radiusField.setFocused(false);
                idleField.setFocused(true);
            } else if (idleField.isFocused()) {
                idleField.setFocused(false);
                walkingSlotField.setFocused(true);
            } else if (walkingSlotField.isFocused()) {
                walkingSlotField.setFocused(false);
                combatSlotField.setFocused(true);
            } else {
                combatSlotField.setFocused(false);
                nameField.setFocused(true);
            }
            return;
        }
        if ((radiusField.isFocused() || idleField.isFocused() || walkingSlotField.isFocused()
                || combatSlotField.isFocused())
                && (keyCode == Keyboard.KEY_RETURN || keyCode == Keyboard.KEY_NUMPADENTER)) {
            for (GuiButton button : buttonList) {
                int targetId = walkingSlotField.isFocused() || combatSlotField.isFocused() ? 19 : 6;
                if (button.id == targetId) {
                    actionPerformed(button);
                    return;
                }
            }
        }
        if (nameField.textboxKeyTyped(typedChar, keyCode)
                || radiusField.textboxKeyTyped(typedChar, keyCode)
                || idleField.textboxKeyTyped(typedChar, keyCode)
                || walkingSlotField.textboxKeyTyped(typedChar, keyCode)
                || combatSlotField.textboxKeyTyped(typedChar, keyCode)) {
            deleteCandidate = null;
            updateButtons();
            return;
        }
        super.keyTyped(typedChar, keyCode);
    }

    @Override
    public void handleMouseInput() throws IOException {
        super.handleMouseInput();
        int wheel = Mouse.getEventDWheel();
        if (wheel != 0) {
            deleteCandidate = null;
            page += wheel > 0 ? -1 : 1;
            updateButtons();
        }
    }

    @Override
    public void drawScreen(int mouseX, int mouseY, float partialTicks) {
        updateButtons();
        drawDefaultBackground();
        String routeLabel = "路线：" + (mod.store.selected() == null ? "尚未创建" : selectedName());
        drawString(fontRenderer, fontRenderer.trimStringToWidth(routeLabel,
                Math.max(1, panelWidth - actionButtonWidth * 3 - CONTROL_GAP * 3)),
                left, 34 + (rowHeight - 8) / 2, 0xFFFFFF);
        drawString(fontRenderer, "检测半径", left, radiusField.y + (rowHeight - 10) / 2, 0xDDDDDD);
        drawString(fontRenderer, "空闲秒数", idleLabelX,
                radiusField.y + (rowHeight - 10) / 2, 0xDDDDDD);
        drawString(fontRenderer, "点位（点击选择）  共 " + pointCount() + " 个",
                left, listTop - 12, 0xDDDDDD);
        if (pointCount() == 0) {
            drawString(fontRenderer, "暂无点位，请先创建路线并添加当前位置。", left, listTop + 4, 0xAAAAAA);
        }
        int pageY = statusY - (rowHeight + 3) * 2;
        drawCenteredString(fontRenderer, (page + 1) + " / " + pageCount(),
                width / 2, pageY + (rowHeight - 8) / 2, 0xFFFFFF);
        String status = error.isEmpty() ? mod.controller.status() : error;
        if (status == null) {
            status = "";
        }
        drawString(fontRenderer, fontRenderer.trimStringToWidth(status, panelWidth),
                left, statusY, error.isEmpty() ? 0xAAFFAA : 0xFF7777);
        nameField.drawTextBox();
        radiusField.drawTextBox();
        idleField.drawTextBox();
        drawString(fontRenderer, "行走栏位", left, walkingSlotField.y + (rowHeight - 10) / 2, 0xDDDDDD);
        drawString(fontRenderer, "战斗栏位", idleLabelX,
                combatSlotField.y + (rowHeight - 10) / 2, 0xDDDDDD);
        walkingSlotField.drawTextBox();
        combatSlotField.drawTextBox();
        super.drawScreen(mouseX, mouseY, partialTicks);
        for (GuiButton button : buttonList) {
            if (button.id == 19 && button.isMouseOver()) {
                drawHoveringText(java.util.Arrays.asList("输入快捷栏编号 1～9，点击保存",
                        "前往站点或附近无目标时使用行走栏位；检测到目标时切换到战斗栏位",
                        "暂停或停止巡逻时恢复启动前手持的栏位"), mouseX, mouseY);
                break;
            }
            if (button.id == 18 && button.isMouseOver()) {
                drawHoveringText(java.util.Arrays.asList("点击切换巡逻顺序",
                        "循环：1 → 2 → … → 末站 → 1",
                        "往返：1 → 2 → … → 末站 → … → 2 → 1，再继续"), mouseX, mouseY);
                break;
            }
            if (button.id == 16 && button.isMouseOver()) {
                drawHoveringText(java.util.Arrays.asList("点击切换扫描检测模式，默认仅怪物",
                        "不检测：不命中任何目标",
                        "仅怪物 / 仅玩家：对应类别在场即命中",
                        "玩家或怪物：任一类别在场即命中",
                        "玩家和怪物：两类同时在检测范围内才命中",
                        "Tab 名单中的其他玩家算玩家，其余有效生物算怪物",
                        "始终排除自己、盔甲架和死亡实体"), mouseX, mouseY);
                break;
            }
        }
        if (!error.isEmpty() && mouseX >= left && mouseX <= left + panelWidth
                && mouseY >= statusY && mouseY < statusY + 11) {
            drawHoveringText(fontRenderer.listFormattedStringToWidth(error, Math.max(40, panelWidth - 24)),
                    mouseX, mouseY);
        }
    }

    @Override
    public boolean doesGuiPauseGame() {
        return false;
    }

    private static int parseHotbarSlot(String text, String label) {
        try {
            int slot = Integer.parseInt(text.trim());
            if (slot >= 1 && slot <= 9) return slot;
        } catch (NumberFormatException ignored) {
            // Keep invalid input local and report it in the menu.
        }
        throw new IllegalArgumentException(label + "请输入 1 到 9 的数字");
    }

    @Override
    public void onGuiClosed() {
        Keyboard.enableRepeatEvents(false);
        super.onGuiClosed();
    }
}
