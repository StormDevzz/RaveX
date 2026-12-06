package ravex.modules.hud;

import net.minecraft.client.gui.GuiGraphics;
import ravex.gui.hudeditor.HudEditorScreen;
import ravex.mcwrapper.MinecraftWrapper;
import ravex.modules.Modules;
import ravex.modules.annotations.HudModule;
import ravex.modules.client.Hud;

@HudModule("ChatHud")
public class ChatHud extends ravex.modules.Module {
    public ChatHud() {
        super("ChatHud", 4, 250, 320, 120);
        setX(4);
        setY(250);
        setWidth(320);
        setHeight(120);
    }

    public void render(GuiGraphics graphics, float partialTicks) {
        if (!Modules.enabled(Hud.class)) return;
        setWidth(320);
        setHeight(120);
        var mc = MinecraftWrapper.getWrapper();
        if (!(mc.getScreen() instanceof HudEditorScreen)) return;

        var chat = mc.getRaw().gui.getChat();
        if (chat != null) {
            chat.render(graphics, mc.getFont(), 0, 0, 0, true, false);
        }
    }
}
