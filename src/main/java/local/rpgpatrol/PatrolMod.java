package local.rpgpatrol;

import java.io.IOException;
import java.util.Locale;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.GuiDisconnected;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.settings.KeyBinding;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.text.TextComponentString;
import net.minecraftforge.client.event.GuiScreenEvent;
import net.minecraftforge.client.event.ClientChatReceivedEvent;
import net.minecraftforge.client.event.RenderGameOverlayEvent;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.fml.client.registry.ClientRegistry;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.event.FMLInitializationEvent;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;
import org.apache.logging.log4j.LogManager;
import org.lwjgl.input.Keyboard;

@Mod(modid="rpgpatrol", name="RPG Patrol", version="1.2.10", clientSideOnly=true, acceptableRemoteVersions="*", acceptedMinecraftVersions="[1.12.2]", dependencies="required-after:mixinbooter@[12.5,)")
public final class PatrolMod {
    private final Minecraft mc=Minecraft.getMinecraft();
    public RouteStore store;
    public PatrolController controller;
    EmergencyEscapeController emergencyEscape;
    AutomationEngine automation;
    private final KeyBinding menu=new KeyBinding("key.rpgpatrol.menu", Keyboard.KEY_P, "key.categories.rpgpatrol");
    private final KeyBinding add=new KeyBinding("key.rpgpatrol.add", Keyboard.KEY_O, "key.categories.rpgpatrol");
    private final KeyBinding toggle=new KeyBinding("key.rpgpatrol.toggle", Keyboard.KEY_K, "key.categories.rpgpatrol");
    private final KeyBinding stop=new KeyBinding("key.rpgpatrol.stop", Keyboard.KEY_L, "key.categories.rpgpatrol");
    private String boundServer;
    private boolean configReady=true;
    private boolean respawnRequested;
    @Mod.EventHandler public void init(FMLInitializationEvent event) {
        store=new RouteStore(mc.gameDir.toPath().resolve("config/rpgpatrol/routes.json"));
        try { store.load(); } catch(IOException e) { configReady=false; LogManager.getLogger("RPG Patrol").error("RPG Patrol 配置读取失败，已禁止写入以保留原文件", e); }
        controller=new PatrolController(this);
        emergencyEscape=new EmergencyEscapeController(this);
        automation=new AutomationEngine(() -> store.automationRules, new MinecraftAutomation(this),
                () -> System.nanoTime()/1000000);
        for(KeyBinding key : new KeyBinding[]{menu,add,toggle,stop}) ClientRegistry.registerKeyBinding(key);
        MinecraftForge.EVENT_BUS.register(this);
    }
    public String serverKey() {
        ServerData server=mc.getCurrentServerData();
        if(server!=null) return "server:"+server.serverIP.trim().toLowerCase(Locale.ROOT);
        if(mc.getIntegratedServer()!=null) return "single:"+mc.getIntegratedServer().getFolderName();
        return "offline";
    }
    @SubscribeEvent public void tick(TickEvent.ClientTickEvent e) {
        if(e.phase!=TickEvent.Phase.END) return;
        try {
            if(mc.world!=null && mc.player!=null) {
                String key=serverKey();
                if(!key.equals(boundServer)) {
                    if(boundServer!=null) { automation.cancel("服务器已变化，自动化已取消"); controller.stop(); emergencyEscape.stop(); }
                    store.bind(key, mc.player.getMaxHealth()); boundServer=key;
                    if(!configReady) message("路线配置读取失败，请先修复 config/rpgpatrol/routes.json 并重启游戏");
                }
            }
            if(stop.isPressed()) {
                automation.cancel("自动化已手动停止");
                emergencyEscape.cancelManually(false);
                controller.stop();
                return;
            }
            if(configReady) {
                if(menu.isPressed() && mc.player!=null && mc.currentScreen==null) mc.displayGuiScreen(new PatrolScreen(this));
                if(add.isPressed() && mc.player!=null && mc.currentScreen==null) recordPoint();
                if(toggle.isPressed() && mc.currentScreen==null) {
                    if(automation.busy()) message("自动化执行中，请先按 L 停止后再手动启停巡逻");
                    else controller.toggle();
                }
                automation.tick();
                controller.tick();
                if (!automation.busy()) {
                    emergencyEscape.tick();
                    autoRespawn();
                }
            }
        } catch(RuntimeException ex) { if(automation!=null) automation.cancel("自动化发生错误，已停止"); emergencyEscape.stop(); controller.stop(); message("巡逻已停止："+ex.getMessage()); }
    }
    @SubscribeEvent public void receivedChat(ClientChatReceivedEvent event) {
        if(configReady && automation != null && event.getType() != net.minecraft.util.text.ChatType.GAME_INFO)
            automation.onChat(event.getMessage().getUnformattedText());
    }
    private void autoRespawn() {
        if(!store.autoRespawnEnabled || mc.player==null || mc.world==null) {
            respawnRequested=false;
            return;
        }
        if(mc.player.isDead || mc.player.getHealth()<=0) {
            if(!respawnRequested) {
                respawnRequested=true;
                mc.player.respawnPlayer();
            }
        } else {
            respawnRequested=false;
        }
    }
    public void recordPoint() {
        if(mc.player==null) throw new IllegalStateException("请先进入世界");
        controller.stop();
        BlockPos p=mc.player.getPosition();
        store.add(p.getX(),p.getY(),p.getZ(),mc.player.dimension);
        message("已记录第 "+store.selected().points.size()+" 个点："+p.getX()+", "+p.getY()+", "+p.getZ());
    }
    public void message(String text) { if(mc.player!=null) mc.player.sendMessage(new TextComponentString("§a[巡逻] §r"+text)); }
    @SubscribeEvent public void hud(RenderGameOverlayEvent.Text e) {
        if(mc.player!=null) {
            e.getLeft().add("§a[巡逻] §f"+controller.station());
            e.getLeft().add("§f"+controller.status()+" §7[P] 菜单 [K] 启停 "+(emergencyEscape.active()?"[L] 取消脱战并停止":"[L] 停止"));
            if(automation != null && automation.busy()) e.getLeft().add("§b[自动化] §f"+automation.status());
        }
    }
    @SubscribeEvent public void disconnectedButtons(GuiScreenEvent.InitGuiEvent.Post e) {
        if(e.getGui() instanceof GuiDisconnected && controller.enabled())
            e.getButtonList().add(new GuiButton(7351, e.getGui().width/2-100, e.getGui().height-32, 200,20,"停止巡逻和自动重连"));
    }
    @SubscribeEvent public void disconnectedClick(GuiScreenEvent.ActionPerformedEvent.Pre e) {
        if(e.getGui() instanceof GuiDisconnected) controller.stop();
    }
    @SubscribeEvent public void disconnectedText(GuiScreenEvent.DrawScreenEvent.Post e) {
        if(e.getGui() instanceof GuiDisconnected && controller.enabled())
            mc.fontRenderer.drawStringWithShadow("[巡逻] "+controller.status(),10,10,0xffffff);
    }
}
