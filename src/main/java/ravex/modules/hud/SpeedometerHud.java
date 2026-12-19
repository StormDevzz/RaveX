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

@HudModule("SpeedometerHud")
public class SpeedometerHud extends ravex.modules.Module {
    @Parameter(name = "Unit", modes = {"BPS", "KMH"})
    public String unit = "BPS";
    @Parameter(name = "Shadow")
    public boolean shadow = true;

    private static final Identifier ICON = Identifier.fromNamespaceAndPath("ravex", "hud_white/speedometer");

    private final ravex.utility.render.animate.AnimationUtility.SpringAnimation speedAnim =
            new ravex.utility.render.animate.AnimationUtility.SpringAnimation(0f);
    private boolean speedInitialized = false;
    private long lastFrameNs = 0L;

    {
        speedAnim.stiffness(110f).damping(2f * (float) Math.sqrt(110f)).mass(1f);
    }

    public SpeedometerHud() {
        super("SpeedometerHud", 232, 25, 62, 16);
        setX(232);
        setY(25);
        setWidth(62);
        setHeight(16);
    }

    protected void onEnable() {
        speedInitialized = false;
        lastFrameNs = 0L;
    }

    public void render(GuiGraphics graphics, float partialTicks) {
        if (!Modules.enabled(Hud.class)) return;
        var player = PlayerUtility.getPlayer();
        boolean inEditor = MinecraftWrapper.getWrapper().getScreen() instanceof HudEditorScreen;
        if (player == null && !inEditor) return;

        String unitMode = this.unit;
        boolean shadow = this.shadow;

        double targetSpeed = 0.0;
        if (player != null) {
            double dX = player.getX() - player.xo;
            double dZ = player.getZ() - player.zo;
            double speedBps = Math.sqrt(dX * dX + dZ * dZ) * 20.0;
            targetSpeed = unitMode.equals("KMH") ? speedBps * 3.6 : speedBps;
        }

        long now = System.nanoTime();
        float delta = lastFrameNs == 0L ? 1f / 60f : Math.min(0.05f, (now - lastFrameNs) / 1_000_000_000f);
        lastFrameNs = now;
        if (!speedInitialized) {
            speedAnim.setValue((float) targetSpeed);
            speedInitialized = true;
        }
        speedAnim.setTarget((float) targetSpeed);
        speedAnim.update(delta * 1000f);
        double displaySpeed = Math.max(0.0, speedAnim.getValue());

        int activeColor = ColorUtility.getActiveColor();
        String valStr = String.format("%.1f", displaySpeed);
        String labelStr = unitMode.equals("KMH") ? " Kmh" : " Bps";

        int tw = HudRendererUtility.textWidth(valStr) + HudRendererUtility.textWidth(labelStr);
        int IS = HudRendererUtility.getIconSize();
        int pw = 5 + IS + 4 + tw + 6;
        int ph = 16;

        setWidth(pw);
        setHeight(ph);

        TextureLoaderUtility.getHudIconWhite("speedometer");

        int bx = getX(), by = getY();
        HudRendererUtility.drawBackground(graphics, bx, by, pw, ph);
        HudRendererUtility.drawIcon(graphics, ICON, bx + 5, by + (ph - IS) / 2, activeColor);

        int ix = bx + 5 + IS + 4;
        int ty = by + (ph - HudRendererUtility.fontHeight()) / 2;
        HudRendererUtility.drawText(graphics, valStr, ix, ty, 0xFFF0F3FF, shadow);
        ix += HudRendererUtility.textWidth(valStr);
        HudRendererUtility.drawText(graphics, labelStr, ix, ty, 0xFF9EA6BE, false);
    }
}
