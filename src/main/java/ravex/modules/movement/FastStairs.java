package ravex.modules.movement;

import net.minecraft.core.BlockPos;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.block.state.BlockState;
import ravex.mcwrapper.MinecraftWrapper;
import ravex.modules.annotations.Module;
import ravex.modules.annotations.Parameter;
import ravex.utility.movement.MoveUtility;
import ravex.utility.player.PlayerUtility;

@Module(name = "FastClimb", category = "Movement")
public class FastStairs {
    @Parameter(name = "Mode", modes = {"Vanilla", "NCP", "Grim"})
    public String mode = "Vanilla";
    @Parameter(name = "Speed", min = 1.0, max = 5.0, step = 0.1)
    public double speed = 1.5;
    @Parameter(name = "Ladders")
    public boolean ladders = true;
    @Parameter(name = "Water")
    public boolean water = true;
    @Parameter(name = "Stairs")
    public boolean stairs = true;
    @Parameter(name = "OnlyMoving")
    public boolean onlyMoving = true;
    @Parameter(name = "WaterSpeed", min = 0.1, max = 2.0, step = 0.05, visible = "water")
    public double waterSpeed = 0.45;
    @Parameter(name = "StairBoost", min = 0.2, max = 1.0, step = 0.05, visible = "stairs")
    public double stairBoost = 0.42;

    public void onTick() {
        MinecraftWrapper mc = MinecraftWrapper.getWrapper();
        var player = mc.getPlayer();
        if (player == null || mc.getLevel() == null) return;

        boolean moving = mc.isForwardKeyDown() || mc.isBackKeyDown() || mc.isLeftKeyDown() || mc.isRightKeyDown();

        if (ladders && player.onClimbable()) {
            if (onlyMoving && !moving) return;
            double currentY = PlayerUtility.getDeltaMovement().y;
            if ("NCP".equals(mode)) {
                MoveUtility.setMotion(PlayerUtility.getDeltaMovement().x, 0.5, PlayerUtility.getDeltaMovement().z);
            } else if ("Grim".equals(mode)) {
                MoveUtility.setMotion(PlayerUtility.getDeltaMovement().x, 0.42, PlayerUtility.getDeltaMovement().z);
            } else if (currentY > 0.0) {
                MoveUtility.setMotion(PlayerUtility.getDeltaMovement().x,
                        currentY * speed, PlayerUtility.getDeltaMovement().z);
            }
            return;
        }

        if (water && player.isInWater() && mc.isJumpKeyDown()) {
            double y = PlayerUtility.getDeltaMovement().y;
            double target = Math.max(y, waterSpeed);
            MoveUtility.setMotion(PlayerUtility.getDeltaMovement().x, target, PlayerUtility.getDeltaMovement().z);
            return;
        }

        if (stairs && player.onGround() && player.horizontalCollision) {
            double dx = PlayerUtility.getDeltaMovement().x;
            double dz = PlayerUtility.getDeltaMovement().z;
            if (Math.abs(dx) + Math.abs(dz) < 0.001) return;
            int stepX = (int) Math.signum(dx);
            int stepZ = (int) Math.signum(dz);
            BlockPos ahead = player.blockPosition().offset(stepX, 0, stepZ);
            BlockState state = mc.getLevel().getBlockState(ahead);
            BlockState above = mc.getLevel().getBlockState(ahead.above());
            if (state.is(BlockTags.STAIRS) || state.is(BlockTags.SLABS)
                    || above.is(BlockTags.STAIRS) || above.is(BlockTags.SLABS)) {
                MoveUtility.setMotion(dx, Math.max(PlayerUtility.getDeltaMovement().y, stairBoost), dz);
            }
        }
    }
}
