package ravex.modules.client;
import ravex.modules.annotations.Module;
import ravex.modules.annotations.Parameter;
import ravex.mcwrapper.MinecraftWrapper;
@Module(name = "Hud", category = "Client", enabled = true)
public class Hud {
    @Parameter(name = "HudEditor")
    public boolean hudEditor = false;
    @Parameter(name = "EditorOpacity", min = 0, max = 255, step = 1)
    public double editorOpacity = 120;
    @Parameter(name = "EditorBackground")
    public boolean editorBackground = false;
    @Parameter(name = "ShowCounter")
    public boolean showCounter = true;
    @Parameter(name = "Outlines")
    public boolean outlines = true;
    @Parameter(name = "OutlineColor", color = true)
    public int outlineColor = 0x1CFFFFFF;
    @Parameter(name = "AcrylicBlur")
    public boolean acrylicBlur = false;

    public static boolean isAcrylicBlurEnabled() {
        Hud hud = ravex.manager.ModuleManager.get(Hud.class);
        return hud != null && hud.acrylicBlur;
    }

    public static ravex.modules.Module draggingHud = null;
    public static int dragOffX = 0;
    public static int dragOffY = 0;

    public void onTick() {
        if (hudEditor) {
            hudEditor = false;
            var mc = MinecraftWrapper.getWrapper();
            if (mc.getPlayer() != null) {
                // keep the click gui as the parent, so closing the editor returns there
                net.minecraft.client.gui.screens.Screen screen = mc.getScreen();
                net.minecraft.client.gui.screens.Screen parent =
                    screen instanceof ravex.gui.clickgui.ClickGUI ? screen : null;
                mc.execute(() -> mc.setScreen(new ravex.gui.hudeditor.HudEditorScreen(parent)));
            }
        }
    }
}
