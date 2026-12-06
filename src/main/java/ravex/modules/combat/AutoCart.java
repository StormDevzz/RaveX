package ravex.modules.combat;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.vehicle.minecart.MinecartTNT;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.item.enchantment.ItemEnchantments;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.BaseRailBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import ravex.RaveX;
import ravex.manager.FriendManager;
import ravex.mcwrapper.MinecraftWrapper;
import ravex.modules.annotations.Module;
import ravex.modules.annotations.Parameter;
import ravex.utility.misc.PhysicUtility;
import ravex.utility.network.NetworkUtility;
import ravex.utility.player.InventoryUtility;
import ravex.utility.player.SwingUtility;
import ravex.utility.player.rotation.AimUtility;
import ravex.utility.player.rotation.RotationUtility;
import ravex.utility.player.rotation.SilentRotationUtility;

import java.util.List;

/**
 * Fast Cart PvP ("Insta-Cart") combat module:
 * Strictly verifies all requirements (Rail + TNT Minecart + Flame-enchanted Bow + Arrows),
 * places a rail adjacent to the target with unobstructed arrow LOS, stacks TNT minecart(s),
 * draws the Flame bow long enough for guaranteed server arrow spawn, and detonates instantly.
 */
@Module(name = "AutoCart", category = "Combat")
public class AutoCart {
    @Parameter(name = "Range", min = 2.0, max = 6.0, step = 0.5)
    public double range = 4.5;
    @Parameter(name = "TargetRange", min = 3.0, max = 12.0, step = 0.5)
    public double targetRange = 6.0;
    @Parameter(name = "Carts", min = 1, max = 4, step = 1)
    public double cartCount = 1;
    @Parameter(name = "BowTicks", min = 4, max = 12, step = 1)
    public double bowChargeTicks = 5;
    @Parameter(name = "MinSelfDist", min = 0.0, max = 6.0, step = 0.5)
    public double minSelfDist = 2.0;
    @Parameter(name = "AutoTarget")
    public boolean autoTarget = true;
    @Parameter(name = "SwapMode", modes = {"Normal", "Silent"})
    public String swapMode = "Normal";
    @Parameter(name = "Rotate")
    public boolean rotate = true;
    @Parameter(name = "Bypass", modes = {"Vanilla", "Legit", "NCP"})
    public String bypass = "Vanilla";
    @Parameter(name = "RotateSpeed", min = 10, max = 180, step = 5)
    public double rotateSpeed = 180;
    @Parameter(name = "Repeat")
    public boolean repeat = true;
    @Parameter(name = "RepeatDelay", min = 2, max = 60, step = 1, visible = "repeat")
    public double repeatDelay = 8;

    public static BlockPos targetRenderPos = null;
    public static final SilentRotationUtility silentRotation = new SilentRotationUtility();

    private enum Stage { IDLE, START_BOW, CHARGING, RESTORE }

    private Stage stage = Stage.IDLE;
    private BlockPos activeRailPos = null;
    private int chargeTicks = 0;
    private int cooldownTicks = 0;
    private int bowSlot = -1;
    private int originalSlot = -1;
    private boolean firedOnce = false;

    public static boolean hasSilentRotations() {
        return silentRotation.hasRotation;
    }

    public void onEnable() {
        resetState(false);
        cooldownTicks = 0;
        firedOnce = false;
        var mc = MinecraftWrapper.getWrapper();
        if (mc.getPlayer() != null) {
            String missing = getMissingRequirement(mc);
            if (missing != null) {
                RaveX.LOGGER.info("[AutoCart] Missing requirement: {}", missing);
            }
        }
    }

    public void onDisable() {
        resetState(true);
        targetRenderPos = null;
        silentRotation.hasRotation = false;
    }

    private void resetState(boolean restoreSlot) {
        var mc = MinecraftWrapper.getWrapper();
        if ((stage == Stage.CHARGING || stage == Stage.START_BOW)
                && mc.getPlayer() != null && mc.getPlayer().isUsingItem()) {
            mc.getPlayer().stopUsingItem();
        }
        if (restoreSlot && originalSlot != -1 && mc.getPlayer() != null) {
            selectSlot(originalSlot, mc);
        }
        stage = Stage.IDLE;
        activeRailPos = null;
        chargeTicks = 0;
        bowSlot = -1;
        originalSlot = -1;
    }

