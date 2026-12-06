package ravex.modules.render;
import ravex.modules.annotations.Module;
import ravex.modules.annotations.Parameter;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.util.Mth;
import org.joml.Matrix4f;
import ravex.manager.FriendManager;
import ravex.mcwrapper.MinecraftWrapper;
import ravex.modules.Modules;
import ravex.utility.render.HatUtility;

@Module(name = "Hat", category = "Render")
public class ChinaHat {
public static final ChinaHat INSTANCE = new ChinaHat();
    private static final Map<UUID, Float> SMOOTH_YAW = new HashMap<>();
    private static long lastHatNs = 0L;

    @Parameter(name = "Color", color = true, visible = "mode!=Christmas")
    public int color = 0xFF40A9F8;
    @Parameter(name = "Mode", modes = {"ChinaHat", "HatV1", "HatV2", "Christmas"})
    public String mode = "ChinaHat";
    @Parameter(name = "Self")
    public boolean self = true;
    @Parameter(name = "Friends")
    public boolean friends = true;
    @Parameter(name = "Players")
    public boolean players = true;
    @Parameter(name = "HideFirstPerson")
    public boolean hideFirstPerson = true;

    public static void render(Matrix4f modelViewMatrix, net.minecraft.world.phys.Vec3 camPos, float partialTick) {
        ChinaHat ch = Modules.get(ChinaHat.class);
        if (ch == null || !Modules.enabled(ChinaHat.class)) {
            return;
        }

        var mc = MinecraftWrapper.getWrapper();
        var level = mc.getLevel();
        if (level == null) {
            return;
        }

        boolean firstPerson = mc.getOptions().getCameraType().isFirstPerson();
        var selfPlayer = mc.getPlayer();
        long nowNs = System.nanoTime();
        float dtSec = lastHatNs == 0L ? (1f / 60f) : Math.min(0.05f, Math.max(0f, (nowNs - lastHatNs) / 1_000_000_000f));
        lastHatNs = nowNs;
        float yawLerp = 1f - (float) Math.exp(-dtSec * 16f);

        for (net.minecraft.world.entity.player.Player player : level.players()) {
            if (player.isRemoved() || !player.isAlive()) continue;

            boolean isSelf = player == selfPlayer;
            if (isSelf) {
                if (!ch.self) continue;
                if (ch.hideFirstPerson && firstPerson) continue;
            } else if (FriendManager.INSTANCE.isFriend(player.getName().getString())) {
                if (!ch.friends) continue;
            } else {
                if (!ch.players) continue;
            }

            double tx = player.xo + (player.getX() - player.xo) * partialTick;
            double ty = player.yo + (player.getY() - player.yo) * partialTick;
            double tz = player.zo + (player.getZ() - player.zo) * partialTick;
            // follow the rendered size, including Animations scale
            float effScale = player.getScale();
            ravex.modules.render.Animations an = Modules.get(ravex.modules.render.Animations.class);
            if (an != null && Modules.enabled(ravex.modules.render.Animations.class)
                    && an.playerScale && Math.abs(an.playerScaleValue - 1.0) > 0.001) {
                boolean self = player == selfPlayer;
                if (!an.scaleSelfOnly || self) effScale *= (float) an.playerScaleValue;
            }
            boolean wearingHelmet = !player.getItemBySlot(net.minecraft.world.entity.EquipmentSlot.HEAD).isEmpty();
            // Visual head top sits slightly above hitbox height (1.875 vs 1.80 standing, ~1.63 vs 1.50 crouching),
            // and helmets inflate the head cube by +1px on all sides (~+0.06 blocks higher and ~0.414 corner radius).
            double crouchLift = player.isCrouching() ? 0.045 : 0.0;
            double helmetLift = wearingHelmet ? 0.088 : 0.0;
            double baseLift = 0.055;
            double headY = ty + (player.getBbHeight() + baseLift + crouchLift + helmetLift) * effScale;
            float hatScale = wearingHelmet ? effScale * 1.13f : effScale;

            // Shortest-arc rotLerp + exponential yaw damping prevents 360° hat spinning
            // when crossing ±180° or when KillAura rapidly snaps head rotations around a target.
            float targetYaw = Mth.wrapDegrees(Mth.rotLerp(partialTick, player.yHeadRotO, player.yHeadRot));
            UUID pid = player.getUUID();
            Float prevSmooth = SMOOTH_YAW.get(pid);
            float headYaw;
            if (prevSmooth == null) {
                headYaw = targetYaw;
            } else {
                float deltaYaw = Mth.wrapDegrees(targetYaw - prevSmooth);
                headYaw = Mth.wrapDegrees(prevSmooth + deltaYaw * yawLerp);
            }
            SMOOTH_YAW.put(pid, headYaw);

            HatUtility.renderHat(modelViewMatrix, camPos.x, camPos.y, camPos.z, tx, headY, tz, ch.color, hatScale, ch.mode, headYaw);
        }
    }
}
