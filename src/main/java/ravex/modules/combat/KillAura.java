package ravex.modules.combat;
import ravex.modules.annotations.Module;
import ravex.modules.annotations.Parameter;
import ravex.modules.Modules;
import ravex.utility.misc.CombatUtility;
import ravex.utility.misc.GameModeUtility;
import ravex.mcwrapper.MinecraftWrapper;
import ravex.utility.misc.EntityUtility;
import ravex.utility.misc.PotionUtility;
import ravex.utility.movement.MoveUtility;
import ravex.modules.movement.Speed;
import ravex.utility.network.NetworkUtility;
import ravex.event.Subscribe;
import ravex.event.network.PacketEvent;
import ravex.utility.player.InventoryUtility;
import ravex.utility.player.PlayerUtility;
import ravex.utility.player.rotation.RotationUtility;
import ravex.utility.player.rotation.SilentRotationUtility;
import java.util.ArrayList;
import java.util.List;
import org.joml.Matrix4f;

@Module(name = "KillAura", category = "Combat")
public class KillAura {
    @Parameter(name = "Mode", modes = {"Tracker", "Snap", "Snap2", "HvH"})
    public String mode = "Snap2";

    @Parameter(name = "Range", min = 2.0, max = 6.0, step = 0.1)
    public double range = 3.0;
    @Parameter(name = "Attack Cooldown", min = 0.0, max = 1.0, step = 0.05)
    public double cooldownThreshold = 0.5;

    @Parameter(name = "Targets", options = {"Players", "Monsters", "Passives", "Invisibles", "Creative"})
    public List<String> targets = new ArrayList<>(List.of("Players", "Monsters"));

    @Parameter(name = "SmartCrits")
    public boolean smartCrits = true;
    @Parameter(name = "OnlyCritz", visible = "smartCrits")
    public boolean onlyCritz = true;
    @Parameter(name = "AutoJump", visible = "smartCrits")
    public boolean autoJump = false;

    @Parameter(name = "Sprint", modes = {"Normal", "Legit", "HvH"})
    public String sprintMode = "Normal";

    @Parameter(name = "Shield", modes = {"Ignore", "Pause", "Unblock"})
    public String shieldMode = "Unblock";
    @Parameter(name = "ShieldFucker")
    public boolean shieldBreaker = true;

    @Parameter(name = "AutoWeapon")
    public boolean autoWeapon = false;

    @Parameter(name = "Advanced", group = true)
    public boolean advanced = false;

    @Parameter(name = "MinFall", min = 0.0, max = 1.0, step = 0.05, visible = "advanced")
    public double minFall = 0.0;

    @Parameter(name = "Target ESP", visible = "advanced")
    public boolean targetEsp = true;
    @Parameter(name = "ESP Mode", modes = {"RaveXV1", "Circle", "Square"}, visible = "advanced&&targetEsp")
    public String targetEspMode = "Circle";
    @Parameter(name = "ESP Color", color = true, visible = "advanced&&targetEsp")
    public int targetEspColor = 0xFF40A9F8;

    @Parameter(name = "ThroughWalls", visible = "advanced")
    public boolean throughWalls = true;

    @Parameter(name = "SwapMode", modes = {"Normal", "Silent", "None"}, visible = "advanced")
    public String swapMode = "Normal";
    @Parameter(name = "SwordsOnly", visible = "advanced")
    public boolean swordsOnly = false;

    @Parameter(name = "FreeLook", visible = "advanced")
    public boolean freeLook = true;
    @Parameter(name = "KeepSprint", visible = "advanced")
    public boolean keepSprint = false;
    @Parameter(name = "KeepSprint Speed", min = 0.0, max = 100.0, step = 5.0, visible = "advanced")
    public double keepSprintSpeed = 100.0;
    @Parameter(name = "FOV", min = 30.0, max = 180.0, step = 5.0, visible = "advanced")
    public double fov = 75.0;
    @Parameter(name = "AttackTiming", modes = {"Pre", "Post"}, visible = "advanced")
    public String attackTiming = "Pre";
    @Parameter(name = "AimRange", min = 0.0, max = 3.0, step = 0.1, visible = "advanced")
    public double aimRange = 0.8;
    @Parameter(name = "InteractTicks", min = 1, max = 5, step = 1, visible = "advanced")
    public int interactTicks = 2;
    @Parameter(name = "MinYawStep", min = 5.0, max = 90.0, step = 1.0, visible = "advanced")
    public double minYawStep = 22.0;
    @Parameter(name = "MaxYawStep", min = 10.0, max = 120.0, step = 1.0, visible = "advanced")
    public double maxYawStep = 38.0;
    @Parameter(name = "MaxPitchStep", min = 5.0, max = 60.0, step = 1.0, visible = "advanced")
    public double maxPitchStep = 18.0;
    @Parameter(name = "HitboxAim", visible = "advanced")
    public boolean hitboxAim = true;
    @Parameter(name = "PauseWhileEating", visible = "advanced")
    public boolean pauseWhileEating = false;
    @Parameter(name = "RayTrace", modes = {"Off", "Hitbox", "Alternative"}, visible = "advanced")
    public String rayTrace = "Hitbox";
    public static final SilentRotationUtility silentRotation = new SilentRotationUtility();
    private net.minecraft.world.entity.LivingEntity currentTarget = null;
    private long lastAttackTime = 0;
    private float prevYaw = 0;
    private float prevPitch = 0;
    private int airTicks = 0;
    private double predictedFall = 0.0;
    private int groundJumpTicks = 0;
    private int snap2Ticks = 0;
    private net.minecraft.world.phys.Vec3 hitboxPoint = net.minecraft.world.phys.Vec3.ZERO;
    private net.minecraft.world.phys.Vec3 hitboxMotion = net.minecraft.world.phys.Vec3.ZERO;

    private int sprintResetTicks = 0;
    private int shieldSuppressTicks = 0;
    private int shieldUnblockDelayTicks = 0;
    private int shieldReblockGraceTicks = 0;
    private int shieldBreakReturnSlot = -1;
    private int shieldBreakReturnTicks = 0;
    public static boolean serverSprinting = false;

    public static void onCritSound(long now) {
    }

    private static float scanProgress = 0f;
    private static float prevScanProgress = 0f;
    private static float slowRotation = 0f;
    private static float prevSlowRotation = 0f;
    private static float circleStep = 0f;
    private static float prevCircleStep = 0f;
    private static float squareAngle = 0f;
    private static float prevSquareAngle = 0f;
    private static float squareSpeed = 0f;
    private static boolean squareFlipSpeed = false;

