package ravex.modules.hud;

import ravex.modules.annotations.HudModule;
import ravex.modules.annotations.Parameter;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.Identifier;
import ravex.utility.render.ColorUtility;
import ravex.modules.client.Hud;
import ravex.utility.render.HudRendererUtility;
import ravex.utility.render.TextureLoaderUtility;
import ravex.mcwrapper.MinecraftWrapper;
import ravex.modules.Modules;
import ravex.gui.hudeditor.HudEditorScreen;
import ravex.utility.render.FontRenderUtility;

@HudModule("TpsHud")
public class TpsHud extends ravex.modules.Module {
    @Parameter(name = "Color", color = true)
    public int color = 0xFF44FF88;
    @Parameter(name = "Shadow")
    public boolean shadow = true;

    private static final Identifier ICON = TextureLoaderUtility.HUD_TPS_WHITE;
    private static final int IS = HudRendererUtility.getIconSize();
    private long lastRealTime = 0;
    private long lastGameTick = -1;
    private float smoothedTPS = 20.0f;

    public TpsHud() {
        super("TpsHud", 166, 25, 62, 16);
        setX(166);
        setY(25);
        setWidth(62);
        setHeight(16);
    }

    public void render(GuiGraphics graphics, float partialTicks) {
        if (!Modules.enabled(Hud.class)) return;
        var mc = MinecraftWrapper.getWrapper();
        boolean inEditor = mc.getScreen() instanceof HudEditorScreen;
        if ((mc.getPlayer() == null || mc.getLevel() == null) && !inEditor) return;

        if (mc.getLevel() != null) {
            updateTPS(mc);
        }

        int bx = getX(), by = getY();
        int col = this.color;
        boolean shadow = this.shadow;
        String text = String.format("%.0f", smoothedTPS);
        String label = " Ticks";
        int tw = HudRendererUtility.textWidth(text) + HudRendererUtility.textWidth(label);
        int pw = 5 + IS + 4 + tw + 6;
        int ph = 16;
        setWidth(pw);
        setHeight(ph);
        HudRendererUtility.drawBackground(graphics, bx, by, pw, ph);
        HudRendererUtility.drawIcon(graphics, ICON, bx + 5, by + (ph - IS) / 2, ColorUtility.getActiveColor());
        int cx = bx + 5 + IS + 4;
        int ty = by + (ph - HudRendererUtility.fontHeight()) / 2;
        HudRendererUtility.drawText(graphics, text, cx, ty, col, shadow);
        cx += HudRendererUtility.textWidth(text);
        HudRendererUtility.drawText(graphics, label, cx, ty, 0xFF9EA6BE, false);
    }

    private void updateTPS(MinecraftWrapper mc) {
        long now = System.currentTimeMillis();
        long gameTick = mc.getLevel().getGameTime();
        if (lastGameTick < 0) {
            lastGameTick = gameTick;
            lastRealTime = now;
            return;
        }
        long elapsed = now - lastRealTime;
        if (elapsed >= 1000) {
            long ticks = gameTick - lastGameTick;
            float measured = (float)(ticks * 1000.0 / elapsed);
            smoothedTPS = smoothedTPS * 0.7f + Math.min(20f, Math.max(0f, measured)) * 0.3f;
            lastGameTick = gameTick;
            lastRealTime = now;
        }
    }
}
