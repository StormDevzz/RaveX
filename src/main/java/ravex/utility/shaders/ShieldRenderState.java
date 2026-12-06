package ravex.utility.shaders;

// true while a shield special model is being submitted, so its model parts can
// be cloned to a translucent type outside the normal hand render pass
public final class ShieldRenderState {

    private static boolean active;

    private ShieldRenderState() {}

    public static void setActive(boolean value) {
        active = value;
    }

    public static boolean isActive() {
        return active;
    }
}