    public net.minecraft.world.entity.LivingEntity getCurrentTarget() {
        return currentTarget;
    }

    public static boolean hasSilentRotations() {
        return silentRotation.hasRotation;
    }

    private boolean anglesUpdatedThisTick = false;
    private net.minecraft.world.entity.LivingEntity lastAngleTarget = null;
    private float lastCalcYaw = 0f;
    private float lastCalcPitch = 0f;
    private long critWaitStartMs = 0L;

    public void onEnable() {
        var mc = MinecraftWrapper.getWrapper();
        if (mc.getPlayer() != null) {
            serverSprinting = PlayerUtility.isSprinting(mc.getPlayer());
            prevYaw = mc.getPlayer().getYRot();
            prevPitch = mc.getPlayer().getXRot();
            lastCalcYaw = prevYaw;
            lastCalcPitch = prevPitch;
        }
        anglesUpdatedThisTick = false;
        lastAngleTarget = null;
        critWaitStartMs = 0L;
        shieldSuppressTicks = 0;
        shieldUnblockDelayTicks = 0;
        shieldReblockGraceTicks = 0;
        shieldBreakReturnSlot = -1;
        shieldBreakReturnTicks = 0;
    }

    @Subscribe
    public void onPacket(PacketEvent event) {
        if (!event.isSend()) return;
        if (event.getPacket() instanceof net.minecraft.network.protocol.game.ServerboundPlayerCommandPacket cmd) {
            var action = cmd.getAction();
            if (action == net.minecraft.network.protocol.game.ServerboundPlayerCommandPacket.Action.START_SPRINTING)
                serverSprinting = true;
            else if (action == net.minecraft.network.protocol.game.ServerboundPlayerCommandPacket.Action.STOP_SPRINTING)
                serverSprinting = false;
        }
    }

    public void onDisable() {
        silentRotation.hasRotation = false;
        currentTarget = null;
        prevYaw = 0;
        prevPitch = 0;
        anglesUpdatedThisTick = false;
        lastAngleTarget = null;
        lastCalcYaw = 0f;
        lastCalcPitch = 0f;
        critWaitStartMs = 0L;
        sprintResetTicks = 0;
        shieldSuppressTicks = 0;
        shieldUnblockDelayTicks = 0;
        shieldReblockGraceTicks = 0;
        if (shieldBreakReturnSlot != -1) {
            var mc = MinecraftWrapper.getWrapper();
            if (mc.getPlayer() != null) {
                InventoryUtility.selectSlot(mc.getPlayer(), shieldBreakReturnSlot);
            }
            shieldBreakReturnSlot = -1;
        }
        shieldBreakReturnTicks = 0;
        airTicks = 0;
        predictedFall = 0.0;
        groundJumpTicks = 0;
        snap2Ticks = 0;
        hitboxPoint = net.minecraft.world.phys.Vec3.ZERO;
        hitboxMotion = net.minecraft.world.phys.Vec3.ZERO;
    }

