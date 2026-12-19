package ravex.modules.world;

import java.util.List;
import org.jetbrains.annotations.Nullable;
import ravex.mcwrapper.MinecraftWrapper;
import ravex.modules.Modules;
import ravex.modules.annotations.Module;
import ravex.modules.annotations.Parameter;
import ravex.modules.combat.KillAura;
import ravex.utility.misc.block.BlockUtility;
import ravex.utility.movement.MoveUtility;
import ravex.utility.player.InventoryUtility;
import ravex.utility.player.SwingUtility;
import ravex.utility.player.rotation.RotationUtility;
import ravex.utility.player.rotation.SilentRotationUtility;

@Module(name = "Scaffold", category = "Movement")
public class Scaffold {
    @Parameter(name = "Mode", modes = {"NCP", "NCPStrict", "Grim", "Vanilla", "Strict"})
    public String mode = "Grim";
    @Parameter(name = "HeldFirst")
    public boolean heldFirst = false;
    @Parameter(name = "Expand")
    public boolean expand = false;
    @Parameter(name = "ExpandMode", modes = {"Forward", "Around"}, visible = "expand")
    public String expandMode = "Forward";
    @Parameter(name = "ExpandForward", min = 1, max = 10, step = 1, visible = "expand && expandMode=Forward")
    public int expandForward = 3;
    @Parameter(name = "ExpandBackward", min = 1, max = 10, step = 1, visible = "expand && expandMode=Forward")
    public int expandBackward = 4;
    @Parameter(name = "ExpandSide", min = 1, max = 10, step = 1, visible = "expand && expandMode=Forward")
    public int expandSide = 5;
    @Parameter(name = "ExpandRadius", min = 1, max = 5, step = 1, visible = "expand && expandMode=Around")
    public int expandRadius = 1;
    @Parameter(name = "BuildSpeed", min = 1, max = 20, step = 1)
    public int buildSpeed = 20;
    @Parameter(name = "Tower")
    public boolean tower = true;
    @Parameter(name = "TowerMode", modes = {"Normal", "Fast", "Strict"}, visible = "tower")
    public String towerMode = "Normal";
    // edge sneak only while building, never towering
    @Parameter(name = "SafeWalk")
    public boolean safeWalk = true;
    @Parameter(name = "KeepY")
    public boolean keepY = false;
    @Parameter(name = "Render")
    public boolean render = true;
    @Parameter(name = "Animate", visible = "render")
    public boolean animate = true;
    @Parameter(name = "Color", color = true, visible = "render")
    public int highlightColor = 0xFF40A9F8;
    public static net.minecraft.world.phys.Vec3 highlightPos = null;
    public static float renderAlpha = 0.0f;
    public static double renderSize = 0.0;
    public static float renderR = 1.0f;
    public static float renderG = 0.2f;
    public static float renderB = 0.8f;
    public static final SilentRotationUtility silentRotation = new SilentRotationUtility();
    public static float viewYaw = 0f;
    public static float viewPitch = 0f;
    // camera is never overwritten directly; mixins keep normal camera control
    public static boolean noRotateView() {
        return false;
    }

    public static boolean shouldCorrectMovement() {
        if (!Modules.enabled(Scaffold.class) || !silentRotation.hasRotation) return false;
        if (Modules.enabled(KillAura.class) && KillAura.hasSilentRotations()) return false;
        var s = Modules.get(Scaffold.class);
        return s != null && ("Grim".equals(s.mode) || "Strict".equals(s.mode));
    }

    public static boolean shouldBlockSprint() {
        if (!Modules.enabled(Scaffold.class) || !silentRotation.hasRotation) return false;
        var s = Modules.get(Scaffold.class);
        return s != null && "Strict".equals(s.mode);
    }

    private static final List<net.minecraft.world.phys.AABB> UNIT_BOX = List.of(
        new net.minecraft.world.phys.AABB(0.0, 0.0, 0.0, 1.0, 1.0, 1.0)
    );

    public static boolean capturingView = false;
    private int currX, currY, currZ;
    private boolean hasCurr;
    private double targetY = -1;
    private float prevAimYaw;
    private float prevAimPitch;
    private boolean hasPrevAim;
    private float lastSentYaw;
    private float lastSentPitch;
    private boolean hasSentRot;
    private int rotHoldTicks;
    private int returnSlot = -1;
    private int[] lastDir;
    private int[] currDir;
    private long lastTargetMs;
    private int lastPlaceX = Integer.MIN_VALUE;
    private int lastPlaceY;
    private int lastPlaceZ;
    private long lastPlaceMs;
    private int lastExpandLen = 3;

