package local.rpgpatrol;

import java.lang.reflect.Field;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.lang.reflect.Method;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.FontRenderer;
import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.gui.GuiTextField;

public final class PatrolScreenCheck {
    public static void main(String[] args) throws Exception {
        Path dir = Files.createTempDirectory("rpgpatrol-ui-check");
        Path config = dir.resolve("routes.json");
        try {
            Field client = Minecraft.class.getDeclaredField("instance");
            client.setAccessible(true);
            client.set(null, allocate(TestMinecraft.class));
            PatrolMod mod = allocate(PatrolMod.class);
            Field modClient = PatrolMod.class.getDeclaredField("mc");
            modClient.setAccessible(true);
            modClient.set(mod, Minecraft.getMinecraft());
            mod.store = new RouteStore(config);
            mod.store.bind("test", 20);
            RouteStore.Route route = new RouteStore.Route();
            route.name = "test";
            for (int i = 0; i < 50; i++) route.points.add(new RouteStore.Point(i, 64, 0, 0));
            mod.store.routes().add(route);
            mod.store.select("test");
            mod.controller = new PatrolController(mod);
            mod.emergencyEscape = new EmergencyEscapeController(mod);
            FontRenderer font = allocate(TestFont.class);
            font.FONT_HEIGHT = 9;
            Minecraft.getMinecraft().fontRenderer = font;
            checkButtonDrawing(font);
            for (int[] size : new int[][] {{320, 240}, {427, 240}, {640, 360}, {854, 480}, {1280, 720}}) {
                PatrolScreen patrol = new PatrolScreen(mod);
                init(patrol, font, size);
                checkButtons(patrol, font);
                checkSameWidth(patrol, 1, 2, 17, 3, 4, 5, 6, 16, 18, 19, 7, 8);
                checkSameWidth(patrol, 20, 21);
                checkSameWidth(patrol, 9, 10, 11, 12, 13, 14, 22, 15);
                int panel = PatrolScreen.panelWidth(size[0]);
                int left = (size[0] - panel) / 2;
                int fieldWidth = PatrolScreen.numericFieldWidth(panel);
                checkField(patrol, "radiusField", left + 40, fieldWidth, "4.0");
                checkField(patrol, "walkingSlotField", left + 40, fieldWidth, "2");
                checkField(patrol, "idleField", left + 97 + fieldWidth, fieldWidth, "10");
                checkField(patrol, "combatSlotField", left + 97 + fieldWidth, fieldWidth, "1");
                GuiButton detection = button(patrol, 16);
                DetectionMode initial = mod.store.detectionMode;
                for (int i = 0; i < 5; i++) {
                    DetectionMode next = mod.store.detectionMode.next();
                    patrol.actionPerformed(detection);
                    check(mod.store.detectionMode == next && detection.displayString.equals(next.label),
                            "detection button selects and displays every mode");
                }
                check(mod.store.detectionMode == initial, "detection button cycles back");
                patrol.onGuiClosed();

                AutomationScreen automation = new AutomationScreen(mod);
                init(automation, font, size);
                checkButtons(automation, font);
                checkSameWidth(automation, 1, 3);
                check(button(automation, 4).getButtonWidth() == panel, "escape toggle uses full panel width");
                for (GuiButton control : buttons(automation)) check(control.id != 2, "standalone login toggle removed");
                checkSameWidth(automation, 10, 11, 12);
                checkSameWidth(automation, 20, 21);
                GuiTextField health = field(automation, "healthField");
                check(health.y + 18 <= size[1] - 41, "automation input leaves space for validation message");
                health.setText("25.5");
                automation.actionPerformed(button(automation, 10));
                check(mod.store.emergencyHealthPercent == 25.5, "automation saves percentage from actual input");
                health.setText("101");
                automation.actionPerformed(button(automation, 10));
                check(mod.store.emergencyHealthPercent == 25.5, "automation rejects out-of-range percentage");
                RouteStore saved = new RouteStore(config);
                saved.load();
                saved.bind("test", 200);
                check(saved.emergencyHealthPercent == 25.5, "UI percentage survives save and reload");

                checkCustomAutomation(mod, font, size);

                RouteCodeScreen codes = new RouteCodeScreen(mod, patrol);
                init(codes, font, size);
                checkButtons(codes, font);
                checkSameWidth(codes, 1, 2, 3, 4);
                codes.onGuiClosed();
            }
            System.out.println("Patrol screen entry checks passed at five GUI sizes");
        } finally {
            Files.deleteIfExists(config.resolveSibling("routes.json.tmp"));
            Files.deleteIfExists(config);
            Files.delete(dir);
        }
    }