    public static void onPreTick() {
        KillAura ka = Modules.get(KillAura.class);
        if (ka == null || !Modules.enabled(KillAura.class)) return;
        ka.anglesUpdatedThisTick = false;
        ka.lastAngleTarget = null;
        var mc = MinecraftWrapper.getWrapper();
        if (mc.getPlayer() == null || mc.getLevel() == null) return;

        if (ka.shieldSuppressTicks > 0) {
            ka.shieldSuppressTicks--;
        }
        if (ka.shieldUnblockDelayTicks > 0) {
            ka.shieldUnblockDelayTicks--;
        }
        if (ka.shieldReblockGraceTicks > 0) {
            ka.shieldReblockGraceTicks--;
        }
        if (ka.shieldBreakReturnTicks > 0) {
            ka.shieldBreakReturnTicks--;
            if (ka.shieldBreakReturnTicks == 0 && ka.shieldBreakReturnSlot != -1) {
                InventoryUtility.selectSlot(mc.getPlayer(), ka.shieldBreakReturnSlot);
                ka.shieldBreakReturnSlot = -1;
            }
        }

        boolean shieldSprintLock = ka.shieldSuppressTicks > 0
            || ka.shieldUnblockDelayTicks > 0
            || ka.shieldReblockGraceTicks > 0
            || (!"Ignore".equals(ka.shieldMode) && isUsingShield(mc.getPlayer()));

        if (shieldSprintLock) {
            mc.getPlayer().setSprinting(false);
        } else if (ka.sprintResetTicks > 0) {
            ka.sprintResetTicks--;
            mc.getPlayer().setSprinting(false);
            if (ka.sprintResetTicks == 0 && canStartSprint(mc)) {
                mc.getPlayer().setSprinting(true);
            }
        } else {
            switch (ka.sprintMode) {
                case "Legit" -> {
                    float cooldown = mc.getPlayer().getAttackStrengthScale(0.5f);
                    if (canStartSprint(mc) && cooldown >= 0.8f) {
                        mc.getPlayer().setSprinting(true);
                    }
                }
                case "HvH" -> {
                    if (canStartSprint(mc)) {
                        mc.getPlayer().setSprinting(true);
                    }
                }
            }
        }

        var player = mc.getPlayer();
        if (player.onGround()) {
            ka.airTicks = 0;
            ka.predictedFall = 0.0;
            if (mc.getOptions().keyJump.isDown() || ka.autoJump || Modules.enabled(Speed.class)) {
                ka.groundJumpTicks++;
            } else {
                ka.groundJumpTicks = 0;
            }
        } else {
            ka.airTicks++;
            ka.groundJumpTicks = 0;
            double vY = player.getDeltaMovement().y;
            if (vY < 0) {
                ka.predictedFall += -vY;
            }
        }

        var locked = ka.currentTarget;
        if (locked == null || EntityUtility.isDead(locked) || !ka.isValidTarget(mc, locked)) {
            locked = null;
        }
        var best = ka.findTarget(mc);
        if (best != null && (locked == null || (best != locked
                && eyeDistanceTo(mc, best) + 0.5 < eyeDistanceTo(mc, locked)))) {
            locked = best;
        }
        if (locked == null) {
            ka.currentTarget = null;
            silentRotation.hasRotation = false;
            ka.snap2Ticks = 0;
            ka.shieldUnblockDelayTicks = 0;
            ka.shieldSuppressTicks = Math.min(ka.shieldSuppressTicks, 1);
            ka.prevYaw = player.getYRot();
            ka.prevPitch = player.getXRot();
            return;
        }
        ka.currentTarget = locked;
        var target = locked;

        double distToTarget = Math.sqrt(target.getBoundingBox().distanceToSqr(player.getEyePosition()));
        if (distToTarget > ka.range + ka.aimRange) {
            silentRotation.hasRotation = false;
            return;
        }

        if (ka.autoJump && ka.smartCrits && player.onGround()
                && !mc.getOptions().keyJump.isDown() && !PlayerUtility.isUsingItem(player)
                && ka.shieldSuppressTicks == 0 && ka.shieldReblockGraceTicks == 0) {
            player.jumpFromGround();
        }

        boolean enemyBlocking = ka.shieldBreaker && isEnemyBlocking(target) && findAxeSlot(player) != -1;

        boolean shieldHoldingRot = ("Pause".equals(ka.shieldMode) && isUsingShield(player))
                || ("Unblock".equals(ka.shieldMode) && (ka.shieldReblockGraceTicks > 0
                    || (isUsingShield(player) && !enemyBlocking && player.getAttackStrengthScale(0.5f) < 0.70f)));
        if (shieldHoldingRot) {
            silentRotation.hasRotation = false;
            ka.prevYaw = player.getYRot();
            ka.prevPitch = player.getXRot();
            return;
        }

        boolean speedActive = Modules.enabled(Speed.class);
        boolean inAir = !player.onGround();
        boolean speedHopping = speedActive && MoveUtility.isMoving();
        boolean jumpHeld = mc.getOptions().keyJump.isDown() || ka.autoJump || speedHopping;
        boolean isJumping = inAir || (jumpHeld && ka.groundJumpTicks <= 5);
        boolean wantCrit = ka.smartCrits && canCritInState(player) && (ka.onlyCritz || isJumping);
        float preAttackScale = player.getAttackStrengthScale(0.5f);

        boolean attackImminent;
        if (enemyBlocking) {
            attackImminent = true;
        } else if (wantCrit) {
            attackImminent = preAttackScale >= 0.80f
                && (canPerformCrit(ka, player) || (inAir && player.getDeltaMovement().y < 0.12));
        } else {
            attackImminent = preAttackScale >= Math.max(0.75f, (float) ka.cooldownThreshold - 0.15f);
        }

        if ("Unblock".equals(ka.shieldMode) && isUsingShield(player)
                && distToTarget <= ka.range && attackImminent) {
            player.setSprinting(false);
            if (mc.getGameMode() != null) {
                mc.getGameMode().getRaw().releaseUsingItem(player);
            }
            ka.shieldUnblockDelayTicks = 1;
            ka.shieldSuppressTicks = 2;
        }

        if (ka.mode.startsWith("Snap2") && attackImminent) {
            ka.snap2Ticks = Math.max(ka.snap2Ticks, ka.interactTicks);
            if (wantCrit && (player.isSprinting() || serverSprinting)) {
                player.setSprinting(false);
            }
        }

        float[] freshAngles = ka.calculateAngles(mc, target);
        float freshYaw   = freshAngles[0];
        float freshPitch = RotationUtility.clampPitch(freshAngles[1]);
        ka.lastCalcYaw = freshYaw;
        ka.lastCalcPitch = freshPitch;
        ka.lastAngleTarget = target;
        ka.anglesUpdatedThisTick = true;

        silentRotation.set(freshYaw, freshPitch);

        if (ka.mode.startsWith("Snap2") || ka.attackTiming.equals("Pre")) {
            tryAttack(ka, mc, target, freshYaw, freshPitch);
        }
    }
    public void onTick() {
        var mc = MinecraftWrapper.getWrapper();
        if (mc.getPlayer() == null || mc.getLevel() == null) {
            silentRotation.hasRotation = false;
            return;
        }

        var locked = currentTarget;
        if (locked == null || EntityUtility.isDead(locked) || !isValidTarget(mc, locked)) {
            locked = null;
        }
        var best = findTarget(mc);
        if (best != null && (locked == null || (best != locked
                && eyeDistanceTo(mc, best) + 0.5 < eyeDistanceTo(mc, locked)))) {
            locked = best;
        }
        if (locked == null) {
            currentTarget = null;
            silentRotation.hasRotation = false;
            snap2Ticks = 0;
            prevYaw = mc.getPlayer().getYRot();
            prevPitch = mc.getPlayer().getXRot();
            return;
        }
        currentTarget = locked;
        var target = locked;

        boolean tickSpeedActive = Modules.enabled(Speed.class);
        boolean tickInAir = !mc.getPlayer().onGround();
        boolean tickSpeedHopping = tickSpeedActive && MoveUtility.isMoving();
        boolean tickJumpHeld = mc.getOptions().keyJump.isDown() || autoJump || tickSpeedHopping;
        boolean tickIsJumping = tickInAir || (tickJumpHeld && groundJumpTicks <= 5);
        boolean tickWantCrit = smartCrits && (onlyCritz || tickIsJumping);

        if (mode.startsWith("Snap2")) {
            boolean imminent;
            if (tickWantCrit) {
                imminent = canPerformCrit(this, mc.getPlayer()) && mc.getPlayer().getAttackStrengthScale(0.5f) >= 0.85f;
                if (!imminent && tickInAir && mc.getPlayer().getAttackStrengthScale(0.5f) >= 0.85f && mc.getPlayer().getDeltaMovement().y < 0.15) {
                    imminent = true;
                }
            } else {
                imminent = mc.getPlayer().getAttackStrengthScale(0.5f) >= Math.max(0.75f, (float) cooldownThreshold - 0.1f);
            }
            if (imminent) {
                snap2Ticks = Math.max(snap2Ticks, interactTicks);
            }
        }

        boolean tickEnemyBlocking = shieldBreaker && isEnemyBlocking(target) && findAxeSlot(mc.getPlayer()) != -1;
        boolean tickShieldHoldingRot = ("Pause".equals(shieldMode) && isUsingShield(mc.getPlayer()))
                || ("Unblock".equals(shieldMode) && (shieldReblockGraceTicks > 0
                    || (isUsingShield(mc.getPlayer()) && !tickEnemyBlocking && mc.getPlayer().getAttackStrengthScale(0.5f) < 0.70f)));
        if (tickShieldHoldingRot) {
            silentRotation.hasRotation = false;
            anglesUpdatedThisTick = false;
            lastAngleTarget = null;
            prevYaw = mc.getPlayer().getYRot();
            prevPitch = mc.getPlayer().getXRot();
        } else {
            float yaw, pitch;
            if (anglesUpdatedThisTick && target == lastAngleTarget) {
                yaw = lastCalcYaw;
                pitch = lastCalcPitch;
            } else {
                float[] angles = calculateAngles(mc, target);
                yaw   = angles[0];
                pitch = RotationUtility.clampPitch(angles[1]);
            }
            anglesUpdatedThisTick = false;
            lastAngleTarget = null;

            silentRotation.set(yaw, pitch);
            if (freeLook) {
                mc.getPlayer().yHeadRot = yaw;
                mc.getPlayer().yBodyRot = yaw;
            } else {
                mc.getPlayer().setYRot(yaw);
                mc.getPlayer().setXRot(pitch);
                mc.getPlayer().yHeadRot = yaw;
                mc.getPlayer().yBodyRot = yaw;
            }

            if (autoJump && smartCrits && mc.getPlayer().onGround()
                    && !mc.getOptions().keyJump.isDown() && currentTarget != null
                    && !PlayerUtility.isUsingItem(mc.getPlayer())
                    && shieldSuppressTicks == 0 && shieldReblockGraceTicks == 0)
                mc.getPlayer().jumpFromGround();

            if (currentTarget != null && attackTiming.equals("Post") && !mode.startsWith("Snap2")) {
                tryAttack(this, mc, currentTarget, yaw, pitch);
            }
        }

        if (snap2Ticks > 0) {
            snap2Ticks--;
        }

        prevScanProgress = scanProgress;
        scanProgress += 0.02f;
        if (scanProgress >= 2.0f) {
            scanProgress -= 2.0f;
            prevScanProgress -= 2.0f;
        }

        prevSlowRotation = slowRotation;
        slowRotation += 2.0f;
        if (slowRotation >= 360.0f) {
            slowRotation -= 360.0f;
            prevSlowRotation -= 360.0f;
        }

        prevCircleStep = circleStep;
        circleStep += 0.15f;

        prevSquareAngle = squareAngle;
        squareAngle += squareSpeed;
        if (squareSpeed > 25) squareFlipSpeed = true;
        if (squareSpeed < -25) squareFlipSpeed = false;
        squareSpeed = squareFlipSpeed ? squareSpeed - 0.5f : squareSpeed + 0.5f;
    }

