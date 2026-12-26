package local.rpgpatrol;

public final class RouteCodeScreen extends ShareCodeScreen {
    private final PatrolMod mod;
    private final PatrolScreen parent;
    public RouteCodeScreen(PatrolMod mod, PatrolScreen parent) {
        super(parent); this.mod = mod; this.parent = parent;
    }
    @Override protected boolean automation() { return false; }
    @Override protected String importCode(String code) {
        RouteStore.Route route = RouteShareCode.decode(code);
        mod.controller.stop();
        String name = mod.store.importRoute(route);
        parent.routeImported();
        return "已导入并选中路线 " + name;
    }
    @Override protected String exportCode() { return RouteShareCode.encode(mod.store.selected()); }
}