    public void onTick() {
        var mc = MinecraftWrapper.getWrapper();
        if (mc.getPlayer() == null || mc.getLevel() == null || mc.getGameMode() == null) return;

        if (stage == Stage.RESTORE) {
            if (originalSlot != -1) {
                selectSlot(originalSlot, mc);
            }
            originalSlot = -1;
            bowSlot = -1;
            activeRailPos = null;
            chargeTicks = 0;
            stage = Stage.IDLE;
            silentRotation.hasRotation = false;
            return;
        }

        if (stage == Stage.START_BOW) {
            tickStartBow(mc);
            return;
        }

        if (stage == Stage.CHARGING) {
            tickCharging(mc);
            return;
        }

        if (!repeat && firedOnce) return;
        if (cooldownTicks > 0) {
            cooldownTicks--;
            return;
        }

        // First: if a TNT minecart is already sitting next to an enemy with clear shot, shoot it immediately!
        int flameBowSlot = findFlameBowSlot(mc);
        if (flameBowSlot != -1 && hasArrow(mc)) {
            MinecartTNT existingCart = findReadyTntMinecart(mc);
            if (existingCart != null) {
                originalSlot = InventoryUtility.getSelectedSlot(mc.getPlayer());
                activeRailPos = existingCart.blockPosition();
                targetRenderPos = activeRailPos;
                bowSlot = flameBowSlot;
                chargeTicks = 0;
                beginBowDraw(mc, aimPointForCart(mc, existingCart));
                stage = Stage.CHARGING;
                return;
            }
        }

        // All 4 Cart PvP requirements must be satisfied before placing anything
        if (!hasAllRequirements(mc)) {
            targetRenderPos = null;
            return;
        }

        BlockPos railPos = findPlacementRailPos(mc);
        if (railPos == null) {
            targetRenderPos = null;
            return;
        }

        executePlace(mc, railPos);
    }

    private void executePlace(MinecraftWrapper mc, BlockPos railPos) {
        int railSlot = findRailSlot(mc);
        int cartSlot = findItemSlot(mc, Items.TNT_MINECART);
        int flameBowSlot = findFlameBowSlot(mc);
        if (railSlot == -1 || cartSlot == -1 || flameBowSlot == -1 || !hasArrow(mc)) return;

        BlockPos supportPos = railPos.below();
        originalSlot = InventoryUtility.getSelectedSlot(mc.getPlayer());
        targetRenderPos = railPos;

        // 1. Place rail on support block if not already present
        BlockState existingRail = mc.getLevel().getBlockState(railPos);
        if (!(existingRail.getBlock() instanceof BaseRailBlock)) {
            Vec3 supportTop = new Vec3(supportPos.getX() + 0.5, supportPos.getY() + 1.0, supportPos.getZ() + 0.5);
            if (rotate) faceAndSync(mc, supportTop);
            selectSlot(railSlot, mc);
            useItemOn(mc, supportPos, Direction.UP, supportTop);
        }

        // 2. Place TNT minecart(s) directly on the rail
        Vec3 railCenter = new Vec3(railPos.getX() + 0.5, railPos.getY() + 0.125, railPos.getZ() + 0.5);
        if (rotate) faceAndSync(mc, railCenter);
        selectSlot(cartSlot, mc);
        int count = Math.max(1, Math.min(4, (int) cartCount));
        for (int i = 0; i < count; i++) {
            int curCartSlot = findItemSlot(mc, Items.TNT_MINECART);
            if (curCartSlot == -1) break;
            if (curCartSlot != cartSlot) {
                cartSlot = curCartSlot;
                selectSlot(cartSlot, mc);
            }
            useItemOn(mc, railPos, Direction.UP, railCenter);
        }

        // 3. Switch to Flame bow immediately; start drawing on next tick once server registers slot + cart
        selectSlot(flameBowSlot, mc);
        Vec3 cartAim = new Vec3(railPos.getX() + 0.5, railPos.getY() + 0.38, railPos.getZ() + 0.5);
        if (rotate) faceAndSync(mc, cartAim);

        activeRailPos = railPos;
        bowSlot = flameBowSlot;
        chargeTicks = 0;
        stage = Stage.START_BOW;
    }

