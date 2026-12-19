package ravex.modules.hud;

import ravex.modules.annotations.HudModule;
import ravex.modules.annotations.Parameter;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.Identifier;
import ravex.utility.render.ColorUtility;
import ravex.modules.client.Hud;
import ravex.utility.render.HudRendererUtility;
import ravex.utility.render.TextureLoaderUtility;
import ravex.utility.player.PlayerUtility;
import ravex.modules.Modules;
import ravex.gui.hudeditor.HudEditorScreen;
import ravex.mcwrapper.MinecraftWrapper;

@HudModule("CoordsHud")
public class CoordsHud extends ravex.modules.Module {
    @Parameter(name = "Shadow")
    public boolean shadow = true;
    @Parameter(name = "ColoredLabels")
    public boolean coloredLabels = true;
    @Parameter(name = "XColor", color = true)
    public int xColor = 0xFFFF4455;
    @Parameter(name = "YColor", color = true)
    public int yColor = 0xFF44FF88;
    @Parameter(name = "ZColor", color = true)
    public int zColor = 0xFF44AAFF;

    private static final Identifier ICON = TextureLoaderUtility.HUD_COORDS_WHITE;
    private static final int IS = HudRendererUtility.getIconSize();

    public CoordsHud() {
        super("CoordsHud", 6, 25, 92, 16);
        setX(6);
        setY(25);
        setWidth(92);
        setHeight(16);
    }

    public void render(GuiGraphics graphics, float partialTicks) {
        if (!Modules.enabled(Hud.class)) return;
        var player = PlayerUtility.getPlayer();
        boolean inEditor = MinecraftWrapper.getWrapper().getScreen() instanceof HudEditorScreen;
        if (player == null && !inEditor) return;

        int ac = ColorUtility.getActiveColor();
        boolean shadow = this.shadow;
        boolean colored = this.coloredLabels;
        int bx = getX(), by = getY();

        String xStr = player != null ? String.valueOf((int) Math.floor(player.getX())) : "643";
        String yStr = player != null ? String.valueOf((int) Math.floor(player.getY())) : "110";
        String zStr = player != null ? String.valueOf((int) Math.floor(player.getZ())) : "461";

        int textW;
        if (colored) {
            textW = HudRendererUtility.textWidth("X ") + HudRendererUtility.textWidth(xStr)
                + HudRendererUtility.textWidth(" Y ") + HudRendererUtility.textWidth(yStr)
                + HudRendererUtility.textWidth(" Z ") + HudRendererUtility.textWidth(zStr);
        } else {
            textW = HudRendererUtility.textWidth(xStr + " " + yStr + " " + zStr);
        }

        int pw = 5 + IS + 4 + textW + 6;
        int ph = 16;
        setWidth(pw);
        setHeight(ph);

        HudRendererUtility.drawBackground(graphics, bx, by, pw, ph);
        HudRendererUtility.drawIcon(graphics, ICON, bx + 5, by + (ph - IS) / 2, ac);

        int cx = bx + 5 + IS + 4;
        int textY = by + (ph - HudRendererUtility.fontHeight()) / 2;

        if (colored) {
            HudRendererUtility.drawText(graphics, "X ", cx, textY, xColor, shadow);
            cx += HudRendererUtility.textWidth("X ");
            HudRendererUtility.drawText(graphics, xStr, cx, textY, 0xFFE8ECF8, shadow);
            cx += HudRendererUtility.textWidth(xStr);

            HudRendererUtility.drawText(graphics, " Y ", cx, textY, yColor, shadow);
            cx += HudRendererUtility.textWidth(" Y ");
            HudRendererUtility.drawText(graphics, yStr, cx, textY, 0xFFE8ECF8, shadow);
            cx += HudRendererUtility.textWidth(yStr);

            HudRendererUtility.drawText(graphics, " Z ", cx, textY, zColor, shadow);
            cx += HudRendererUtility.textWidth(" Z ");
            HudRendererUtility.drawText(graphics, zStr, cx, textY, 0xFFE8ECF8, shadow);
        } else {
            String plain = xStr + " " + yStr + " " + zStr;
            HudRendererUtility.drawText(graphics, plain, cx, textY, 0xFFE8ECF8, shadow);
        }
    }
}
