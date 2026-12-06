package ravex.modules.hud;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import ravex.gui.hudeditor.HudEditorScreen;
import ravex.mcwrapper.MinecraftWrapper;
import ravex.modules.Modules;
import ravex.modules.annotations.HudModule;
import ravex.modules.annotations.Parameter;
import ravex.modules.client.Hud;
import ravex.utility.render.ColorUtility;
import ravex.utility.render.FontRenderUtility;
import ravex.utility.render.HudRendererUtility;
import ravex.utility.render.KawaseBlur;

@HudModule("ArmorHud")
public class ArmorHud extends ravex.modules.Module {
    private static final EquipmentSlot[] SLOTS = {
        EquipmentSlot.HEAD,
        EquipmentSlot.CHEST,
        EquipmentSlot.LEGS,
        EquipmentSlot.FEET
    };
    private static final String[] EMPTY_HINTS = { "H", "C", "L", "B" };

    private static final int CELL_W = 24;
    private static final int GAP = 3;
    private static final int PAD = 4;

    @Parameter(name = "ColorMode", modes = {"Dynamic", "Custom"})
    public String colorMode = "Dynamic";
    @Parameter(name = "CustomColor", color = true, visible = "colorMode=Custom")
    public int customColor = 0xFF40A9F8;
    @Parameter(name = "HideEmpty")
    public boolean hideEmpty = true;
    @Parameter(name = "ShowBar")
    public boolean showBar = true;
    @Parameter(name = "ShowPercent")
    public boolean showPercent = true;

    private float cardAnim = 0f;
    private float smoothWidth = -1f;
    private final float[] slotAnim = new float[4];
    private final float[] smoothPct = { 1f, 1f, 1f, 1f };
    private final ItemStack[] lastStacks = { ItemStack.EMPTY, ItemStack.EMPTY, ItemStack.EMPTY, ItemStack.EMPTY };
    private long lastFrameNs = 0L;

    public ArmorHud() {
        super("ArmorHud", 10, 260, 113, 34);
        setX(10);
        setY(260);
        setWidth(113);
        setHeight(34);
    }