    private static boolean isHvH(KillAura ka) {
        return "HvH".equals(ka.mode);
    }

    private static boolean canCritInState(net.minecraft.client.player.LocalPlayer player) {
        return !(player.getAbilities().flying
                || player.isFallFlying()
                || player.hasEffect(net.minecraft.world.effect.MobEffects.SLOW_FALLING)
                || player.hasEffect(net.minecraft.world.effect.MobEffects.BLINDNESS)
                || player.hasEffect(net.minecraft.world.effect.MobEffects.LEVITATION)
                || player.isInWater() || player.isInLava()
                || player.onClimbable() || player.isPassenger());
    }

    private static boolean canPerformCrit(KillAura ka, net.minecraft.client.player.LocalPlayer player) {
        if (!canCritInState(player)) {
            return false;
        }
        if (player.onGround()) return false;

        double velY = player.getDeltaMovement().y;
        if (velY >= -0.02) return false;

        if (ka.minFall > 0.0) {
            return player.fallDistance >= ka.minFall;
        }
        return player.fallDistance > 0.0F;
    }

    private static net.minecraft.world.phys.Vec3 centerAimPoint(net.minecraft.world.phys.Vec3 eyePos, net.minecraft.world.entity.LivingEntity target) {
        var box = target.getBoundingBox();
        double cx = (box.minX + box.maxX) * 0.5;
        double minY = box.minY + Math.min(0.30, (box.maxY - box.minY) * 0.25);
        double maxY = box.maxY - Math.min(0.20, (box.maxY - box.minY) * 0.20);
        double cy = Math.clamp(eyePos.y, minY, Math.max(minY, maxY));
        double cz = (box.minZ + box.maxZ) * 0.5;
        return new net.minecraft.world.phys.Vec3(cx, cy, cz);
    }