    private static void checkCustomAutomation(PatrolMod mod, FontRenderer font, int[] size) throws Exception {
        AutomationRulesScreen rules = new AutomationRulesScreen(mod);
        init(rules, font, size);
        checkButtons(rules, font);
        AutomationRuleScreen editor = new AutomationRuleScreen(mod, null);
        init(editor, font, size);
        checkButtons(editor, font);
        field(editor, "nameField").setText("死亡返回副本");
        editor.actionPerformed(button(editor, 1));
        editor.actionPerformed(button(editor, 7));
        editor.actionPerformed(button(editor, 3));
        editor.actionPerformed(button(editor, 7));
        editor.actionPerformed(button(editor, 3));
        editor.actionPerformed(button(editor, 3));
        editor.actionPerformed(button(editor, 7));
        field(editor, "valueField").setText("2.5");
        field(editor, "timeoutField").setText("5");
        editor.actionPerformed(button(editor, 4));
        checkButtons(editor, font);
        Method capture = AutomationRuleScreen.class.getDeclaredMethod("capture");
        capture.setAccessible(true); capture.invoke(editor);
        Method save = AutomationRuleScreen.class.getDeclaredMethod("saveRule");
        save.setAccessible(true);
        checkLoginPreset(mod, rules, font, size, capture, save);
        check((Boolean) save.invoke(editor), "rule saves through editor input path");
        AutomationRule rule = mod.store.automationRules.get(mod.store.automationRules.size() - 1);
        check(rule.enabled && rule.name.equals("死亡返回副本") && rule.actions.size() == 3
                && rule.actions.get(0).type == AutomationRule.Type.RESPAWN
                && rule.actions.get(1).type == AutomationRule.Type.WAIT
                && rule.actions.get(1).value.equals("2.5")
                && rule.actions.get(1).timeoutSeconds == 5
                && rule.actions.get(2).type == AutomationRule.Type.WAIT_ALIVE,
                "leading switch, action types, parameters and reorder preserve values");
        AutomationCodeScreen codes = new AutomationCodeScreen(mod, rules, rule);
        init(codes, font, size); checkButtons(codes, font);
        String code = codes.exportCode();
        field(codes, "codeField").setText(code);
        codes.actionPerformed(button(codes, 1));
        AutomationRule imported = mod.store.automationRules.get(mod.store.automationRules.size() - 1);
        check(imported != rule && !imported.enabled && imported.name.equals(rule.name + " (2)"),
                "rule code imports through actual input and button");
        codes.initGui();
        check(field(codes, "codeField").getText().equals(code), "resize preserves pasted code");
        codes.onGuiClosed(); mod.store.automationRules.remove(imported);
        AutomationCodeScreen emptyCodes = new AutomationCodeScreen(mod, rules, null);
        init(emptyCodes, font, size); checkButtons(emptyCodes, font);
        check(!button(emptyCodes, 3).enabled, "import-only entry disables empty export");
        emptyCodes.onGuiClosed();
        AutomationRuleScreen edit = new AutomationRuleScreen(mod, rule);
        init(edit, font, size);
        checkButtons(edit, font);
        edit.actionPerformed(button(edit, 6));
        check(rule.actions.size() == 3, "unsaved draft edits preserve stored rule");
        init(rules, font, size);
        checkButtons(rules, font);
        int index = mod.store.automationRules.indexOf(rule);
        rules.actionPerformed(button(rules, 1000 + index * 4));
        check(!rule.enabled, "leading rule switch persists disabled state");
        rules.actionPerformed(button(rules, 1002 + index * 4));
        check(!mod.store.automationRules.contains(rule), "rule deletion through list entry");

        for (int i = 0; i < 20; i++) editor.actionPerformed(button(editor, 7));
        checkButtons(editor, font);
        check(field(editor, "valueField").getText().equals("1"), "long action sequence scrolls to new selection");
    }

