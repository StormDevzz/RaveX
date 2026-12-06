package ravex.modules.combat;
import ravex.modules.annotations.Module;
import ravex.modules.annotations.Parameter;
import ravex.utility.misc.PhysicUtility;
import ravex.utility.network.NetworkUtility;
import ravex.utility.player.InventoryUtility;
import ravex.utility.player.SwingUtility;
import ravex.utility.render.animate.EasingAnimationUtility;
import ravex.utility.render.animate.SlideAnimationUtility;
import java.util.ArrayList;
import java.util.List;
import ravex.mcwrapper.MinecraftWrapper;
import ravex.modules.Modules;
import org.jetbrains.annotations.Nullable;



@Module(name = "Surround", category = "Combat")
public class Surround {
public static final List<net.minecraft.core.BlockPos> surroundBlocks = new ArrayList<>();
    public static float renderAlpha = 0.0f;
    public static double renderSize = 0.0;
    public static float renderR = 0.3f;
    public static float renderG = 0.8f;
    public static float renderB = 1.0f;
    public static net.minecraft.world.phys.Vec3 animatedCenter = null;
    public static long lastPlacedMs = 0L;
    @Parameter(name = "Mode", modes = {"Full", "AntiFace", "Extra"})
    public String mode = "Full";
    @Parameter(name = "AutoCenter")
    public boolean autoCenter = true;
    @Parameter(name = "AutoDisable")
    public boolean autoDisable = true;
    @Parameter(name = "Render")
    public boolean render = true;
    @Parameter(name = "Animate", visible = "render")
    public boolean animate = true;
    @Parameter(name = "Color", color = true, visible = "render")
    public int color = 0xFF33AAFF;
    @Parameter(name = "Delay", min = 0.0, max = 1000.0, step = 10.0)
    public double delay = 100.0;
    private static boolean nativeAvailable = false;
    static {
        try {
            ravex.utility.nativelib.NativeLoader.load();
            nativeAvailable = ravex.utility.nativelib.NativeLoader.isNativeAvailable();
        } catch (Throwable t) {
            nativeAvailable = false;
        }
    }
    private static native double[] nativeGetCenter(double px, double py, double pz, boolean autoCenter);
    private final EasingAnimationUtility fadeAnim = new EasingAnimationUtility();
    private final EasingAnimationUtility sizeAnim = new EasingAnimationUtility();
    private final SlideAnimationUtility slideAnim = new SlideAnimationUtility();
    private long lastPlaceTime = 0;
    private boolean placed = false;
    public void onEnable() {
        var mc = MinecraftWrapper.getWrapper();
        synchronized (surroundBlocks) {
            surroundBlocks.clear();
            if (mc.getPlayer() != null) {
                surroundBlocks.addAll(computeTargets(mc.getPlayer()));
            }
        }
        placed = false;
        lastPlaceTime = 0;
        fadeAnim.reset();
        sizeAnim.reset();
        slideAnim.reset();
    }
    public void onDisable() {
        synchronized (surroundBlocks) {
            surroundBlocks.clear();
        }
        animatedCenter = null;
    }
    public void onTick() {
        var mc = MinecraftWrapper.getWrapper();
        if (mc.getPlayer() == null || mc.getLevel() == null) {
            synchronized (surroundBlocks) {
                surroundBlocks.clear();
            }
            renderAlpha = fadeAnim.updateFloat(false, 0.2f);
            renderSize = sizeAnim.update(false, 0.15);
            return;
        }
        if (autoDisable && (!mc.getPlayer().onGround() || mc.getOptions().keyJump.isDown())) {
            Modules.setEnabled(Surround.class, false);
            return;
        }
        if (autoCenter) {
            double[] center;
            if (nativeAvailable) {
                try {
                    center = nativeGetCenter(mc.getPlayer().getX(), mc.getPlayer().getY(), mc.getPlayer().getZ(), true);
                } catch (Throwable t) {
                    center = new double[]{
                        Math.floor(mc.getPlayer().getX()) + 0.5,
                        mc.getPlayer().getY(),
                        Math.floor(mc.getPlayer().getZ()) + 0.5
                    };
                }
            } else {
                center = new double[]{
                    Math.floor(mc.getPlayer().getX()) + 0.5,
                    mc.getPlayer().getY(),
                    Math.floor(mc.getPlayer().getZ()) + 0.5
                };
            }
            mc.getPlayer().setPos(center[0], center[1], center[2]);
            NetworkUtility.sendMoveRelative(center[0], center[1], center[2], mc.getPlayer().onGround(), false);
        }
        List<net.minecraft.core.BlockPos> targets = computeTargets(mc.getPlayer());
        List<net.minecraft.core.BlockPos> toPlace = new ArrayList<>();
        for (net.minecraft.core.BlockPos target : targets) {
            if (isReplaceable(target)) {
                if (handleBlockingEntities(target)) {
                    continue;
                }
                if (findNeighbor(target) == null) {
                    net.minecraft.core.BlockPos below = target.below();
                    if (isReplaceable(below) && !toPlace.contains(below)) {
                        toPlace.add(below);
                    }
                }
                if (!toPlace.contains(target)) {
                    toPlace.add(target);
                }
            }
        }
        List<net.minecraft.core.BlockPos> visualBlocks = !toPlace.isEmpty() ? toPlace : targets;
        synchronized (surroundBlocks) {
            surroundBlocks.clear();
            surroundBlocks.addAll(visualBlocks);
        }
        if (render) {
            int c = color;
            renderR = ((c >> 16) & 0xFF) / 255.0f;
            renderG = ((c >> 8) & 0xFF) / 255.0f;
            renderB = (c & 0xFF) / 255.0f;
            renderAlpha = fadeAnim.updateFloat(!visualBlocks.isEmpty(), 0.2f);
            renderSize = sizeAnim.update(!visualBlocks.isEmpty(), 0.15);
            if (animate && !visualBlocks.isEmpty()) {
                double avgX = visualBlocks.stream().mapToDouble(b -> b.getX() + 0.5).average().orElse(0);
                double avgY = visualBlocks.stream().mapToDouble(b -> b.getY() + 0.5).average().orElse(0);
                double avgZ = visualBlocks.stream().mapToDouble(b -> b.getZ() + 0.5).average().orElse(0);
                animatedCenter = slideAnim.update(avgX, avgY, avgZ, 0.2);
            } else {
                animatedCenter = null;
            }
        } else {
            renderAlpha = 0.0f;
            renderSize = 0.0;
            animatedCenter = null;
        }
        int blockSlot = findBlockSlot(mc.getPlayer());
        if (blockSlot == -1) {
            return;
        }
        if (toPlace.isEmpty()) {
            if (autoDisable && placed) {
                Modules.setEnabled(Surround.class, false);
            }
            return;
        }
        long now = System.currentTimeMillis();
        long msDelay = (long) delay;
        if (now - lastPlaceTime < msDelay) return;
        lastPlaceTime = now;
        int prevSlot = InventoryUtility.getSelectedSlot(mc.getPlayer());
        InventoryUtility.selectSlot(mc.getPlayer(), blockSlot);
        for (net.minecraft.core.BlockPos target : toPlace) {
            net.minecraft.core.BlockPos neighbor = findNeighbor(target);
            if (neighbor == null) continue;
            net.minecraft.core.Direction face = null;
            for (net.minecraft.core.Direction d : net.minecraft.core.Direction.values()) {
                if (target.equals(neighbor.relative(d))) {
                    face = d;
                    break;
                }
            }
            if (face == null) face = net.minecraft.core.Direction.UP;
            net.minecraft.world.phys.Vec3 hitVec = PhysicUtility.centerOf(neighbor)
                .add(PhysicUtility.vec3(face.getStepX(), face.getStepY(), face.getStepZ()).scale(0.5));
            net.minecraft.world.phys.BlockHitResult blockHit = new net.minecraft.world.phys.BlockHitResult(hitVec, face, neighbor, false);
            mc.getGameMode().useItemOn(mc.getPlayer(), net.minecraft.world.InteractionHand.MAIN_HAND, blockHit);
            SwingUtility.swing(mc.getPlayer(), net.minecraft.world.InteractionHand.MAIN_HAND);
            placed = true;
            lastPlacedMs = now;
        }
        if (prevSlot != blockSlot) {
            InventoryUtility.selectSlot(mc.getPlayer(), prevSlot);
        }
    }
    private List<net.minecraft.core.BlockPos> computeTargets(net.minecraft.client.player.LocalPlayer player) {
        net.minecraft.core.BlockPos playerPos = player.blockPosition();
        List<net.minecraft.core.BlockPos> targets = new ArrayList<>();
        String m = mode;
        switch (m) {
            case "Full" -> {
                targets.add(playerPos.north());
                targets.add(playerPos.south());
                targets.add(playerPos.east());
                targets.add(playerPos.west());
                targets.add(playerPos.north().east());
                targets.add(playerPos.north().west());
                targets.add(playerPos.south().east());
                targets.add(playerPos.south().west());
            }
            case "AntiFace" -> {
                net.minecraft.core.Direction facing = player.getDirection();
                targets.add(playerPos.relative(facing.getClockWise()));
                targets.add(playerPos.relative(facing.getCounterClockWise()));
                targets.add(playerPos.relative(facing.getOpposite()));
                targets.add(playerPos.relative(facing.getOpposite()).relative(facing.getClockWise()));
                targets.add(playerPos.relative(facing.getOpposite()).relative(facing.getCounterClockWise()));
            }
            case "Extra" -> {
                targets.add(playerPos.north());
                targets.add(playerPos.south());
                targets.add(playerPos.east());
                targets.add(playerPos.west());
                targets.add(playerPos.north().east());
                targets.add(playerPos.north().west());
                targets.add(playerPos.south().east());
                targets.add(playerPos.south().west());
                targets.add(playerPos.above());
            }
        }
        return targets;
    }
    private boolean isReplaceable(net.minecraft.core.BlockPos pos) {
        var mc = MinecraftWrapper.getWrapper();
        if (mc.getLevel() == null) return false;
        net.minecraft.world.level.block.state.BlockState state = mc.getLevel().getBlockState(pos);
        return state.isAir() || state.canBeReplaced();
    }
    private boolean handleBlockingEntities(net.minecraft.core.BlockPos pos) {
        var mc = MinecraftWrapper.getWrapper();
        if (mc.getLevel() == null || mc.getPlayer() == null) return false;
        net.minecraft.world.phys.AABB aabb = new net.minecraft.world.phys.AABB(pos);
        List<net.minecraft.world.entity.Entity> entities = mc.getLevel().getEntitiesOfClass(
            net.minecraft.world.entity.Entity.class,
            aabb,
            entity -> entity instanceof net.minecraft.world.entity.boss.enderdragon.EndCrystal
        );
        if (!entities.isEmpty()) {
            for (net.minecraft.world.entity.Entity crystal : entities) {
                if (mc.getGameMode() != null) {
                    mc.getGameMode().attack(mc.getPlayer(), crystal);
                    SwingUtility.swing(mc.getPlayer(), net.minecraft.world.InteractionHand.MAIN_HAND);
                }
            }
            return true;
        }
        return false;
    }
    @Nullable
    private net.minecraft.core.BlockPos findNeighbor(net.minecraft.core.BlockPos pos) {
        var mc = MinecraftWrapper.getWrapper();
        if (mc.getLevel() == null) return null;
        for (net.minecraft.core.Direction face : net.minecraft.core.Direction.values()) {
            net.minecraft.core.BlockPos side = pos.relative(face);
            if (!isReplaceable(side)) {
                return side;
            }
        }
        return pos.below();
    }
    private int findBlockSlot(net.minecraft.client.player.LocalPlayer player) {
        for (int i = 0; i < 9; i++) {
            var stack = InventoryUtility.getItem(player, i);
            if (InventoryUtility.isBlockItem(stack)) return i;
        }
        return -1;
    }




}