    private static void tryAttack(KillAura ka, MinecraftWrapper mc, net.minecraft.world.entity.LivingEntity target, float yaw, float pitch) {
        var player = mc.getPlayer();
        if (player == null || target == null || EntityUtility.isDead(target)) return;

        if (ka.pauseWhileEating && PlayerUtility.isUsingItem(player) && !Modules.enabled(ravex.modules.player.MultiTask.class)) {
            var stack = player.getUseItem();
            if (InventoryUtility.getFoodProperties(stack) != null || InventoryUtility.isPotion(stack) || InventoryUtility.isGoldenApple(stack) || InventoryUtility.isEnchantedGoldenApple(stack)) {
                return;
            }
        }

        var eyePos = player.getEyePosition();
        double dist = Math.sqrt(target.getBoundingBox().distanceToSqr(eyePos));
        if (dist > ka.range) return;

        if (!checkRayTrace(mc, target, yaw, pitch, ka.rayTrace, ka.range, isHvH(ka))) return;

        boolean hvh = isHvH(ka);
        boolean speedActive = Modules.enabled(Speed.class);
        boolean inAir = !player.onGround();
        boolean speedHopping = speedActive && MoveUtility.isMoving();
        boolean jumpHeld = mc.getOptions().keyJump.isDown() || ka.autoJump || speedHopping;
        boolean isJumping = inAir || (jumpHeld && ka.groundJumpTicks <= 5);
        boolean critPossible = canCritInState(player);
        boolean wantCrit = ka.smartCrits && critPossible && (ka.onlyCritz || isJumping);

        int axeSlot = ka.shieldBreaker && isEnemyBlocking(target) ? findAxeSlot(player) : -1;
        boolean breakingShield = axeSlot != -1;

        long now = System.currentTimeMillis();
        if (!breakingShield) {
            float attackScale = player.getAttackStrengthScale(0.5f);
            if (target.hurtTime > 4 && attackScale < 0.85f) return;

            if (wantCrit) {
                if (!canPerformCrit(ka, player)) {
                    // Avoid soft-locking when jumping under a low 2-block ceiling if OnlyCritz is off
                    if (!ka.onlyCritz && attackScale >= 0.99f) {
                        if (ka.critWaitStartMs == 0L) ka.critWaitStartMs = now;
                        if (now - ka.critWaitStartMs < 420L) return;
                    } else {
                        return;
                    }
                } else {
                    ka.critWaitStartMs = 0L;
                    if (attackScale <= 0.90f) return;
                }
            } else {
                ka.critWaitStartMs = 0L;
                if (attackScale < (float) ka.cooldownThreshold) return;
            }
        }

        if (now - ka.lastAttackTime < 45) return;

        if (ka.mode.equals("Tracker")) {
            var targetAimPos = centerAimPoint(eyePos, target);
            float[] desired = RotationUtility.anglesTo(eyePos, targetAimPos);
            float yawDiff   = Math.abs(RotationUtility.normalizeYaw(yaw - desired[0]));
            float pitchDiff = Math.abs(pitch - desired[1]);
            float maxDiffYaw = speedActive || dist < 1.8 ? 48.0f : 34.0f;
            float maxDiffPitch = speedActive || dist < 1.8 ? 42.0f : 32.0f;
            if (yawDiff > maxDiffYaw || pitchDiff > maxDiffPitch) return;
        }

        if (ka.mode.equals("Snap2") && !hvh) {
            if (!ka.isPlayerAimingAt(mc, target, ka.range + 0.3)) return;
            var aimPos = centerAimPoint(eyePos, target);
            float[] desired = RotationUtility.anglesTo(eyePos, aimPos);
            float yawDiff = Math.abs(RotationUtility.normalizeYaw(yaw - desired[0]));
            float pitchDiff = Math.abs(pitch - desired[1]);
            double maxAllowedYaw = Math.max(ka.fov / 2.0, 45.0);
            if (yawDiff > maxAllowedYaw || pitchDiff > 55.0f) return;
        }

        boolean snap2 = ka.mode.startsWith("Snap2");

        if (isUsingShield(player)) {
            if ("Pause".equals(ka.shieldMode)) {
                return;
            }
            if ("Unblock".equals(ka.shieldMode)) {
                player.setSprinting(false);
                if (mc.getGameMode() != null) {
                    mc.getGameMode().getRaw().releaseUsingItem(player);
                }
                int autoDelay = computeAutoShieldDelay(player);
                ka.shieldUnblockDelayTicks = autoDelay;
                ka.shieldSuppressTicks = autoDelay + 2;
                return;
            }
        }
        if ("Unblock".equals(ka.shieldMode) && ka.shieldUnblockDelayTicks > 0) {
            return;
        }

        if (breakingShield) {
            int currentSlot = InventoryUtility.getSelectedSlot(player);
            if (axeSlot != currentSlot) {
                if (ka.shieldBreakReturnSlot == -1) {
                    ka.shieldBreakReturnSlot = currentSlot;
                }
                InventoryUtility.selectSlot(player, axeSlot);
            }
            EntityUtility.attack(mc, target);
            EntityUtility.swingHand(mc);
            ka.lastAttackTime = now;
            if (ka.shieldBreakReturnSlot != -1) {
                ka.shieldBreakReturnTicks = 1;
            }
            if (snap2) ka.snap2Ticks = Math.max(ka.snap2Ticks, 1);
            if ("Unblock".equals(ka.shieldMode) && mc.getOptions().keyUse.isDown() && isHoldingShield(player)) {
                int reblockDelay = computeAutoShieldDelay(player);
                ka.shieldSuppressTicks = reblockDelay;
                ka.shieldReblockGraceTicks = reblockDelay + 1;
            }
            return;
        }

        if (snap2 && wantCrit && (player.isSprinting() || serverSprinting)) {
            player.setSprinting(false);
            ka.sprintResetTicks = 1;
            return;
        }

        boolean wasSprinting = player.isSprinting() || serverSprinting;
        if (wasSprinting && !snap2) {
            player.setSprinting(false);
            serverSprinting = false;
            NetworkUtility.sendPlayerCommand(net.minecraft.network.protocol.game.ServerboundPlayerCommandPacket.Action.STOP_SPRINTING);
        }

        ka.attack(mc, target);
        ka.lastAttackTime = now;

        if (wasSprinting) {
            if (snap2) {
                if (wantCrit || ka.sprintMode.equals("Legit")) {
                    player.setSprinting(false);
                    ka.sprintResetTicks = 1;
                }
            } else if (wantCrit || ka.sprintMode.equals("Legit")) {
                ka.sprintResetTicks = 1;
            } else {
                player.setSprinting(true);
                serverSprinting = true;
                NetworkUtility.sendPlayerCommand(net.minecraft.network.protocol.game.ServerboundPlayerCommandPacket.Action.START_SPRINTING);
            }
        }

        if (snap2) {
            ka.snap2Ticks = Math.max(ka.snap2Ticks, 1);
        }

        if ("Unblock".equals(ka.shieldMode) && mc.getOptions().keyUse.isDown() && isHoldingShield(player)) {
            int reblockDelay = computeAutoShieldDelay(player);
            ka.shieldSuppressTicks = reblockDelay;
            ka.shieldReblockGraceTicks = reblockDelay + 1;
        }

        if (ka.keepSprint) {
            if (player.hurtTime > 0) {
                player.setSprinting(true);
                double multiplier = ka.keepSprintSpeed / 100.0;
                if (multiplier < 1.0) {
                    var vel = player.getDeltaMovement();
                    MoveUtility.setMotion(vel.x * multiplier, vel.y, vel.z * multiplier);
                }
            }
            if (PotionUtility.hasBlindness(player) && PlayerUtility.isSprinting(player)) {
                player.setSprinting(false);
            }
        }
    }

    private static boolean canStartSprint(MinecraftWrapper mc) {
        if (shouldBlockSprint()) return false;
        var p = mc.getPlayer();
        if (p == null) return false;
        return p.input.hasForwardImpulse()
            && !PotionUtility.hasBlindness(p)
            && !p.isFallFlying()
            && !PlayerUtility.isUsingItem(p)
            && !p.horizontalCollision
            && p.getFoodData().getFoodLevel() > 6
            && !PlayerUtility.isSneaking(p);
    }

    public static boolean shouldBlockSprint() {
        KillAura ka = Modules.get(KillAura.class);
        if (ka == null || !Modules.enabled(KillAura.class)) return false;
        if (ka.sprintResetTicks > 0 || ka.shieldSuppressTicks > 0
                || ka.shieldUnblockDelayTicks > 0 || ka.shieldReblockGraceTicks > 0) {
            return true;
        }
        var player = MinecraftWrapper.getWrapper().getPlayer();
        return !"Ignore".equals(ka.shieldMode) && isUsingShield(player);
    }

    private static int computeAutoShieldDelay(net.minecraft.client.player.LocalPlayer player) {
        return 1;
    }

    public static boolean shouldSuppressShieldUse() {
        KillAura ka = Modules.get(KillAura.class);
        return ka != null && Modules.enabled(KillAura.class) && ka.shieldSuppressTicks > 0;
    }

    private static boolean isUsingShield(net.minecraft.client.player.LocalPlayer player) {
        return player != null && PlayerUtility.isUsingItem(player)
            && InventoryUtility.isItem(player.getUseItem(), "shield");
    }