    private void tickStartBow(MinecraftWrapper mc) {
        if (activeRailPos == null || bowSlot == -1 || !hasArrow(mc)) {
            resetState(true);
            return;
        }
        Vec3 aimPoint = findCartAimPoint(mc, activeRailPos);
        beginBowDraw(mc, aimPoint);
        chargeTicks = 0;
        stage = Stage.CHARGING;
    }

    private void beginBowDraw(MinecraftWrapper mc, Vec3 aimPoint) {
        // Force actual selected hotbar slot to bow so client & server bow-use timer ticks cleanly
        InventoryUtility.selectSlot(mc.getPlayer(), bowSlot);
        NetworkUtility.sendSetCarriedItem(bowSlot);
        float[] angles = faceAndSync(mc, aimPoint);
        mc.getGameMode().useItem(mc.getPlayer(), InteractionHand.MAIN_HAND);
        if (!mc.getPlayer().isUsingItem()) {
            NetworkUtility.sendUseItem(InteractionHand.MAIN_HAND, angles[0], angles[1]);
        }
    }

    private void tickCharging(MinecraftWrapper mc) {
        if (activeRailPos == null || bowSlot == -1 || !hasArrow(mc)) {
            resetState(true);
            return;
        }

        if (InventoryUtility.getSelectedSlot(mc.getPlayer()) != bowSlot) {
            InventoryUtility.selectSlot(mc.getPlayer(), bowSlot);
            NetworkUtility.sendSetCarriedItem(bowSlot);
        }

        Vec3 aimPoint = findCartAimPoint(mc, activeRailPos);
        float[] angles = faceAndSync(mc, aimPoint);

        if (!mc.getPlayer().isUsingItem()) {
            mc.getGameMode().useItem(mc.getPlayer(), InteractionHand.MAIN_HAND);
            chargeTicks = 0;
            return;
        }

        chargeTicks++;
        int requiredTicks = Math.max(4, (int) bowChargeTicks);
        if (chargeTicks >= requiredTicks) {
            // Sync exact aim rotation packet immediately before releasing the Flame arrow!
            NetworkUtility.sendRot(angles[0], angles[1], mc.getPlayer().onGround(), mc.getPlayer().horizontalCollision);
            mc.getGameMode().releaseUsingItem(mc.getPlayer());
            firedOnce = true;
            cooldownTicks = Math.max(2, (int) repeatDelay);
            // Restore original slot on the next tick so server never cancels the bow release
            stage = Stage.RESTORE;
        }
    }

    @Nullable
    private MinecartTNT findReadyTntMinecart(MinecraftWrapper mc) {
        var player = mc.getPlayer();
        if (player == null || mc.getLevel() == null) return null;
        Player target = autoTarget ? findNearestTarget(mc) : null;
        if (autoTarget && target == null) return null;

        Vec3 eye = player.getEyePosition();
        AABB search = player.getBoundingBox().inflate(range + 2.0);
        List<MinecartTNT> carts = mc.getLevel().getEntitiesOfClass(MinecartTNT.class, search);
        MinecartTNT best = null;
        double bestDist = Double.MAX_VALUE;
        for (MinecartTNT cart : carts) {
            if (!cart.isAlive() || cart.isRemoved()) continue;
            Vec3 cPos = cart.getBoundingBox().getCenter();
            if (eye.distanceTo(cPos) > range + 2.5) continue;
            if (target != null) {
                double dTarget = target.position().distanceTo(cPos);
                if (dTarget > 3.4) continue;
                if (target.getBoundingBox().clip(eye, cPos).isPresent()) continue;
                if (!hasClearShot(mc, eye, cPos, cart.blockPosition())) continue;
                if (dTarget < bestDist) {
                    bestDist = dTarget;
                    best = cart;
                }
            } else {
                double dSelf = eye.distanceTo(cPos);
                if (hasClearShot(mc, eye, cPos, cart.blockPosition()) && dSelf < bestDist) {
                    bestDist = dSelf;
                    best = cart;
                }
            }
        }
        return best;
    }

