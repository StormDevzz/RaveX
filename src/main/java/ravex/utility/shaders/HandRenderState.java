package ravex.utility.shaders;

import net.minecraft.world.InteractionHand;

// shared hand state for mixins, mixin classes may only contain private methods
public final class HandRenderState {

    private static InteractionHand current;

    private HandRenderState() {}

    public static void set(InteractionHand hand) {
        current = hand;
    }

    public static InteractionHand get() {
        return current;
    }
}