    public net.minecraft.core.BlockPos getCurrentPos() {
        if (!hasCurr) return null;
        if (System.currentTimeMillis() - lastTargetMs > 800) {
            hasCurr = false;
            return null;
        }
        return BlockUtility.pos(currX, currY, currZ);
    }

    public void onEnable() {
        var mc = MinecraftWrapper.getWrapper();
        var p = mc.getPlayer();
        targetY = p != null ? Math.floor(p.getY()) : -1;
        hasCurr = false;
        capturingView = false;
        hasPrevAim = false;
        hasSentRot = false;
        rotHoldTicks = 0;
        returnSlot = -1;
        silentRotation.hasRotation = false;
        if (p != null) {
            prevAimYaw = p.getYRot();
            prevAimPitch = p.getXRot();
            lastSentYaw = prevAimYaw;
            lastSentPitch = prevAimPitch;
        }
        lastDir = null;
        currDir = null;
        lastTargetMs = 0;
    }

    public void onDisable() {
        hasCurr = false;
        silentRotation.hasRotation = false;
        var mc = MinecraftWrapper.getWrapper();
        var p = mc.getPlayer();
        if (p != null && returnSlot != -1) {
            InventoryUtility.selectSlot(p, returnSlot);
        }
        returnSlot = -1;
        if (mc.getOptions() != null) {
            mc.getOptions().keyShift.setDown(physicalSneak(mc));
        }
        capturingView = false;
        hasPrevAim = false;
        hasSentRot = false;
        rotHoldTicks = 0;
        lastDir = null;
        currDir = null;
        lastTargetMs = 0;
    }

    private static boolean physicalSneak(MinecraftWrapper mc) {
        long win = mc.getWindowHandle();
        if (win == 0L) return false;
        return org.lwjgl.glfw.GLFW.glfwGetKey(win, org.lwjgl.glfw.GLFW.GLFW_KEY_LEFT_SHIFT) == org.lwjgl.glfw.GLFW.GLFW_PRESS
            || org.lwjgl.glfw.GLFW.glfwGetKey(win, org.lwjgl.glfw.GLFW.GLFW_KEY_RIGHT_SHIFT) == org.lwjgl.glfw.GLFW.GLFW_PRESS;
    }

    public static void onPreTick() {
        Scaffold sc = Modules.get(Scaffold.class);
        if (sc == null || !Modules.enabled(Scaffold.class)) return;
        sc.preTick();
    }