    private Vec3 aimPointForCart(MinecraftWrapper mc, MinecartTNT cart) {
        Vec3 base = cart.getBoundingBox().getCenter();
        double dist = mc.getPlayer().getEyePosition().distanceTo(base);
        return base.add(0.0, Math.min(0.28, dist * 0.035), 0.0);
    }

    private Vec3 findCartAimPoint(MinecraftWrapper mc, BlockPos railPos) {
        AABB searchBox = new AABB(railPos).inflate(1.2);
        List<MinecartTNT> carts = mc.getLevel().getEntitiesOfClass(MinecartTNT.class, searchBox);
        if (!carts.isEmpty()) {
            return aimPointForCart(mc, carts.get(0));
        }
        Vec3 base = new Vec3(railPos.getX() + 0.5, railPos.getY() + 0.36, railPos.getZ() + 0.5);
        double dist = mc.getPlayer().getEyePosition().distanceTo(base);
        return base.add(0.0, Math.min(0.28, dist * 0.035), 0.0);
    }

    @Nullable
    private BlockPos findPlacementRailPos(MinecraftWrapper mc) {
        var player = mc.getPlayer();
        if (player == null || mc.getLevel() == null) return null;

        if (!autoTarget) {
            HitResult hit = mc.getRaw().hitResult;
            if (hit instanceof BlockHitResult bhr && bhr.getType() == HitResult.Type.BLOCK) {
                BlockPos bp = bhr.getBlockPos();
                BlockState state = mc.getLevel().getBlockState(bp);
                BlockPos railPos = (state.getBlock() instanceof BaseRailBlock) ? bp : bp.above();
                if (isValidRailPos(mc, railPos) && !player.getBoundingBox().inflate(0.05).intersects(new AABB(railPos))) {
                    return railPos;
                }
            }
            return null;
        }

        Player target = findNearestTarget(mc);
        if (target == null) return null;

        BlockPos targetFeet = target.blockPosition();
        BlockPos best = null;
        double bestScore = Double.MAX_VALUE;
        Vec3 targetPos = target.position();
        Vec3 selfPos = player.position();
        Vec3 eye = player.getEyePosition();
        AABB targetBox = target.getBoundingBox().inflate(0.06);
        AABB selfBox = player.getBoundingBox().inflate(0.06);

        // Search adjacent blocks around the target (-2..+2 XZ, -1..+1 Y), NEVER inside the target or self
        for (int dy = -1; dy <= 1; dy++) {
            for (int dx = -2; dx <= 2; dx++) {
                for (int dz = -2; dz <= 2; dz++) {
                    BlockPos candidate = targetFeet.offset(dx, dy, dz);
                    AABB cellBox = new AABB(candidate);
                    if (targetBox.intersects(cellBox) || selfBox.intersects(cellBox)) continue;
                    if (!isValidRailPos(mc, candidate)) continue;

                    Vec3 center = PhysicUtility.centerOf(candidate);
                    double selfDist = selfPos.distanceTo(center);
                    if (selfDist < minSelfDist) continue;
                    double targetDist = targetPos.distanceTo(center);
                    if (targetDist > 2.65) continue;

                    Vec3 cartAim = new Vec3(candidate.getX() + 0.5, candidate.getY() + 0.38, candidate.getZ() + 0.5);
                    if (target.getBoundingBox().clip(eye, cartAim).isPresent()) continue;
                    if (!hasClearShot(mc, eye, cartAim, candidate)) continue;

                    double railBonus = (mc.getLevel().getBlockState(candidate).getBlock() instanceof BaseRailBlock) ? 0.35 : 0.0;
                    double score = targetDist * 1.4 + selfDist * 0.25 - railBonus;
                    if (score < bestScore) {
                        bestScore = score;
                        best = candidate;
                    }
                }
            }
        }
        return best;
    }

    private boolean hasClearShot(MinecraftWrapper mc, Vec3 eye, Vec3 aim, BlockPos railPos) {
        BlockHitResult clip = mc.getLevel().clip(
            new ClipContext(eye, aim, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, mc.getPlayer())
        );
        if (clip.getType() == HitResult.Type.MISS) return true;
        BlockPos hitPos = clip.getBlockPos();
        return hitPos.equals(railPos) || hitPos.equals(railPos.below());
    }