    private static boolean isHoldingShield(net.minecraft.client.player.LocalPlayer player) {
        return player != null
            && (InventoryUtility.isItem(player.getOffhandItem(), "shield")
                || InventoryUtility.isItem(player.getMainHandItem(), "shield"));
    }

    private static boolean isEnemyBlocking(net.minecraft.world.entity.LivingEntity target) {
        return target instanceof net.minecraft.world.entity.player.Player targetPlayer
            && targetPlayer.isBlocking();
    }

    private static int findAxeSlot(net.minecraft.client.player.LocalPlayer player) {
        if (player == null) return -1;
        for (int i = 0; i < 9; i++) {
            if (InventoryUtility.isAxeItem(InventoryUtility.getItem(player, i))) {
                return i;
            }
        }
        return -1;
    }

    private static double eyeDistanceTo(MinecraftWrapper mc, net.minecraft.world.entity.LivingEntity le) {
        return Math.sqrt(le.getBoundingBox().distanceToSqr(mc.getPlayer().getEyePosition()));
    }

    private boolean isValidTarget(MinecraftWrapper mc, net.minecraft.world.entity.LivingEntity le) {
        if (EntityUtility.isSelf(le)) return false;
        if (EntityUtility.isDead(le)) return false;
        if (!targets.contains("Invisibles") && le.isInvisible()) return false;
        if (EntityUtility.isArmorStand(le)) return false;
        if (!targets.contains("Players") && EntityUtility.isPlayer(le)) return false;
        if (!targets.contains("Monsters") && EntityUtility.isHostile(le)) return false;
        if (!targets.contains("Passives") && EntityUtility.isPassive(le)) return false;
        if (!targets.contains("Creative") && le instanceof net.minecraft.world.entity.player.Player creativeCheck && GameModeUtility.isCreative(creativeCheck)) return false;
        if (eyeDistanceTo(mc, le) > range + aimRange + 0.3) return false;
        if (!throughWalls && !mc.getPlayer().hasLineOfSight(le)) return false;
        if (AntiBot.isBotCheck(le)) return false;
        if (mode.equals("Snap2") && !isPlayerAimingAt(mc, le, range + aimRange + 0.3)) {
            return false;
        }
        return true;
    }

    private boolean isPlayerAimingAt(MinecraftWrapper mc, net.minecraft.world.entity.LivingEntity target, double maxRange) {
        var player = mc.getPlayer();
        if (player == null || target == null) return false;
        if (InventoryUtility.getHitEntity(mc) == target) return true;

        var eyePos = player.getEyePosition();
        var lookVec = RotationUtility.getLookVector(player.getYRot(), player.getXRot());
        var endPos = eyePos.add(lookVec.scale(maxRange));
        var box = target.getBoundingBox().inflate(0.15);
        return box.contains(eyePos) || box.clip(eyePos, endPos).isPresent();
    }

    private net.minecraft.world.entity.LivingEntity findTarget(MinecraftWrapper mc) {

        final double BASE_BUFFER = 0.15;
        net.minecraft.world.entity.LivingEntity closest = null;
        double closestDist = Double.MAX_VALUE;

        for (var e : mc.getLevel().entitiesForRendering()) {
            if (!(e instanceof net.minecraft.world.entity.LivingEntity le)) continue;
            if (EntityUtility.isSelf(le)) continue;
            if (EntityUtility.isDead(le)) continue;
            if (!targets.contains("Invisibles") && le.isInvisible()) continue;
            if (EntityUtility.isArmorStand(le)) continue;
            if (!targets.contains("Players") && EntityUtility.isPlayer(le)) continue;
            if (!targets.contains("Monsters") && EntityUtility.isHostile(le)) continue;
            if (!targets.contains("Passives") && EntityUtility.isPassive(le)) continue;
            if (!targets.contains("Creative") && le instanceof net.minecraft.world.entity.player.Player creativeCheck && GameModeUtility.isCreative(creativeCheck)) continue;

            double dist = Math.sqrt(le.getBoundingBox().distanceToSqr(mc.getPlayer().getEyePosition()));

            var mobVel = le.getDeltaMovement();
            double mobSpeed = Math.sqrt(mobVel.x * mobVel.x + mobVel.z * mobVel.z);
            double buffer = BASE_BUFFER + Math.min(mobSpeed * 1.5, 0.1);

            if (dist > range + aimRange - buffer) continue;

            if (!throughWalls && !mc.getPlayer().hasLineOfSight(le)) continue;
            if (AntiBot.isBotCheck(e)) continue;
            if (mode.equals("Snap2") && !isPlayerAimingAt(mc, le, range + aimRange)) {
                continue;
            }

            if (dist < closestDist) {
                closestDist = dist;
                closest = le;
            }
        }
        return closest;
    }

    private void attack(MinecraftWrapper mc, net.minecraft.world.entity.LivingEntity target) {
        int originalSlot = InventoryUtility.getSelectedSlot(mc.getPlayer());
        int bestSlot = -1;
        if (autoWeapon && !swapMode.equals("None")) {
            double bestDmg = -1.0;
            for (int i = 0; i < 9; i++) {
                var stack = InventoryUtility.getItem(mc.getPlayer(), i);
                if (swordsOnly && !InventoryUtility.isSwordItem(stack)) continue;
                double dmg = CombatUtility.getWeaponDamage(stack);
                if (dmg > bestDmg) {
                    bestDmg = dmg;
                    bestSlot = i;
                }
            }
            if (bestSlot != -1 && bestSlot != originalSlot && bestDmg > 1.0) {
                if (swapMode.equals("Silent")) {
                    NetworkUtility.sendSetCarriedItem(bestSlot);
                } else {
                    InventoryUtility.selectSlot(mc.getPlayer(), bestSlot);
                }
            }
        }
        EntityUtility.attack(mc, target);
        EntityUtility.swingHand(mc);
        if (autoWeapon && swapMode.equals("Silent") && bestSlot != -1 && bestSlot != originalSlot) {
            NetworkUtility.sendSetCarriedItem(originalSlot);
        }
    }