    private void preTick() {
        var mc = MinecraftWrapper.getWrapper();
        var p = mc.getPlayer();
        if (p == null || mc.getLevel() == null || mc.getOptions() == null) return;
        boolean onGround = p.onGround();
        if (onGround) {
            targetY = Math.floor(p.getY());
        }
        boolean towerJump = tower && mc.getOptions().keyJump.isDown();
        boolean towerMoving = mc.getOptions().keyUp.isDown() || mc.getOptions().keyDown.isDown()
            || mc.getOptions().keyLeft.isDown() || mc.getOptions().keyRight.isDown();
        if (towerJump && !towerMoving) {
            var motion = MoveUtility.getMotion();
            if ("Strict".equals(towerMode) || strictMode()) {
                if (onGround) {
                    MoveUtility.setMotion(motion.x, 0.42, motion.z);
                }
            } else {
                double boost = "Fast".equals(towerMode) ? 0.6 : 0.42;
                MoveUtility.setMotion(motion.x, boost, motion.z);
            }
        }
        if (!onGround && !towerJump) {
            bail(mc, p);
            return;
        }
        int[] dir = inputDir(mc, p);
        currDir = dir;
        int bx = (int) Math.floor(p.getX());
        int bz = (int) Math.floor(p.getZ());
        int ry;
        if (keepY && targetY != -1) {
            ry = (int) Math.floor(targetY) - 1;
        } else {
            ry = (int) Math.floor(p.getY()) - 1;
        }
        var target = pickTarget(mc, p, towerJump, bx, ry, bz, dir);
        if (target == null) {
            bail(mc, p);
            return;
        }
        int slot = findPlaceableSlot(mc, p, target);
        if (slot == -1) {
            bail(mc, p);
            return;
        }
        currX = target.pos.getX();
        currY = target.pos.getY();
        currZ = target.pos.getZ();
        hasCurr = true;
        lastTargetMs = System.currentTimeMillis();
        if (render) {
            int hc = highlightColor;
            renderR = ((hc >> 16) & 0xFF) / 255.0f;
            renderG = ((hc >> 8) & 0xFF) / 255.0f;
            renderB = (hc & 0xFF) / 255.0f;
        }

        var nb = target.neighbor;
        var face = target.face;

        if (strictMode() && p.isSprinting()) {
            p.setSprinting(false);
        }

        float[] rot = computeRotation(p, nb, face);
        float rotYaw = rot[0];
        float rotPitch = rot[1];
        silentRotation.set(rotYaw, rotPitch);
        p.yHeadRot = rotYaw;
        p.yBodyRot = rotYaw;
        rotHoldTicks = switch (mode) {
            case "Strict" -> 6;
            case "Grim" -> 5;
            case "NCPStrict" -> 4;
            default -> 3;
        };

        net.minecraft.world.phys.BlockHitResult exactHit = null;
        boolean aimReady;
        if ("Grim".equals(mode) || "Strict".equals(mode)) {
            if (hasSentRot) {
                exactHit = raycastFace(p, nb, face, lastSentYaw, lastSentPitch);
            }
            aimReady = exactHit != null;
        } else if ("NCPStrict".equals(mode)) {
            exactHit = raycastFace(p, nb, face, rotYaw, rotPitch);
            aimReady = exactHit != null || aimHitsBlock(p, nb, rotYaw, rotPitch);
        } else {
            aimReady = true;
        }

        if (!aimReady) {
            applySafeWalk(mc, p, target);
            return;
        }

        long nowPlace = System.currentTimeMillis();
        boolean dup = target.pos.getX() == lastPlaceX && target.pos.getY() == lastPlaceY
            && target.pos.getZ() == lastPlaceZ && nowPlace - lastPlaceMs < 600;
        if (dup) {
            applySafeWalk(mc, p, target);
            return;
        }
        long minIntervalMs = buildSpeed < 20 ? (1000L / buildSpeed) : 0L;
        if (strictMode()) {
            minIntervalMs = Math.max(minIntervalMs, 100L);
        }
        if (minIntervalMs > 0L && nowPlace - lastPlaceMs < minIntervalMs) {
            applySafeWalk(mc, p, target);
            return;
        }
        try {
            place(mc, p, slot, nb, face, exactHit);
        } catch (Throwable ignored) {
            return;
        }
        applySafeWalk(mc, p, target);
    }

    public void onTick() {
        var mc = MinecraftWrapper.getWrapper();
        var p = mc.getPlayer();
        if (p == null || mc.getLevel() == null) {
            silentRotation.hasRotation = false;
            return;
        }
        if (silentRotation.hasRotation) {
            lastSentYaw = silentRotation.yaw;
            lastSentPitch = silentRotation.pitch;
            hasSentRot = true;
            p.yHeadRot = silentRotation.yaw;
            p.yBodyRot = silentRotation.yaw;
        } else {
            lastSentYaw = p.getYRot();
            lastSentPitch = p.getXRot();
            hasSentRot = false;
        }
    }

