package ravex.modules.hud;

import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.core.Holder;
import net.minecraft.resources.Identifier;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import ravex.gui.hudeditor.HudEditorScreen;
import ravex.mcwrapper.MinecraftWrapper;
import ravex.modules.Module;
import ravex.modules.Modules;
import ravex.modules.annotations.HudModule;
import ravex.modules.annotations.Parameter;
import ravex.modules.client.Hud;
import ravex.utility.render.ColorUtility;
import ravex.utility.render.FontRenderUtility;
import ravex.utility.render.HudRendererUtility;
import ravex.utility.render.KawaseBlur;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

@HudModule("PotionsHud")
public class PotionsHud extends Module {
    @Parameter(name = "ShowHeader")
    public boolean showHeader = true;
    @Parameter(name = "Shadow")
    public boolean shadow = false;

    private record Entry(String name, String time, Holder<MobEffect> holder, int color, boolean low) {}

    public PotionsHud() {
        super("PotionsHud", 6, 150, 108, 46);
        setX(6);
        setY(150);
        setWidth(108);
        setHeight(46);
    }

    public void render(GuiGraphics graphics, float partialTicks) {
        if (!Modules.enabled(Hud.class)) return;
        var mc = MinecraftWrapper.getWrapper();
        boolean inEditor = mc.getScreen() instanceof HudEditorScreen;

        List<Entry> entries = new ArrayList<>();
        if (mc.getPlayer() != null) {
            List<MobEffectInstance> active = new ArrayList<>(mc.getPlayer().getActiveEffects());
            active.sort(Comparator.comparingInt(MobEffectInstance::getDuration).reversed());
            for (MobEffectInstance inst : active) {
                if (!inst.showIcon() && !inst.isVisible()) continue;
                Holder<MobEffect> holder = inst.getEffect();
                String baseName = holder.value().getDisplayName().getString();
                int amp = inst.getAmplifier();
                String fullName = amp > 0 ? baseName + " " + toRoman(amp + 1) : baseName;
                String timeStr;
                boolean low = false;
                if (inst.isInfiniteDuration()) {
                    timeStr = "**:**";
                } else {
                    int totalSec = Math.max(0, inst.getDuration() / 20);
                    low = totalSec <= 10;
                    int mins = totalSec / 60;
                    int secs = totalSec % 60;
                    timeStr = String.format("%d:%02d", mins, secs);
                }
                int effectCol = 0xFF000000 | (holder.value().getColor() & 0x00FFFFFF);
                entries.add(new Entry(fullName, timeStr, holder, effectCol, low));
            }
        }

        if (entries.isEmpty()) {
            if (!inEditor) return;
            entries.add(new Entry("Resistance", "2:33", null, 0xFF9146F0, false));
            entries.add(new Entry("Fire Resistance", "2:33", null, 0xFFE49A3A, false));
        }

        int ac = ColorUtility.getActiveColor();
        String headerTitle = "Active potions";
        int minW = Math.max(96, HudRendererUtility.textWidth(headerTitle) + 28);
        int pw = minW;
        for (Entry e : entries) {
            int rowW = 6 + HudRendererUtility.textWidth(e.name) + 12 + HudRendererUtility.textWidth(e.time) + 15;
            if (rowW > pw) pw = rowW;
        }

        int headerH = showHeader ? 15 : 0;
        int rowH = 14;
        int gap = 2;
        int ph = (showHeader ? headerH + gap : 0) + entries.size() * rowH + Math.max(0, entries.size() - 1) * gap;

        setWidth(pw);
        setHeight(ph);

        int bx = getX();
        int by = getY();
        int cy = by;

        if (showHeader) {
            HudRendererUtility.drawBackground(graphics, bx, cy, pw, headerH);
            int iconSize = 10;
            int titleW = HudRendererUtility.textWidth(headerTitle);
            int groupW = iconSize + 4 + titleW;
            int startX = bx + Math.max(5, (pw - groupW) / 2);
            float iconY = cy + (headerH - iconSize) * 0.5f;
            int flaskColor = ColorUtility.interpolate(0xFFFFFFFF, ColorUtility.setAlpha(ac, 255), 0.35f);
            ravex.utility.render.TextureLoaderUtility.drawCrispHudIcon(
                graphics, ravex.utility.render.TextureLoaderUtility.POTION_FLASK_ICON,
                startX, iconY, iconSize, flaskColor);
            int titleY = cy + (headerH - HudRendererUtility.fontHeight()) / 2;
            HudRendererUtility.drawText(graphics, headerTitle, startX + iconSize + 4, titleY, 0xFFE6EAF8, shadow);
            cy += headerH + gap;
        }

        for (Entry e : entries) {
            HudRendererUtility.drawBackground(graphics, bx, cy, pw, rowH);
            int textY = cy + (rowH - HudRendererUtility.fontHeight()) / 2;
            HudRendererUtility.drawText(graphics, e.name, bx + 6, textY, 0xFFE4E8F5, shadow);

            int iconSize = 9;
            int iconX = bx + pw - 5 - iconSize;
            int iconY = cy + (rowH - iconSize) / 2;
            int timeW = HudRendererUtility.textWidth(e.time);
            int timeX = iconX - 4 - timeW;
            int timeCol = e.low ? 0xFFFF8866 : 0xFFAAB2CA;
            HudRendererUtility.drawText(graphics, e.time, timeX, textY, timeCol, shadow);

            boolean drewSprite = false;
            if (e.holder != null) {
                try {
                    Identifier sprite = Gui.getMobEffectSprite(e.holder);
                    if (sprite != null) {
                        graphics.blitSprite(RenderPipelines.GUI_TEXTURED, sprite, iconX, iconY, iconSize, iconSize);
                        drewSprite = true;
                    }
                } catch (Throwable ignored) {}
            }
            if (!drewSprite) {
                KawaseBlur.drawRoundedSolid(graphics, iconX + 2, iconY + 2, 5, 5, 2, e.color);
            }
            cy += rowH + gap;
        }
    }

    private static String toRoman(int n) {
        return switch (n) {
            case 2 -> "II";
            case 3 -> "III";
            case 4 -> "IV";
            case 5 -> "V";
            default -> String.valueOf(n);
        };
    }
}
