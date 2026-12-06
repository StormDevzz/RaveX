package ravex.modules.render;
import ravex.modules.annotations.Module;
import ravex.modules.annotations.Parameter;
import ravex.utility.nativelib.NativeLibraryUtility;
import ravex.utility.shaders.ShaderFx;

@Module(name = "Shaders", category = "Render")
public class Shaders {
    // effect engine dll, NativeLibraryUtility loads it from the resources on enable
    private static final NativeLibraryUtility NATIVE = NativeLibraryUtility.of("ravex_shaderfx");

    public static final ThreadLocal<Boolean> RENDERING_PLAYER = ThreadLocal.withInitial(() -> false);
    public static final ThreadLocal<Boolean> RENDERING_HAND = ThreadLocal.withInitial(() -> false);
    public static final ThreadLocal<Boolean> RENDERING_BARE_HAND = ThreadLocal.withInitial(() -> false);
    @Parameter(name = "Players", visible = "effectMode!=Glass")
    public boolean players = true;
    @Parameter(name = "Items")
    public boolean items = true;
    @Parameter(name = "Hand")
    public boolean hand = true;
    @Parameter(name = "Color", color = true, visible = "effectMode!=Glass")
    public int fillColor = 0xFF40A9F8;
    @Parameter(name = "Effect", modes = {"Static", "FireAura", "EnergyGlow", "Chroma", "Glass"})
    public String effectMode = "FireAura";

    private static final long START_NANOS = System.nanoTime();

    // one clock for every effect call in a frame, both hands always match.
    // quantised to 10 ms so the two hands cannot drift apart between draw calls.
    public static float tickTime() {
        long elapsed = System.nanoTime() - START_NANOS;
        long step = 10_000_000L;
        return (elapsed / step) * step / 1_000_000_000.0f;
    }

    public int appliedAlpha() {
        int a = (fillColor >>> 24) & 0xFF;
        if (a < 0) a = 0;
        if (a > 255) a = 255;
        return a;
    }

    // colour the render paths use; the picker stays in charge in every mode.
    public int appliedColor() {
        return fillColor;
    }

    public boolean isGlassMode() {
        return "Glass".equals(effectMode);
    }

    // native effect id, the whole formula lives in the dll
    public int fx() {
        return ShaderFx.idOf(effectMode);
    }

    // native effect engine availability, the render paths ask this before shading
    public static boolean nativeReady() {
        return NATIVE.isLoaded();
    }

    public void onEnable() {
        // native engine only
        NATIVE.load();
        // unknown old mode falls back to Static
        if (ShaderFx.idOf(effectMode) == ShaderFx.STATIC && !"Static".equals(effectMode) && !"Glass".equals(effectMode)) {
            effectMode = "Static";
        }
        System.out.println("[RaveX-Shaders] Enabled. Native: " + NATIVE.isLoaded());
    }
}