    private float[] computeRotation(net.minecraft.client.player.LocalPlayer p,
                                    net.minecraft.core.BlockPos nb, net.minecraft.core.Direction face) {
        if (!hasPrevAim) {
            prevAimYaw = p.getYRot();
            prevAimPitch = p.getXRot();
            hasPrevAim = true;
        }

        var aimPoint = ("Vanilla".equals(mode) || "NCP".equals(mode))
            ? SwingUtility.centerOf(nb).add(SwingUtility.vec3(face.getStepX(), face.getStepY(), face.getStepZ()).scale(0.5))
            : bestFaceAimPoint(p, nb, face, prevAimYaw);

        var eye = p.getEyePosition();
        float[] targetAngles = RotationUtility.anglesTo(eye, aimPoint);
        double horizDist = Math.hypot(aimPoint.x - eye.x, aimPoint.z - eye.z);
        float targetYaw = targetAngles[0];
        float targetPitch = targetAngles[1];
        // Avoid yaw pole-spinning when looking almost straight down while towering
        if (face == net.minecraft.core.Direction.UP && horizDist < 0.25) {
            targetYaw = prevAimYaw;
            targetPitch = Math.clamp(targetPitch, 78.0f, 88.0f);
        }

        float diffYaw = RotationUtility.normalizeYaw(targetYaw - prevAimYaw);
        float diffPitch = targetPitch - prevAimPitch;

        float stepYaw;
        float stepPitch;
        if ("Strict".equals(mode)) {
            // Smooth, natural eased step for strict Grim + Matrix validation
            float absY = Math.abs(diffYaw);
            float absP = Math.abs(diffPitch);
            float tY = Math.min(absY / 45.0f, 1.0f);
            float tP = Math.min(absP / 35.0f, 1.0f);
            float maxY = 4.5f + 11.5f * (tY * (2.0f - tY));
            float maxP = 3.5f + 8.5f * (tP * (2.0f - tP));
            stepYaw = Math.clamp(diffYaw, -maxY, maxY);
            stepPitch = Math.clamp(diffPitch, -maxP, maxP);
        } else if ("Grim".equals(mode)) {
            stepYaw = Math.clamp(diffYaw, -50.0f, 50.0f);
            stepPitch = Math.clamp(diffPitch, -30.0f, 30.0f);
        } else if ("NCPStrict".equals(mode)) {
            stepYaw = Math.clamp(diffYaw, -38.0f, 38.0f);
            stepPitch = Math.clamp(diffPitch, -24.0f, 24.0f);
        } else {
            stepYaw = diffYaw;
            stepPitch = diffPitch;
        }

        float gcd = RotationUtility.getGCD() * 0.15f;
        if (gcd > 0.0f && !"Vanilla".equals(mode)) {
            stepYaw = Math.round(stepYaw / gcd) * gcd;
            stepPitch = Math.round(stepPitch / gcd) * gcd;
        }

        prevAimYaw = prevAimYaw + stepYaw;
        prevAimPitch = RotationUtility.clampPitch(prevAimPitch + stepPitch);
        return new float[]{prevAimYaw, prevAimPitch};
    }

    private static net.minecraft.world.phys.Vec3 bestFaceAimPoint(net.minecraft.client.player.LocalPlayer p,
                                                                   net.minecraft.core.BlockPos nb,
                                                                   net.minecraft.core.Direction face,
                                                                   float currentYaw) {
        var eye = p.getEyePosition();
        double minX = nb.getX() + 0.15;
        double maxX = nb.getX() + 0.85;
        double minY = nb.getY() + 0.15;
        double maxY = nb.getY() + 0.82;
        double minZ = nb.getZ() + 0.15;
        double maxZ = nb.getZ() + 0.85;

        if (face == net.minecraft.core.Direction.UP) {
            double rad = Math.toRadians(currentYaw);
            double bx = Math.clamp(eye.x - Math.sin(rad) * 0.12, minX, maxX);
            double bz = Math.clamp(eye.z + Math.cos(rad) * 0.12, minZ, maxZ);
            return new net.minecraft.world.phys.Vec3(bx, nb.getY() + 1.0, bz);
        }

        return switch (face) {
            case DOWN -> new net.minecraft.world.phys.Vec3(Math.clamp(eye.x, minX, maxX), nb.getY(), Math.clamp(eye.z, minZ, maxZ));
            case NORTH -> new net.minecraft.world.phys.Vec3(Math.clamp(eye.x, minX, maxX), Math.clamp(eye.y, minY, maxY), nb.getZ());
            case SOUTH -> new net.minecraft.world.phys.Vec3(Math.clamp(eye.x, minX, maxX), Math.clamp(eye.y, minY, maxY), nb.getZ() + 1.0);
            case WEST -> new net.minecraft.world.phys.Vec3(nb.getX(), Math.clamp(eye.y, minY, maxY), Math.clamp(eye.z, minZ, maxZ));
            case EAST -> new net.minecraft.world.phys.Vec3(nb.getX() + 1.0, Math.clamp(eye.y, minY, maxY), Math.clamp(eye.z, minZ, maxZ));
            default -> new net.minecraft.world.phys.Vec3(Math.clamp(eye.x, minX, maxX), nb.getY() + 1.0, Math.clamp(eye.z, minZ, maxZ));
        };
    }

