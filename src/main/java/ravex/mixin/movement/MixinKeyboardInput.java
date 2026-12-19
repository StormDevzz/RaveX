package ravex.mixin.movement;

import net.minecraft.client.player.ClientInput;
import net.minecraft.client.player.KeyboardInput;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Input;
import net.minecraft.world.phys.Vec2;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import ravex.mcwrapper.MinecraftWrapper;
import ravex.modules.world.Scaffold;

@Mixin(KeyboardInput.class)
public abstract class MixinKeyboardInput extends ClientInput {

    @Inject(method = "tick", at = @At("TAIL"))
    private void onTickTail(CallbackInfo ci) {
        if (!Scaffold.shouldCorrectMovement()) return;
        var player = MinecraftWrapper.getWrapper().getPlayer();
        if (player == null) return;

        Input orig = this.keyPresses;
        float rawForward = (orig.forward() ? 1.0f : 0.0f) - (orig.backward() ? 1.0f : 0.0f);
        float rawStrafe = (orig.left() ? 1.0f : 0.0f) - (orig.right() ? 1.0f : 0.0f);
        if (rawForward == 0.0f && rawStrafe == 0.0f) return;

        float diffRad = (float) Math.toRadians(player.getYRot() - Scaffold.silentRotation.yaw);
        float sin = Mth.sin(diffRad);
        float cos = Mth.cos(diffRad);

        float newStrafe = rawStrafe * cos - rawForward * sin;
        float newForward = rawForward * cos + rawStrafe * sin;

        int qStrafe = Math.abs(newStrafe) < 0.35f ? 0 : (newStrafe > 0.0f ? 1 : -1);
        int qForward = Math.abs(newForward) < 0.35f ? 0 : (newForward > 0.0f ? 1 : -1);

        boolean fwd = qForward > 0;
        boolean bwd = qForward < 0;
        boolean left = qStrafe > 0;
        boolean right = qStrafe < 0;

        this.keyPresses = new Input(fwd, bwd, left, right, orig.jump(), orig.shift(), orig.sprint() && fwd);
        this.moveVector = new Vec2((float) qStrafe, (float) qForward).normalized();
    }
}
