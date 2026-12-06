package ravex.modules.hud;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import ravex.gui.hudeditor.HudEditorScreen;
import ravex.mcwrapper.MinecraftWrapper;
import ravex.modules.Module;
import ravex.modules.Modules;
import ravex.modules.annotations.HudModule;
import ravex.modules.annotations.Parameter;
import ravex.modules.client.Hud;
import ravex.utility.render.KawaseBlur;
import ravex.utility.render.Render2DUtility;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

// minimap, arrow is you, dots rotate with your view
@HudModule("Radar")
public class Radar extends Module {
    @Parameter(name = "Range", min = 8, max = 32, step = 2)
    public double range = 32;
    @Parameter(name = "Players")
    public boolean showPlayers = true;
    @Parameter(name = "Monsters")
    public boolean showMonsters = true;
    @Parameter(name = "Animals")
    public boolean showAnimals = true;

    private final Map<Integer, double[]> smoothEntityPos = new HashMap<>();
    private final Set<Integer> activeEntityIds = new HashSet<>();
    private long lastFrameNanos = 0L;

    public Radar() {
        super("Radar", 10, 10, 92, 92);
    }

    public void render(GuiGraphics graphics, float partialTicks) {
        if (!Modules.enabled(Hud.class)) return;
        var mc = MinecraftWrapper.getWrapper();
        var p = mc.getPlayer();
        var level = mc.getLevel();
        boolean editor = mc.getScreen() instanceof HudEditorScreen;
        if ((p == null || level == null) && !editor) return;

        int size = 92;
        int x = (int) getX();
        int y = (int) getY();
        setWidth(size);
        setHeight(size);
        float cx = x + size / 2f;
        float cy = y + size / 2f;
        float half = size / 2f - 5f;

        int radius = size / 2;
        boolean blurred = Hud.isAcrylicBlurEnabled() && KawaseBlur.drawAcrylic(graphics, x, y, size, size, radius, 1.0f);
        KawaseBlur.drawRoundedSolid(graphics, x, y, size, size, radius, blurred ? 0x7A0B0F17 : 0xC80D1117);
        KawaseBlur.drawRoundedSolid(graphics, x + 3, y + 3, size - 6, size - 6, (size - 6) / 2, 0x26101822);
        Hud hudCfg = Modules.get(Hud.class);
        if (hudCfg == null || hudCfg.outlines) {
            int outlineCol = hudCfg != null ? hudCfg.outlineColor : 0x50FFFFFF;
            KawaseBlur.drawRoundedOutline(graphics, x, y, size, size, radius, 1.0f, outlineCol);
        }
        int tickC = 0x45FFFFFF;
        int cxi = Math.round(cx);
        int cyi = Math.round(cy);
        Render2DUtility.drawRect(graphics, cxi - 1, y + 5, 2, 5, tickC);
        Render2DUtility.drawRect(graphics, cxi - 1, y + size - 10, 2, 5, tickC);
        Render2DUtility.drawRect(graphics, x + 5, cyi - 1, 5, 2, tickC);
        Render2DUtility.drawRect(graphics, x + size - 10, cyi - 1, 5, 2, tickC);

        if (p == null || level == null) {
            smoothEntityPos.clear();
            return;
        }

        long nowNanos = System.nanoTime();
        float dtSec = lastFrameNanos == 0L ? (1f / 60f) : Math.min(0.05f, (nowNanos - lastFrameNanos) / 1_000_000_000f);
        lastFrameNanos = nowNanos;
        float smoothFactor = 1f - (float) Math.exp(-dtSec * 22.0f);

        float pt = 1.0f;
        var rawMc = mc.getRaw();
        if (rawMc != null && rawMc.getDeltaTracker() != null) {
            pt = Math.max(0f, Math.min(1f, rawMc.getDeltaTracker().getGameTimeDeltaPartialTick(false)));
        }

        double playerX = p.xo + (p.getX() - p.xo) * pt;
        double playerZ = p.zo + (p.getZ() - p.zo) * pt;
        float yaw = (float) Math.toRadians(p.getViewYRot(pt));
        float sin = (float) Math.sin(yaw);
        float cos = (float) Math.cos(yaw);
        double maxR = Math.max(4.0, range);
        double scale = half / maxR;

        activeEntityIds.clear();
        for (Entity e : level.entitiesForRendering()) {
            if (e == p || !e.isAlive()) continue;
            boolean isPlayer = e instanceof Player;
            boolean isMonster = !isPlayer && e instanceof Enemy;
            boolean isAnimal = !isPlayer && !isMonster && e instanceof Animal;
            if (isPlayer && !showPlayers) continue;
            if (isMonster && !showMonsters) continue;
            if (isAnimal && !showAnimals) continue;
            if (!isPlayer && !isMonster && !isAnimal) continue;

            int id = e.getId();
            double targetX = e.xo + (e.getX() - e.xo) * pt;
            double targetZ = e.zo + (e.getZ() - e.zo) * pt;
            double[] pos = smoothEntityPos.get(id);
            if (pos == null) {
                pos = new double[]{ targetX, targetZ };
                smoothEntityPos.put(id, pos);
            } else {
                // Snap immediately on teleport/respawn, otherwise glide smoothly
                double jumpSq = (targetX - pos[0]) * (targetX - pos[0]) + (targetZ - pos[1]) * (targetZ - pos[1]);
                if (jumpSq > 64.0) {
                    pos[0] = targetX;
                    pos[1] = targetZ;
                } else {
                    pos[0] += (targetX - pos[0]) * smoothFactor;
                    pos[1] += (targetZ - pos[1]) * smoothFactor;
                }
            }
            activeEntityIds.add(id);

            double dx = pos[0] - playerX;
            double dz = pos[1] - playerZ;
            // skip far entities, blips would pile up on the rim
            if (dx * dx + dz * dz > maxR * maxR) continue;
            // rotate so forward is up, flip keeps right on the right
            float rx = (float) -(dx * cos + dz * sin);
            float rz = (float) (-dx * sin + dz * cos);
            float px2 = cx + rx * (float) scale;
            float py2 = cy - rz * (float) scale;

            int color = isPlayer ? 0xFFFFFFFF : isMonster ? 0xFFFF5555 : 0xFF55DD66;
            float dot = isPlayer ? 6.4f : 5.2f;
            Render2DUtility.drawRadarBlip(graphics, px2, py2, dot, color);
        }
        smoothEntityPos.keySet().retainAll(activeEntityIds);

        Render2DUtility.drawRadarChevron(graphics, cx, cy, 16f, 0xFFFFFFFF);
    }
}