    @Nullable
    private static net.minecraft.world.phys.BlockHitResult raycastFace(net.minecraft.client.player.LocalPlayer p,
                                                                       net.minecraft.core.BlockPos nb,
                                                                       net.minecraft.core.Direction face,
                                                                       float yaw, float pitch) {
        var eye = p.getEyePosition();
        var look = RotationUtility.getLookVector(yaw, pitch);
        double maxDist = p.getAttributeValue(net.minecraft.world.entity.ai.attributes.Attributes.BLOCK_INTERACTION_RANGE);
        var end = eye.add(look.scale(maxDist));
        var hit = net.minecraft.world.phys.AABB.clip(UNIT_BOX, eye, end, nb);
        if (hit == null || hit.getDirection() != face) return null;
        return hit;
    }

    @Nullable
    private TargetResult pickTarget(MinecraftWrapper mc, net.minecraft.client.player.LocalPlayer p, boolean towerJump,
                                    int bx, int ry, int bz, int[] dir) {
        boolean grim = strictMode() || "Grim".equals(mode) || "NCPStrict".equals(mode);
        if (towerJump && !p.onGround()) {
            int fillY = (int) Math.floor(p.getY()) - 1;
            var fill = checkCandidate(mc, p, grim, bx, fillY, bz, false);
            if (fill != null) return fill;
        }
        var under = checkCandidate(mc, p, grim, bx, ry, bz, false);
        if (under != null) return under;
        if (isAir(bx, ry, bz)) {
            int[][] sides = {{-1, 0}, {1, 0}, {0, -1}, {0, 1}};
            for (int[] s : sides) {
                if (!isAir(bx + s[0], ry, bz + s[1])) continue;
                var side = checkCandidate(mc, p, grim, bx + s[0], ry, bz + s[1], false);
                if (side != null) return side;
            }
        }
        if (towerJump || !expand) return null;
        if ("Around".equals(expandMode)) {
            return expandTargetAround(mc, p, grim, bx, ry, bz, expandRadius);
        }
        if (dir == null) return null;
        int sx = Integer.signum(dir[0]);
        int sz = Integer.signum(dir[1]);
        if (sx == 0 && sz == 0) return null;
        return expandTarget(mc, p, grim, bx, ry, bz, sx, sz, expandLen(mc));
    }

    @Nullable
    private TargetResult expandTargetAround(MinecraftWrapper mc, net.minecraft.client.player.LocalPlayer p, boolean grim,
                                            int bx, int ry, int bz, int radius) {
        for (int ring = 1; ring <= radius; ring++) {
            for (int dx = -ring; dx <= ring; dx++) {
                for (int dz = -ring; dz <= ring; dz++) {
                    if (Math.max(Math.abs(dx), Math.abs(dz)) != ring) continue;
                    int x = bx + dx;
                    int z = bz + dz;
                    if (!isAir(x, ry, z)) continue;
                    var cand = checkCandidate(mc, p, grim, x, ry, z, false);
                    if (cand != null) return cand;
                }
            }
        }
        return null;
    }

    private int expandLen(MinecraftWrapper mc) {
        var opts = mc.getOptions();
        if (opts.keyUp.isDown()) lastExpandLen = expandForward;
        else if (opts.keyDown.isDown()) lastExpandLen = expandBackward;
        else if (opts.keyLeft.isDown() || opts.keyRight.isDown()) lastExpandLen = expandSide;
        return lastExpandLen;
    }

    @Nullable
    private TargetResult expandTarget(MinecraftWrapper mc, net.minecraft.client.player.LocalPlayer p, boolean grim,
                                      int bx, int ry, int bz, int sx, int sz, int len) {
        boolean diagonal = sx != 0 && sz != 0;
        for (int i = 1; i <= len; i++) {
            int[][] cells;
            if (diagonal) {
                cells = new int[][]{{i, i}, {i, i - 1}, {i - 1, i}};
            } else if (sx != 0) {
                cells = new int[][]{{i, 0}};
            } else {
                cells = new int[][]{{0, i}};
            }
            boolean anyAir = false;
            for (int[] c : cells) {
                int x = bx + sx * c[0];
                int z = bz + sz * c[1];
                if (!isAir(x, ry, z)) continue;
                anyAir = true;
                var cand = checkCandidate(mc, p, grim, x, ry, z, false);
                if (cand != null) return cand;
            }
            if (anyAir) return null;
        }
        return null;
    }

    @Nullable
    private TargetResult checkCandidate(MinecraftWrapper mc, net.minecraft.client.player.LocalPlayer p, boolean grim,
                                        int x, int y, int z, boolean overVoid) {
        if (!isAir(x, y, z)) return null;
        if (overVoid && !isAir(x, y - 1, z)) return null;
        var pos = BlockUtility.pos(x, y, z);
        if (p.getBoundingBox().intersects(new net.minecraft.world.phys.AABB(pos))) return null;
        var neighbor = findNeighbor(x, y, z, grim);
        if (neighbor == null && grim) neighbor = findNeighbor(x, y, z, false);
        if (neighbor == null) return null;
        return new TargetResult(pos, neighbor.neighbor, neighbor.face);
    }