    public void render(GuiGraphics graphics, float partialTicks) {
        if (!Modules.enabled(Hud.class)) return;
        var mc = MinecraftWrapper.getWrapper();
        var player = mc.getPlayer();
        boolean inEditor = mc.getScreen() instanceof HudEditorScreen;
        if (player == null && !inEditor) return;

        long now = System.nanoTime();
        float dt = lastFrameNs == 0L ? (1f / 60f) : Math.min(0.05f, (now - lastFrameNs) / 1_000_000_000f);
        lastFrameNs = now;
        float slotSpeed = 1f - (float) Math.exp(-dt * 15f);
        float durSpeed = 1f - (float) Math.exp(-dt * 12f);

        int wornCount = 0;
        ItemStack[] current = new ItemStack[4];
        for (int i = 0; i < 4; i++) {
            ItemStack st = player != null ? player.getItemBySlot(SLOTS[i]) : ItemStack.EMPTY;
            current[i] = st;
            boolean equipped = !st.isEmpty();
            if (equipped) {
                wornCount++;
                lastStacks[i] = st.copy();
                if (st.isDamageableItem()) {
                    int max = Math.max(1, st.getMaxDamage());
                    float targetPct = Math.max(0f, Math.min(1f, (float) (max - st.getDamageValue()) / max));
                    smoothPct[i] += (targetPct - smoothPct[i]) * durSpeed;
                } else {
                    smoothPct[i] += (1f - smoothPct[i]) * durSpeed;
                }
            }
            float slotTarget = equipped ? 1f : 0f;
            slotAnim[i] += (slotTarget - slotAnim[i]) * slotSpeed;
            if (Math.abs(slotTarget - slotAnim[i]) < 0.004f) {
                slotAnim[i] = slotTarget;
                if (!equipped) lastStacks[i] = ItemStack.EMPTY;
            }
        }

        boolean shouldShow = inEditor || !hideEmpty || wornCount > 0;
        float cardTarget = shouldShow ? 1f : 0f;
        float cardSpeed = 1f - (float) Math.exp(-dt * (shouldShow ? 13f : 15f));
        cardAnim += (cardTarget - cardAnim) * cardSpeed;
        if (Math.abs(cardTarget - cardAnim) < 0.004f) cardAnim = cardTarget;

        int cellH = showPercent ? 28 : (showBar ? 23 : 20);
        if (cardAnim <= 0.01f && !shouldShow) {
            smoothWidth = -1f;
            setWidth(PAD * 2 + CELL_W * 4 + GAP * 3);
            setHeight(PAD * 2 + cellH);
            return;
        }

        // Compute dynamic smooth width based on visible slots
        float totalSlotUnits = 0f;
        int activeVisible = 0;
        for (int i = 0; i < 4; i++) {
            boolean showSlot = !hideEmpty || inEditor || slotAnim[i] > 0.02f;
            if (showSlot) {
                float wFactor = (!hideEmpty || inEditor) ? 1f : easeOutCubic(slotAnim[i]);
                totalSlotUnits += wFactor;
                activeVisible++;
            }
        }
        if (totalSlotUnits < 0.05f && inEditor) {
            totalSlotUnits = 4f;
            activeVisible = 4;
        }
        float targetW = PAD * 2 + totalSlotUnits * CELL_W + Math.max(0f, totalSlotUnits - 1f) * GAP;
        if (smoothWidth < 0f || targetW < 1f) {
            smoothWidth = Math.max(PAD * 2 + CELL_W, targetW);
        } else {
            smoothWidth += (Math.max(PAD * 2 + CELL_W, targetW) - smoothWidth) * (1f - (float) Math.exp(-dt * 16f));
        }

        int pw = Math.max(PAD * 2 + CELL_W, Math.round(smoothWidth));
        int ph = PAD * 2 + cellH;
        setWidth(pw);
        setHeight(ph);

        int bx = getX();
        int by = getY();
        float easedCard = easeOutCubic(cardAnim);
        float popScale = 0.80f + 0.20f * easedCard;
        float liftY = (1f - easedCard) * 6f;
        float cardCx = bx + pw * 0.5f;
        float cardCy = by + ph * 0.5f;

        var pose = graphics.pose();
        pose.pushMatrix();
        if (Math.abs(popScale - 1f) > 0.001f || Math.abs(liftY) > 0.04f) {
            pose.translate(cardCx, cardCy + liftY);
            pose.scale(popScale, popScale);
            pose.translate(-cardCx, -cardCy);
        }

        HudRendererUtility.drawBackground(graphics, bx, by, pw, ph, easedCard);

        float cursorX = bx + PAD;
        int cellY = by + PAD;
        long ms = System.currentTimeMillis();

        for (int i = 0; i < 4; i++) {
            float sa = slotAnim[i];
            boolean forceEmptyBox = !hideEmpty || (inEditor && wornCount == 0);
            if (!forceEmptyBox && sa <= 0.02f) continue;

            float slotWFactor = forceEmptyBox ? 1f : easeOutCubic(sa);
            float slotSpan = CELL_W * slotWFactor;
            int cellX = Math.round(cursorX);
            int drawW = Math.max(4, Math.round(slotSpan));

            // Recessed modern slot tile
            float tileAlpha = easedCard * (forceEmptyBox ? 1f : sa);
            int tileBg = sa > 0.02f
                ? ColorUtility.withAlpha(0x182032, Math.round(78 * tileAlpha))
                : ColorUtility.withAlpha(0x0F131E, Math.round(52 * tileAlpha));
            KawaseBlur.drawRoundedSolid(graphics, cellX, cellY, drawW, cellH, 4, tileBg);
            KawaseBlur.drawRoundedOutline(graphics, cellX, cellY, drawW, cellH, 4, 1.0f,
                ColorUtility.withAlpha(sa > 0.02f ? 0xFFFFFF : 0xA0B0C8, Math.round((sa > 0.02f ? 38 : 22) * tileAlpha)));

            ItemStack renderStack = !current[i].isEmpty() ? current[i] : lastStacks[i];
            if (sa > 0.04f && !renderStack.isEmpty()) {
                float itemEase = easeOutCubic(sa);
                float itemScale = 0.65f + 0.35f * itemEase;
                float itemCx = cellX + drawW * 0.5f;
                float itemCy = cellY + 9.5f;

                pose.pushMatrix();
                pose.translate(itemCx, itemCy + (1f - itemEase) * 3f);
                pose.scale(itemScale, itemScale);
                pose.translate(-8f, -8f);
                graphics.renderItem(renderStack, 0, 0);
                pose.popMatrix();

                float pct = Math.max(0f, Math.min(1f, smoothPct[i]));
                int accentColor = resolveDurabilityColor(pct, ms);
                float alphaMul = easedCard * itemEase;

                if (showPercent && renderStack.isDamageableItem() && drawW >= 18) {
                    String pctText = Math.round(pct * 100f) + "%";
                    float textScale = 0.65f;
                    int tw = FontRenderUtility.getStringWidth(pctText);
                    float tx = cellX + (drawW - tw * textScale) * 0.5f;
                    float ty = cellY + (showBar ? 17.5f : 19.5f);
                    pose.pushMatrix();
                    pose.translate(tx, ty);
                    pose.scale(textScale, textScale);
                    FontRenderUtility.drawString(graphics, pctText, 0, 0,
                        ColorUtility.applyAlpha(ColorUtility.brighter(accentColor, 0.25f), alphaMul), false);
                    pose.popMatrix();
                }

                if (showBar && renderStack.isDamageableItem() && drawW >= 10) {
                    int barX = cellX + 3;
                    int barW = drawW - 6;
                    int barY = cellY + cellH - 4;
                    KawaseBlur.drawRoundedSolid(graphics, barX, barY, barW, 2, 1,
                        ColorUtility.withAlpha(0x000000, Math.round(110 * alphaMul)));
                    int fillW = Math.max(1, Math.round(barW * pct));
                    KawaseBlur.drawRoundedSolid(graphics, barX, barY, fillW, 2, 1,
                        ColorUtility.applyAlpha(accentColor, alphaMul));
                }
            } else if (forceEmptyBox) {
                // Sleek minimal placeholder letter when slot is empty
                String hint = EMPTY_HINTS[i];
                int hw = FontRenderUtility.getStringWidth(hint);
                int hh = FontRenderUtility.getFontHeight();
                FontRenderUtility.drawString(graphics, hint,
                    cellX + (drawW - hw) / 2,
                    cellY + (cellH - hh) / 2,
                    ColorUtility.withAlpha(0x8894AC, Math.round(105 * easedCard)), false);
            }

            cursorX += slotSpan + GAP * slotWFactor;
        }

        pose.popMatrix();
    }

    private int resolveDurabilityColor(float pct, long ms) {
        if ("Custom".equals(colorMode)) {
            return customColor;
        }
        int col;
        if (pct >= 0.5f) {
            col = ColorUtility.interpolate(0xFFFFB74D, 0xFF4CE88A, (pct - 0.5f) * 2f);
        } else {
            col = ColorUtility.interpolate(0xFFFF4655, 0xFFFFB74D, pct * 2f);
        }
        // Subtle warning pulse when armor durability is critical (< 25%)
        if (pct < 0.25f) {
            float pulse = 0.5f + 0.5f * (float) Math.sin(ms * 0.012);
            col = ColorUtility.interpolate(col, 0xFFFFFFFF, pulse * 0.35f);
        }
        return col;
    }

    private static float easeOutCubic(float t) {
        float c = Math.max(0f, Math.min(1f, t));
        float u = 1f - c;
        return 1f - u * u * u;
    }
}