    private float[] calculateAngles(MinecraftWrapper mc, net.minecraft.world.entity.LivingEntity target) {
        if (prevYaw == 0f && prevPitch == 0f) {
            prevYaw = mc.getPlayer().getYRot();
            prevPitch = mc.getPlayer().getXRot();
        }

        boolean moving = MoveUtility.isMoving() || Modules.enabled(Speed.class);

        float yaw, pitch;
        if (mode.equals("Tracker")) {
            var eyePos = mc.getPlayer().getEyePosition();
            var aimPos = centerAimPoint(eyePos, target);
            float[] angles = RotationUtility.anglesTo(eyePos, aimPos);
            float targetYaw = angles[0];
            float targetPitch = angles[1];

            float diffYaw = RotationUtility.normalizeYaw(targetYaw - prevYaw);
            float diffPitch = targetPitch - prevPitch;
            float absDiffYaw = Math.abs(diffYaw);

            double dist = Math.sqrt(target.getBoundingBox().distanceToSqr(eyePos));
            float closeBoost = dist < 1.8 ? 1.45f : (dist < 2.6 ? 1.15f : 1.0f);
            float MAX_YAW_SPEED   = (moving ? 115.0f : 65.0f) * closeBoost;
            float MAX_PITCH_SPEED = (moving ? 65.0f : 40.0f) * closeBoost;

            float tYaw   = Math.min(absDiffYaw / 45.0f, 1.0f);
            float tPitch = Math.min(Math.abs(diffPitch) / 40.0f, 1.0f);
            float speedYaw   = MAX_YAW_SPEED   * Math.max(0.45f, 1.4f * tYaw);
            float speedPitch = MAX_PITCH_SPEED * Math.max(0.45f, 1.4f * tPitch);

            speedYaw   = Math.max(speedYaw,   moving ? 14.0f : 5.0f);
            speedPitch = Math.max(speedPitch, moving ? 8.0f : 3.0f);

            float jitterYaw   = absDiffYaw < 3.0f ? 0f : (float) (Math.random() * 0.3 - 0.15);
            float jitterPitch = Math.abs(diffPitch) < 2.5f ? 0f : (float) (Math.random() * 0.25 - 0.125);

            float stepYaw   = Math.max(-speedYaw,   Math.min(speedYaw,   diffYaw))   + jitterYaw;
            float stepPitch = Math.max(-speedPitch, Math.min(speedPitch, diffPitch)) + jitterPitch;

            yaw = RotationUtility.normalizeYaw(prevYaw + stepYaw);
            pitch = RotationUtility.clampPitch(prevPitch + stepPitch);
        } else if (mode.equals("Snap")) {
            var chestPos = target.position().add(0, target.getBbHeight() * 0.65, 0);
            float[] angles = RotationUtility.anglesTo(mc.getPlayer().getEyePosition(), chestPos);
            yaw = angles[0];
            pitch = angles[1];
        } else if (mode.startsWith("Snap2")) {
            var aimPos = getLegitHitboxPoint(target);
            float[] angles = RotationUtility.anglesTo(mc.getPlayer().getEyePosition(), aimPos);
            float targetYaw = angles[0];
            float targetPitch = angles[1];

            float diffYaw = RotationUtility.normalizeYaw(targetYaw - prevYaw);
            float diffPitch = targetPitch - prevPitch;

            float absDiffYaw = Math.abs(diffYaw);
            float absDiffPitch = Math.abs(diffPitch);

            float tYaw = Math.min(absDiffYaw / 35.0f, 1.0f);
            float tPitch = Math.min(absDiffPitch / 28.0f, 1.0f);

            double yawCap = Math.min(maxYawStep, 36.0);
            double yawMin = Math.min(minYawStep, yawCap);
            double pitchCap = Math.min(maxPitchStep, 18.0);

            double currentMaxYaw = yawMin + (yawCap - yawMin) * (tYaw * (2.0 - tYaw));
            double currentMaxPitch = Math.max(3.5, pitchCap * (tPitch * (2.0 - tPitch)));

            if (snap2Ticks > 0) {
                currentMaxYaw = Math.min(currentMaxYaw * 1.15, 42.0);
                currentMaxPitch = Math.min(currentMaxPitch * 1.15, 22.0);
            }

            if (absDiffYaw < 3.0f) {
                currentMaxYaw = Math.min(currentMaxYaw, Math.max(1.2, absDiffYaw * 0.65));
            }
            if (absDiffPitch < 2.5f) {
                currentMaxPitch = Math.min(currentMaxPitch, Math.max(0.8, absDiffPitch * 0.65));
            }

            float clampedYawDiff = Math.clamp(diffYaw, (float) -currentMaxYaw, (float) currentMaxYaw);
            float clampedPitchDiff = Math.clamp(diffPitch, (float) -currentMaxPitch, (float) currentMaxPitch);

            float jitterYaw = absDiffYaw > 1.5f ? (float) ((Math.random() - 0.5) * 0.16) : 0f;
            float jitterPitch = absDiffPitch > 1.5f ? (float) ((Math.random() - 0.5) * 0.12) : 0f;

            float rawYaw = prevYaw + clampedYawDiff + jitterYaw;
            float rawPitch = Math.clamp(prevPitch + clampedPitchDiff + jitterPitch, -90.0f, 90.0f);

            float gcd = RotationUtility.getGCD() * 0.15f;
            if (gcd > 0f) {
                float dYaw = Math.round((rawYaw - prevYaw) / gcd) * gcd;
                float dPitch = Math.round((rawPitch - prevPitch) / gcd) * gcd;
                yaw = prevYaw + dYaw;
                pitch = Math.clamp(prevPitch + dPitch, -90.0f, 90.0f);
            } else {
                yaw = rawYaw;
                pitch = rawPitch;
            }
        } else {
            var headPos = target.getEyePosition();
            float[] angles = RotationUtility.anglesTo(mc.getPlayer().getEyePosition(), headPos);
            yaw = angles[0];
            pitch = angles[1];
        }

        prevYaw = mode.startsWith("Snap2") ? yaw : RotationUtility.normalizeYaw(yaw);
        prevPitch = RotationUtility.clampPitch(pitch);
        return new float[]{prevYaw, prevPitch};
    }