    private static void checkLoginPreset(PatrolMod mod, AutomationRulesScreen rules, FontRenderer font,
            int[] size, Method capture, Method save) throws Exception {
        int before = mod.store.automationRules.size();
        rules.actionPerformed(button(rules, 7));
        check(Minecraft.getMinecraft().currentScreen instanceof AutomationRuleScreen, "preset button opens editor");
        AutomationRuleScreen cancelled = (AutomationRuleScreen) Minecraft.getMinecraft().currentScreen;
        init(cancelled, font, size); checkButtons(cancelled, font);
        check(button(cancelled, 1).displayString.equals("关")
                && button(cancelled, 2).displayString.equals("进入服务器")
                && field(cancelled, "nameField").getText().equals("自动登录")
                && field(cancelled, "valueField").getText().equals("/login "), "preset fills normal editor fields");
        field(cancelled, "valueField").setText("/login discarded");
        cancelled.actionPerformed(button(cancelled, 11));
        RouteStore untouched = new RouteStore(getConfig(mod.store)); untouched.load(); untouched.bind("test", 20);
        check(mod.store.automationRules.size() == before && untouched.automationRules.size() == before,
                "cancelling preset changes neither list nor saved config");
        rules.actionPerformed(button(rules, 7));
        AutomationRuleScreen editor = (AutomationRuleScreen) Minecraft.getMinecraft().currentScreen;
        init(editor, font, size);
        field(editor, "valueField").setText("/login sample");
        editor.actionPerformed(button(editor, 1));
        capture.invoke(editor);
        check((Boolean) save.invoke(editor), "preset saves through ordinary rule validation");
        AutomationRule login = mod.store.automationRules.get(0);
        check(mod.store.automationRules.size() == before + 1 && login.enabled
                && login.trigger == AutomationRule.Trigger.JOIN && login.actions.get(0).value.equals("/login sample"),
                "saved login is first so other join rules run after it");
        AutomationRuleScreen edit = new AutomationRuleScreen(mod, login); init(edit, font, size);
        field(edit, "valueField").setText("/login updated"); capture.invoke(edit);
        check((Boolean) save.invoke(edit) && mod.store.automationRules.size() == before + 1
                && mod.store.automationRules.get(0).actions.get(0).value.equals("/login updated"),
                "saved preset edits as an ordinary rule without duplication");
        mod.store.automationRules.remove(0); mod.store.save();
    }
    private static Path getConfig(RouteStore store) throws Exception {
        Field file = RouteStore.class.getDeclaredField("file"); file.setAccessible(true);
        return (Path) file.get(store);
    }
    private static void init(GuiScreen screen, FontRenderer font, int[] size) throws Exception {
        Field mc = GuiScreen.class.getDeclaredField("mc");
        mc.setAccessible(true); mc.set(screen, Minecraft.getMinecraft());
        Field renderer = GuiScreen.class.getDeclaredField("fontRenderer");
        renderer.setAccessible(true);
        renderer.set(screen, font);
        screen.width = size[0];
        screen.height = size[1];
        screen.initGui();
    }

    @SuppressWarnings("unchecked")
    private static List<GuiButton> buttons(GuiScreen screen) throws Exception {
        Field list = GuiScreen.class.getDeclaredField("buttonList");
        list.setAccessible(true);
        return (List<GuiButton>)list.get(screen);
    }

    private static GuiButton button(GuiScreen screen, int id) throws Exception {
        for (GuiButton button : buttons(screen)) if (button.id == id) return button;
        throw new AssertionError("missing button " + id);
    }

    private static GuiTextField field(GuiScreen screen, String name) throws Exception {
        Class<?> owner = screen instanceof ShareCodeScreen ? ShareCodeScreen.class : screen.getClass();
        Field field = owner.getDeclaredField(name);
        field.setAccessible(true);
        return (GuiTextField)field.get(screen);
    }

    private static void checkButtonDrawing(FontRenderer font) {
        for (int id : new int[] {1, 22, 1000}) for (int width : new int[] {44, 200, 310, 620}) {
            RecordingButton button = new RecordingButton(id, width);
            for (boolean enabled : new boolean[] {false, true}) {
                button.enabled = enabled;
                for (int mouse : new int[] {0, 20}) {
                    button.paints = 0; button.drawButton(Minecraft.getMinecraft(), mouse, mouse, 0);
                    check(button.paints == 2, "all ids and widths draw bounded rectangles without vanilla texture");
                    check(button.isMouseOver() == (mouse == 20), "button hover matches bounds");
                }
            }
            button.visible = false; button.paints = 0;
            button.drawButton(Minecraft.getMinecraft(), 20, 20, 0);
            check(button.paints == 0, "hidden buttons do not draw");
        }
    }
    private static final class RecordingButton extends PatrolButton {
        int paints;
        RecordingButton(int id, int width) { super(id, 10, 10, width, 20, "button"); }
        @Override protected void paintRectangle(int left, int top, int right, int bottom, int color) {
            check(left >= x && top >= y && right <= x + getButtonWidth() && bottom <= y + 20
                    && right > left && bottom > top, "button paint stays within requested size");
            paints++;
        }
    }