    private void place(MinecraftWrapper mc, net.minecraft.client.player.LocalPlayer p, int slot,
                       net.minecraft.core.BlockPos nb, net.minecraft.core.Direction face,
                       @Nullable net.minecraft.world.phys.BlockHitResult rayHit) {
        var hit = rayHit != null ? rayHit : hitFor(nb, face);
        int prevSlot = InventoryUtility.getSelectedSlot(p);
        if (slot != prevSlot) {
            if (returnSlot == -1) returnSlot = prevSlot;
            InventoryUtility.selectSlot(p, slot);
        }
        float savedYaw = p.getYRot();
        float savedPitch = p.getXRot();
        if (silentRotation.hasRotation) {
            p.setYRot(silentRotation.yaw);
            p.setXRot(silentRotation.pitch);
        }
        var res = BlockUtility.useItemOn(mc, hit);
        BlockUtility.swing(mc);
        p.setYRot(savedYaw);
        p.setXRot(savedPitch);
        var target = nb.relative(face);
        if (res != null && res.consumesAction()) {
            lastPlaceX = target.getX();
            lastPlaceY = target.getY();
            lastPlaceZ = target.getZ();
            lastPlaceMs = System.currentTimeMillis();
        }
    }

    private void bail(MinecraftWrapper mc, net.minecraft.client.player.LocalPlayer p) {
        releaseView(p);
        if (mc.getOptions() != null) {
            boolean want = safeWalk && mc.getCurrentScreen() == null && atEdge(mc, p);
            mc.getOptions().keyShift.setDown(physicalSneak(mc) || want);
        }
    }

    private boolean strictMode() {
        return "Strict".equals(mode);
    }

    // true when the toes hang over the edge
    private boolean atEdge(MinecraftWrapper mc, net.minecraft.client.player.LocalPlayer p) {
        if (!p.onGround()) return false;
        double fwd = 0;
        double side = 0;
        if (mc.getOptions() != null) {
            if (mc.getOptions().keyUp.isDown()) fwd += 1;
            if (mc.getOptions().keyDown.isDown()) fwd -= 1;
            if (mc.getOptions().keyLeft.isDown()) side += 1;
            if (mc.getOptions().keyRight.isDown()) side -= 1;
        }
        if (fwd == 0 && side == 0) return false;
        double yaw = Math.toRadians(p.getYRot());
        double dx = -Math.sin(yaw) * fwd + Math.cos(yaw) * side;
        double dz = Math.cos(yaw) * fwd + Math.sin(yaw) * side;
        double len = Math.sqrt(dx * dx + dz * dz);
        if (len < 1.0e-4) return false;
        dx /= len;
        dz /= len;
        int fx = (int) Math.floor(p.getX() + dx * 0.4);
        int fz = (int) Math.floor(p.getZ() + dz * 0.4);
        return isAir(fx, (int) Math.floor(p.getY() - 1.0), fz);
    }

    private void applySafeWalk(MinecraftWrapper mc, net.minecraft.client.player.LocalPlayer p, TargetResult target) {
        if (mc.getOptions() == null) return;
        // never sneak while a screen is open
        if (!safeWalk || mc.getCurrentScreen() != null) {
            mc.getOptions().keyShift.setDown(physicalSneak(mc));
            return;
        }
        boolean placingUp = target != null && target.pos.getY() >= p.getBlockY() + 1;
        boolean wantSneak = false;
        if (p.onGround() && !placingUp) {
            if (strictMode()) {
                // strict mirrors the check above the placed block
                wantSneak = isAir(target.pos.getX(), target.pos.getY() + 1, target.pos.getZ());
            } else {
                wantSneak = atEdge(mc, p);
            }
        }
        mc.getOptions().keyShift.setDown(physicalSneak(mc) || wantSneak);
    }