    private net.minecraft.world.phys.Vec3 getLegitHitboxPoint(net.minecraft.world.entity.LivingEntity target) {
        if (!hitboxAim) {
            return target.position().add(0, target.getBbHeight() * 0.5, 0);
        }
        double width = target.getBbWidth();
        double height = target.getBbHeight();
        double halfW = Math.min(width * 0.12, 0.06);

        if (hitboxMotion.equals(net.minecraft.world.phys.Vec3.ZERO)) {
            hitboxMotion = new net.minecraft.world.phys.Vec3(
                (Math.random() - 0.5) * 0.02,
                (Math.random() - 0.5) * 0.02,
                (Math.random() - 0.5) * 0.02
            );
        }

        hitboxPoint = hitboxPoint.add(hitboxMotion);

        double minMotionXZ = 0.003;
        double maxMotionXZ = 0.012;
        double minMotionY = 0.003;
        double maxMotionY = 0.015;

        double mx = hitboxMotion.x;
        double my = hitboxMotion.y;
        double mz = hitboxMotion.z;

        if (hitboxPoint.x >= halfW) {
            mx = -(minMotionXZ + Math.random() * (maxMotionXZ - minMotionXZ));
        } else if (hitboxPoint.x <= -halfW) {
            mx = (minMotionXZ + Math.random() * (maxMotionXZ - minMotionXZ));
        }

        if (hitboxPoint.y >= height - 0.15) {
            my = -(minMotionY + Math.random() * (maxMotionY - minMotionY));
        } else if (hitboxPoint.y <= 0.25) {
            my = (minMotionY + Math.random() * (maxMotionY - minMotionY));
        }

        if (hitboxPoint.z >= halfW) {
            mz = -(minMotionXZ + Math.random() * (maxMotionXZ - minMotionXZ));
        } else if (hitboxPoint.z <= -halfW) {
            mz = (minMotionXZ + Math.random() * (maxMotionXZ - minMotionXZ));
        }

        hitboxMotion = new net.minecraft.world.phys.Vec3(mx, my, mz);
        hitboxPoint = hitboxPoint.add((Math.random() - 0.5) * 0.008, 0, (Math.random() - 0.5) * 0.008);

        double clampedX = Math.clamp(hitboxPoint.x, -halfW, halfW);
        double clampedY = Math.clamp(hitboxPoint.y, 0.25, Math.max(height - 0.15, 0.3));
        double clampedZ = Math.clamp(hitboxPoint.z, -halfW, halfW);
        hitboxPoint = new net.minecraft.world.phys.Vec3(clampedX, clampedY, clampedZ);

        return target.position().add(hitboxPoint);
    }

    private static boolean checkRayTrace(MinecraftWrapper mc, net.minecraft.world.entity.LivingEntity target, float yaw, float pitch, String rayTraceMode, double reach, boolean lenient) {
        if ("Off".equals(rayTraceMode) || lenient) return true;
        var player = mc.getPlayer();
        if (player == null || target == null) return false;

        var eyePos = player.getEyePosition();
        var lookVec = RotationUtility.getLookVector(yaw, pitch);
        var endPos = eyePos.add(lookVec.scale(reach + 0.6));
        boolean alternative = "Alternative".equals(rayTraceMode);
        boolean fastMove = Modules.enabled(Speed.class) || player.getDeltaMovement().horizontalDistance() > 0.12
            || target.getDeltaMovement().horizontalDistance() > 0.12;
        double inflate = alternative ? 0.35 : (fastMove ? 0.26 : 0.16);

        var currentBox = target.getBoundingBox().inflate(inflate);
        if (currentBox.contains(eyePos)) return true;
        if (currentBox.clip(eyePos, endPos).isPresent()) return true;

        var prevBox = target.getBoundingBox().move(target.xOld - target.getX(), target.yOld - target.getY(), target.zOld - target.getZ()).inflate(inflate + 0.06);
        if (prevBox.contains(eyePos) || prevBox.clip(eyePos, endPos).isPresent()) return true;

        var mobVel = target.getDeltaMovement();
        if (fastMove || mobVel.lengthSqr() > 0.002) {
            var nextBox = target.getBoundingBox().move(mobVel.x, mobVel.y, mobVel.z).inflate(inflate + 0.08);
            if (nextBox.contains(eyePos) || nextBox.clip(eyePos, endPos).isPresent()) return true;
        }

        // At very close range or in Alternative mode, check angular cone to target center
        double dist = Math.sqrt(target.getBoundingBox().distanceToSqr(eyePos));
        if (alternative || dist < 1.8) {
            var aimPt = centerAimPoint(eyePos, target);
            float[] toAim = RotationUtility.anglesTo(eyePos, aimPt);
            float dyaw = Math.abs(RotationUtility.normalizeYaw(yaw - toAim[0]));
            float dpitch = Math.abs(pitch - toAim[1]);
            float maxCone = alternative ? 36.0f : 28.0f;
            if (dyaw <= maxCone && dpitch <= maxCone + 6.0f) return true;
        }

        return false;
    }

    private net.minecraft.world.entity.Entity espLastTarget = null;
    private float espAppear = 0f;
    private long espLastNanos = 0L;

    public void render(Matrix4f modelViewMatrix, net.minecraft.client.Camera camera, float tickDelta) {
        var mc = MinecraftWrapper.getWrapper();
        if (mc.getPlayer() == null) return;

        long now = System.nanoTime();
        float dt = espLastNanos == 0L ? (1f / 60f) : Math.min(0.05f, (now - espLastNanos) / 1_000_000_000f);
        espLastNanos = now;

        var activeTarget = (currentTarget != null && !EntityUtility.isDead(currentTarget)) ? currentTarget : null;
        if (activeTarget != null) {
            if (espLastTarget != activeTarget) {
                espLastTarget = activeTarget;
                espAppear = 0f;
            }
            espAppear += (1f - espAppear) * (1f - (float) Math.exp(-dt * 14f));
            if (espAppear > 0.995f) espAppear = 1f;
        } else {
            espAppear += (0f - espAppear) * (1f - (float) Math.exp(-dt * 16f));
            if (espAppear < 0.015f) {
                espAppear = 0f;
                espLastTarget = null;
                return;
            }
        }

        var target = espLastTarget;
        if (target == null || target.isRemoved()) {
            espLastTarget = null;
            espAppear = 0f;
            return;
        }
        float easedAppear = espAppear * espAppear * (3f - 2f * espAppear);

        if (targetEspMode.equals("RaveXV1")) {
            float progressVal = prevScanProgress + (scanProgress - prevScanProgress) * tickDelta;
            float rotation = prevSlowRotation + (slowRotation - prevSlowRotation) * tickDelta;
            ravex.utility.render.Render3DUtility.renderRaveXESP(
                modelViewMatrix,
                camera,
                target,
                targetEspColor,
                progressVal,
                rotation,
                tickDelta,
                easedAppear
            );
        } else if (targetEspMode.equals("Circle")) {
            ravex.utility.render.Render3DUtility.renderCircleESP(
                modelViewMatrix,
                camera,
                target,
                targetEspColor,
                circleStep,
                prevCircleStep,
                tickDelta,
                easedAppear
            );
        } else if (targetEspMode.equals("Square")) {
            float squareRot = prevSquareAngle + (squareAngle - prevSquareAngle) * tickDelta;
            ravex.utility.render.Render3DUtility.renderSquareESP(
                modelViewMatrix,
                camera,
                target,
                targetEspColor,
                squareRot,
                tickDelta,
                easedAppear
            );
        }
    }


}