    @Nullable
    private Player findNearestTarget(MinecraftWrapper mc) {
        var self = mc.getPlayer();
        Player best = null;
        double bestDist = targetRange;
        for (Player p : mc.getLevel().players()) {
            if (p == self || !p.isAlive() || p.isRemoved() || p.isSpectator() || p.isCreative()) continue;
            if (FriendManager.INSTANCE.isFriend(p.getName().getString())) continue;
            double d = self.distanceTo(p);
            if (d <= bestDist) {
                bestDist = d;
                best = p;
            }
        }
        return best;
    }

    private boolean isValidRailPos(MinecraftWrapper mc, BlockPos railPos) {
        Vec3 eye = mc.getPlayer().getEyePosition();
        if (eye.distanceTo(PhysicUtility.centerOf(railPos)) > range) return false;
        BlockPos supportPos = railPos.below();
        BlockState supportState = mc.getLevel().getBlockState(supportPos);
        if (!supportState.isFaceSturdy(mc.getLevel(), supportPos, Direction.UP)) return false;
        BlockState railState = mc.getLevel().getBlockState(railPos);
        if (railState.getBlock() instanceof BaseRailBlock) return true;
        return (railState.isAir() || railState.canBeReplaced()) && railState.getFluidState().isEmpty();
    }

    private boolean hasAllRequirements(MinecraftWrapper mc) {
        return findRailSlot(mc) != -1
            && findItemSlot(mc, Items.TNT_MINECART) != -1
            && findFlameBowSlot(mc) != -1
            && hasArrow(mc);
    }

    @Nullable
    private String getMissingRequirement(MinecraftWrapper mc) {
        if (findRailSlot(mc) == -1) return "Rails";
        if (findItemSlot(mc, Items.TNT_MINECART) == -1) return "TNT Minecart";
        if (findFlameBowSlot(mc) == -1) return "Bow with Flame enchantment";
        if (!hasArrow(mc)) return "Arrows";
        return null;
    }

    private int findRailSlot(MinecraftWrapper mc) {
        int slot = findItemSlot(mc, Items.RAIL);
        if (slot != -1) return slot;
        slot = findItemSlot(mc, Items.POWERED_RAIL);
        if (slot != -1) return slot;
        slot = findItemSlot(mc, Items.DETECTOR_RAIL);
        if (slot != -1) return slot;
        return findItemSlot(mc, Items.ACTIVATOR_RAIL);
    }

    private int findFlameBowSlot(MinecraftWrapper mc) {
        for (int i = 0; i < 9; i++) {
            ItemStack stack = InventoryUtility.getItem(mc.getPlayer(), i);
            if (isFlameBow(stack)) return i;
        }
        for (int i = 9; i < 36; i++) {
            ItemStack stack = InventoryUtility.getItem(mc.getPlayer(), i);
            if (isFlameBow(stack)) {
                int freeSlot = findEmptySlot(mc);
                if (freeSlot != -1) {
                    mc.getGameMode().handleInventoryMouseClick(
                        mc.getPlayer().containerMenu.containerId,
                        i,
                        freeSlot,
                        InventoryUtility.SWAP,
                        mc.getPlayer()
                    );
                    return freeSlot;
                }
            }
        }
        return -1;
    }

    private boolean isFlameBow(ItemStack stack) {
        if (stack == null || stack.isEmpty() || !stack.is(Items.BOW)) return false;
        ItemEnchantments enchants = stack.getOrDefault(DataComponents.ENCHANTMENTS, ItemEnchantments.EMPTY);
        for (Holder<Enchantment> holder : enchants.keySet()) {
            if (holder.is(Enchantments.FLAME) && enchants.getLevel(holder) > 0) {
                return true;
            }
        }
        return false;
    }

    private boolean hasArrow(MinecraftWrapper mc) {
        var player = mc.getPlayer();
        if (player == null) return false;
        if (player.getAbilities().instabuild) return true;
        ItemStack offhand = player.getOffhandItem();
        if (isArrowItem(offhand)) return true;
        for (int i = 0; i < 36; i++) {
            if (isArrowItem(InventoryUtility.getItem(player, i))) return true;
        }
        return false;
    }

    private boolean isArrowItem(ItemStack stack) {
        if (stack == null || stack.isEmpty()) return false;
        return stack.is(Items.ARROW) || stack.is(Items.SPECTRAL_ARROW) || stack.is(Items.TIPPED_ARROW);
    }