    private static boolean aimHitsBlock(net.minecraft.client.player.LocalPlayer p, net.minecraft.core.BlockPos nb, float yaw, float pitch) {
        double yr = Math.toRadians(yaw);
        double pr = Math.toRadians(pitch);
        double[] dir = {
            -Math.sin(yr) * Math.cos(pr),
            -Math.sin(pr),
            Math.cos(yr) * Math.cos(pr)
        };
        var eye = p.getEyePosition();
        double[] origin = {eye.x, eye.y, eye.z};
        double[] lo = {nb.getX(), nb.getY(), nb.getZ()};
        double[] hi = {nb.getX() + 1, nb.getY() + 1, nb.getZ() + 1};
        double maxDist = p.getAttributeValue(net.minecraft.world.entity.ai.attributes.Attributes.BLOCK_INTERACTION_RANGE);
        double tMin = 0.0;
        double tMax = maxDist;
        for (int i = 0; i < 3; i++) {
            if (Math.abs(dir[i]) < 1.0E-9) {
                if (origin[i] < lo[i] || origin[i] > hi[i]) return false;
            } else {
                double t1 = (lo[i] - origin[i]) / dir[i];
                double t2 = (hi[i] - origin[i]) / dir[i];
                if (t1 > t2) {
                    double tmp = t1;
                    t1 = t2;
                    t2 = tmp;
                }
                if (t1 > tMin) tMin = t1;
                if (t2 < tMax) tMax = t2;
                if (tMin > tMax) return false;
            }
        }
        return true;
    }

    private void releaseView(net.minecraft.client.player.LocalPlayer p) {
        if (rotHoldTicks > 0) {
            rotHoldTicks--;
            if (silentRotation.hasRotation) {
                p.yHeadRot = silentRotation.yaw;
                p.yBodyRot = silentRotation.yaw;
            }
            return;
        }
        if (strictMode() && silentRotation.hasRotation && hasPrevAim) {
            float diffYaw = RotationUtility.normalizeYaw(p.getYRot() - prevAimYaw);
            float diffPitch = p.getXRot() - prevAimPitch;
            if (Math.abs(diffYaw) > 3.0f || Math.abs(diffPitch) > 3.0f) {
                float stepYaw = Math.clamp(diffYaw, -16.0f, 16.0f);
                float stepPitch = Math.clamp(diffPitch, -12.0f, 12.0f);
                float gcd = RotationUtility.getGCD() * 0.15f;
                if (gcd > 0.0f) {
                    stepYaw = Math.round(stepYaw / gcd) * gcd;
                    stepPitch = Math.round(stepPitch / gcd) * gcd;
                }
                prevAimYaw += stepYaw;
                prevAimPitch = RotationUtility.clampPitch(prevAimPitch + stepPitch);
                silentRotation.set(prevAimYaw, prevAimPitch);
                p.yHeadRot = prevAimYaw;
                p.yBodyRot = prevAimYaw;
                return;
            }
        }
        silentRotation.hasRotation = false;
        hasPrevAim = false;
        if (returnSlot != -1) {
            InventoryUtility.selectSlot(p, returnSlot);
            returnSlot = -1;
        }
    }

    @Nullable
    private int[] inputDir(MinecraftWrapper mc, net.minecraft.client.player.LocalPlayer p) {
        var opts = mc.getOptions();
        float fwd = 0f;
        float str = 0f;
        if (opts.keyUp.isDown()) fwd += 1f;
        if (opts.keyDown.isDown()) fwd -= 1f;
        if (opts.keyRight.isDown()) str += 1f;
        if (opts.keyLeft.isDown()) str -= 1f;
        if (fwd == 0f && str == 0f) return lastDir;
        float yaw = p.getYRot();
        double rad = Math.toRadians(yaw);
        double wx = -Math.sin(rad) * fwd - Math.cos(rad) * str;
        double wz = Math.cos(rad) * fwd - Math.sin(rad) * str;
        lastDir = new int[]{(int) Math.round(wx), (int) Math.round(wz)};
        return lastDir;
    }