    private static void checkField(GuiScreen screen, String name, int x, int width, String text) throws Exception {
        GuiTextField field = field(screen, name);
        check(field.x == x && intField(field, GuiTextField.class, "width") == width
                && intField(field, GuiTextField.class, "height") == 18 && field.getText().equals(text),
                name + " shifts left by 14 with its size and binding preserved");
    }

    private static void checkButtons(GuiScreen screen, FontRenderer font) throws Exception {
        List<GuiButton> buttons = buttons(screen);
        for (int i = 0; i < buttons.size(); i++) {
            GuiButton a = buttons.get(i);
            if (!a.visible) continue;
            int aHeight = intField(a, GuiButton.class, "height");
            check(a.x >= 0 && a.y >= 0 && a.x + a.getButtonWidth() <= screen.width && a.y + aHeight <= screen.height,
                    "button stays inside screen " + a.id + " at " + screen.width + "x" + screen.height);
            if (a.id < 1000) check(font.getStringWidth(a.displayString) + 8 <= a.getButtonWidth(),
                    "button text fits " + a.id + "/" + a.displayString);
            for (int j = i + 1; j < buttons.size(); j++) {
                GuiButton b = buttons.get(j);
                if (!b.visible) continue;
                boolean overlap = a.x < b.x + b.getButtonWidth() && b.x < a.x + a.getButtonWidth()
                        && a.y < b.y + intField(b, GuiButton.class, "height") && b.y < a.y + aHeight;
                check(!overlap, "buttons overlap " + a.id + "/" + b.id + " at " + screen.width + "x" + screen.height);
            }
        }
    }

    private static void checkSameWidth(GuiScreen screen, int... ids) throws Exception {
        int expected = button(screen, ids[0]).getButtonWidth();
        for (int id : ids) check(button(screen, id).getButtonWidth() == expected, "equal button width in group");
    }

    private static int intField(Object object, Class<?> owner, String name) throws Exception {
        Field field = owner.getDeclaredField(name);
        field.setAccessible(true);
        return field.getInt(object);
    }

    private static <T> T allocate(Class<T> type) throws Exception {
        // Avoid starting Minecraft, creating an OpenGL context, or loading user game data.
        Class<?> unsafeType = Class.forName("sun.misc.Unsafe");
        Field instance = unsafeType.getDeclaredField("theUnsafe");
        instance.setAccessible(true);
        Object unsafe = instance.get(null);
        return type.cast(unsafeType.getMethod("allocateInstance", Class.class).invoke(unsafe, type));
    }

    private static void check(boolean condition, String label) {
        if (!condition) throw new AssertionError(label);
    }

    public static final class TestMinecraft extends Minecraft {
        public TestMinecraft() { super(null); }
        @Override public void displayGuiScreen(GuiScreen screen) { currentScreen = screen; }
    }
    public static final class TestFont extends FontRenderer {
        public TestFont() { super(null, null, null, false); }
        @Override public int drawString(String text, int x, int y, int color) { return x + getStringWidth(text); }
        @Override public int getCharWidth(char ch) { return ch > 127 ? 8 : ch == ' ' ? 4 : 6; }
        @Override public int getStringWidth(String text) {
            int width = 0;
            for (int i = 0; i < text.length(); i++) width += getCharWidth(text.charAt(i));
            return width;
        }
        @Override public String trimStringToWidth(String text, int width) {
            return trimStringToWidth(text, width, false);
        }
        @Override public String trimStringToWidth(String text, int width, boolean reverse) {
            int count = 0;
            int used = 0;
            while (count < text.length()) {
                int index = reverse ? text.length() - 1 - count : count;
                used += getCharWidth(text.charAt(index));
                if (used > width) break;
                count++;
            }
            return reverse ? text.substring(text.length() - count) : text.substring(0, count);
        }
    }
}