    private int findItemSlot(MinecraftWrapper mc, Item item) {
        for (int i = 0; i < 9; i++) {
            ItemStack stack = InventoryUtility.getItem(mc.getPlayer(), i);
            if (stack.is(item)) return i;
        }
        for (int i = 9; i < 36; i++) {
            ItemStack stack = InventoryUtility.getItem(mc.getPlayer(), i);
            if (stack.is(item)) {
                int freeSlot = findEmptySlot(mc);
                if (freeSlot != -1) {
                    mc.getGameMode().handleInventoryMouseClick(
                        mc.getPlayer().containerMenu.containerId,
                        i,
                        freeSlot,
                        InventoryUtility.SWAP,
                        mc.getPlayer()
                    );
                    return freeSlot;
                }
            }
        }
        return -1;
    }

    private int findEmptySlot(MinecraftWrapper mc) {
        for (int i = 0; i < 9; i++) {
            if (InventoryUtility.getItem(mc.getPlayer(), i).isEmpty()) return i;
        }
        return -1;
    }

    private float[] faceAndSync(MinecraftWrapper mc, Vec3 target) {
        float[] targetAngles = RotationUtility.anglesTo(mc.getPlayer().getEyePosition(), target);
        float finalYaw;
        float finalPitch;

        if ("NCP".equals(bypass)) {
            float currentYaw = mc.getPlayer().getYRot();
            float currentPitch = mc.getPlayer().getXRot();
            if (!silentRotation.initialized) silentRotation.init(currentYaw, currentPitch);
            float maxSpeed = (float) rotateSpeed;
            float[] limited = AimUtility.limitAngles(silentRotation.lastYaw, targetAngles[0], silentRotation.lastPitch, targetAngles[1], maxSpeed);
            finalYaw = RotationUtility.fixAngle(limited[0]);
            finalPitch = RotationUtility.fixAngle(limited[1]);
            silentRotation.set(finalYaw, finalPitch);
            silentRotation.lastYaw = finalYaw;
            silentRotation.lastPitch = finalPitch;
        } else if ("Legit".equals(bypass)) {
            float currentYaw = mc.getPlayer().getYRot();
            float currentPitch = mc.getPlayer().getXRot();
            float maxSpeed = (float) rotateSpeed;
            float[] limited = AimUtility.limitAngles(currentYaw, targetAngles[0], currentPitch, targetAngles[1], maxSpeed);
            float yawRand = (float) ((Math.random() - 0.5) * 1.2);
            float pitchRand = (float) ((Math.random() - 0.5) * 0.6);
            finalYaw = RotationUtility.fixAngle(limited[0] + yawRand);
            finalPitch = RotationUtility.fixAngle(limited[1] + pitchRand);
            mc.getPlayer().setYRot(finalYaw);
            mc.getPlayer().setXRot(finalPitch);
        } else {
            finalYaw = RotationUtility.fixAngle(targetAngles[0]);
            finalPitch = RotationUtility.fixAngle(targetAngles[1]);
            mc.getPlayer().setYRot(finalYaw);
            mc.getPlayer().setXRot(finalPitch);
        }
        NetworkUtility.sendRot(finalYaw, finalPitch, mc.getPlayer().onGround(), mc.getPlayer().horizontalCollision);
        return new float[]{ finalYaw, finalPitch };
    }

    private void selectSlot(int slot, MinecraftWrapper mc) {
        if ("Silent".equals(swapMode)) {
            InventoryUtility.silentSelectSlot(mc.getPlayer(), slot);
        } else {
            InventoryUtility.selectSlot(mc.getPlayer(), slot);
        }
        NetworkUtility.sendSetCarriedItem(slot);
    }

    private void useItemOn(MinecraftWrapper mc, BlockPos pos, Direction face, Vec3 hitPos) {
        if (mc.getGameMode() == null) return;
        mc.getGameMode().useItemOn(mc.getPlayer(), InteractionHand.MAIN_HAND,
            new BlockHitResult(hitPos, face, pos, false));
        SwingUtility.swing(mc.getPlayer(), InteractionHand.MAIN_HAND);
    }
}