    @Nullable
    private NeighborResult findNeighbor(int tx, int ty, int tz, boolean grim) {
        var player = MinecraftWrapper.getWrapper().getPlayer();
        var eye = player != null ? player.getEyePosition() : null;
        var bestNeighbor = (net.minecraft.core.BlockPos) null;
        var bestFace = net.minecraft.core.Direction.UP;
        double bestDist = Double.MAX_VALUE;

        for (var face : net.minecraft.core.Direction.values()) {
            int sx = tx + face.getStepX(), sy = ty + face.getStepY(), sz = tz + face.getStepZ();
            if (isAir(sx, sy, sz)) continue;
            var candidate = BlockUtility.pos(sx, sy, sz);
            var clickFace = face.getOpposite();
            if (grim && eye != null) {
                boolean safe = switch (clickFace) {
                    case UP -> eye.y >= candidate.getY() + 1;
                    case DOWN -> eye.y <= candidate.getY();
                    case NORTH -> eye.z <= candidate.getZ();
                    case SOUTH -> eye.z >= candidate.getZ() + 1;
                    case WEST -> eye.x <= candidate.getX();
                    case EAST -> eye.x >= candidate.getX() + 1;
                    default -> false;
                };
                if (!safe) continue;
            }
            double dist = eye != null
                ? eye.distanceToSqr(SwingUtility.centerOf(candidate))
                : 0;
            if (dist < bestDist) {
                bestDist = dist;
                bestNeighbor = candidate;
                bestFace = clickFace;
            }
        }
        if (bestNeighbor == null) return null;
        return new NeighborResult(bestNeighbor, bestFace);
    }

    private boolean isAir(int x, int y, int z) {
        var mc = MinecraftWrapper.getWrapper();
        if (mc.getLevel() == null) return false;
        var state = BlockUtility.getState(mc.getLevel(), x, y, z);
        return state.isAir() || state.canBeReplaced() || !state.getFluidState().isEmpty();
    }

    private static net.minecraft.world.phys.BlockHitResult hitFor(net.minecraft.core.BlockPos nb, net.minecraft.core.Direction face) {
        var faceVec = SwingUtility.vec3(face.getStepX(), face.getStepY(), face.getStepZ());
        var hitVec = SwingUtility.centerOf(nb).add(faceVec.scale(0.5));
        return SwingUtility.hitResult(hitVec, face, nb);
    }

    private int findPlaceableSlot(MinecraftWrapper mc, net.minecraft.client.player.LocalPlayer p, TargetResult target) {
        int fallback = -1;
        if (heldFirst) {
            int held = InventoryUtility.getSelectedSlot(p);
            var heldStack = InventoryUtility.getItem(p, held);
            if (!heldStack.isEmpty() && InventoryUtility.isBlockItem(heldStack)
                    && canPlaceAt(p, mc.getLevel(), heldStack, target)) {
                return held;
            }
        }
        for (int i = 0; i < 9; i++) {
            var stack = InventoryUtility.getItem(p, i);
            if (stack.isEmpty() || !InventoryUtility.isBlockItem(stack)) continue;
            if (fallback == -1) fallback = i;
            if (canPlaceAt(p, mc.getLevel(), stack, target)) return i;
        }
        for (int i = 9; i < 36; i++) {
            var stack = InventoryUtility.getItem(p, i);
            if (stack.isEmpty() || !InventoryUtility.isBlockItem(stack)) continue;
            if (!canPlaceAt(p, mc.getLevel(), stack, target)) continue;
            int free = InventoryUtility.findEmptyHotbarSlot(p);
            if (free == -1) free = fallback;
            if (free == -1) {
                for (int j = 0; j < 9; j++) {
                    if (!InventoryUtility.isBlockItem(InventoryUtility.getItem(p, j))) {
                        free = j;
                        break;
                    }
                }
            }
            if (free == -1) return -1;
            InventoryUtility.clickSlot(mc, p, i, free, InventoryUtility.SWAP);
            return -1;
        }
        return fallback;
    }

    private static boolean canPlaceAt(net.minecraft.client.player.LocalPlayer p, net.minecraft.client.multiplayer.ClientLevel level,
                                      net.minecraft.world.item.ItemStack stack, TargetResult target) {
        if (!(stack.getItem() instanceof net.minecraft.world.item.BlockItem bi)) return false;
        var hit = hitFor(target.neighbor, target.face);
        var ctx = new net.minecraft.world.item.context.BlockPlaceContext(p, net.minecraft.world.InteractionHand.MAIN_HAND, stack, hit);
        var state = bi.getBlock().getStateForPlacement(ctx);
        if (state == null) return false;
        if (!state.canSurvive(level, target.pos)) return false;
        return level.isUnobstructed(state, target.pos, net.minecraft.world.phys.shapes.CollisionContext.placementContext(p));
    }

    private record TargetResult(net.minecraft.core.BlockPos pos, net.minecraft.core.BlockPos neighbor, net.minecraft.core.Direction face) {}

    private record NeighborResult(net.minecraft.core.BlockPos neighbor, net.minecraft.core.Direction face) {}
}
