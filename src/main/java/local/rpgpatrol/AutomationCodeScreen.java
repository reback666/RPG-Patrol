package local.rpgpatrol;

public final class AutomationCodeScreen extends ShareCodeScreen {
    private final PatrolMod mod;
    private final String server;
    private AutomationRule selected;
    public AutomationCodeScreen(PatrolMod mod, AutomationRulesScreen parent, AutomationRule selected) {
        super(parent); this.mod = mod; this.server = mod.serverKey(); this.selected = selected;
    }
    @Override protected boolean automation() { return true; }
    @Override protected boolean canExport() { return selected != null; }
    @Override protected String importCode(String code) {
        if (!server.equals(mod.serverKey())) throw new IllegalStateException("服务器已变化，请重新打开规则码");
        selected = mod.store.importAutomation(AutomationShareCode.decode(code));
        for (net.minecraft.client.gui.GuiButton button : buttonList) if (button.id == 3) button.enabled = true;
        return "已导入「" + selected.name + "」，默认关闭";
    }
    @Override protected String exportCode() { return AutomationShareCode.encode(selected); }
}
