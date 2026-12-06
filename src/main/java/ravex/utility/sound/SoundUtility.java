package ravex.utility.sound;

import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import ravex.mcwrapper.MinecraftWrapper;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import ravex.modules.Modules;

public class SoundUtility {

    private static final Identifier ENABLE_ID         = id("enable");
    private static final Identifier DISABLE_ID        = id("disable");
    private static final Identifier SETTINGS_OPEN_ID  = id("settings_open");
    private static final Identifier SETTINGS_CLOSE_ID = id("settings_close");
    private static final Identifier GUI_OPEN_ID       = id("gui_open");
    private static final Identifier GUI_CLOSE_ID      = id("gui_close");
    private static final Identifier FAILURE_ID        = id("failure");
    private static final Identifier HOVER_ID          = id("hover");
    private static final Identifier SCROLL_ID         = id("scroll");
    private static final Identifier TOGGLE_ID          = id("toggle");
    private static final Identifier SLIDE_ID           = id("slide");
    private static final Identifier DONE_ID            = id("done");
    private static final Identifier ONBOARDING_DONE_ID = id("onboarding_done");
    private static final Identifier NO_SETTINGS_ID     = id("no_settings");
    private static final Identifier KILL_FIRSTBLOOD_ID = id("kill_firstblood");
    private static final Identifier KILL_DOUBLEKILL_ID = id("kill_doublekill");
    private static final Identifier KILL_TRIPLEKILL_ID = id("kill_triplekill");
    private static final Identifier KILL_ULTRAKILL_ID  = id("kill_ultrakill");
    private static final Identifier KILL_MONSTERKILL_ID= id("kill_monsterkill");
    private static final Identifier KILL_RAMPAGE_ID    = id("kill_rampage");
    private static final Identifier KILL_GODLIKE_ID    = id("kill_godlike");
    private static final Identifier KILL_HEADSHOT_ID   = id("kill_headshot");

    public static SoundEvent ENABLE;
    public static SoundEvent DISABLE;
    public static SoundEvent SETTINGS_OPEN;
    public static SoundEvent SETTINGS_CLOSE;
    public static SoundEvent GUI_OPEN;
    public static SoundEvent GUI_CLOSE;
    public static SoundEvent FAILURE;
    public static SoundEvent HOVER;
    public static SoundEvent SCROLL;
    public static SoundEvent TOGGLE;
    public static SoundEvent SLIDE;
    public static SoundEvent DONE;
    public static SoundEvent ONBOARDING_DONE;
    public static SoundEvent NO_SETTINGS;
    public static SoundEvent KILL_FIRSTBLOOD;
    public static SoundEvent KILL_DOUBLEKILL;
    public static SoundEvent KILL_TRIPLEKILL;
    public static SoundEvent KILL_ULTRAKILL;
    public static SoundEvent KILL_MONSTERKILL;
    public static SoundEvent KILL_RAMPAGE;
    public static SoundEvent KILL_GODLIKE;
    public static SoundEvent KILL_HEADSHOT;

    private static Identifier id(String name) {
        return Identifier.fromNamespaceAndPath("ravex", name);
    }


    public static void register() {
        if (ENABLE != null) return;

        ENABLE        = Registry.register(BuiltInRegistries.SOUND_EVENT, ENABLE_ID,        SoundEvent.createVariableRangeEvent(ENABLE_ID));
        DISABLE       = Registry.register(BuiltInRegistries.SOUND_EVENT, DISABLE_ID,       SoundEvent.createVariableRangeEvent(DISABLE_ID));
        SETTINGS_OPEN = Registry.register(BuiltInRegistries.SOUND_EVENT, SETTINGS_OPEN_ID, SoundEvent.createVariableRangeEvent(SETTINGS_OPEN_ID));
        SETTINGS_CLOSE= Registry.register(BuiltInRegistries.SOUND_EVENT, SETTINGS_CLOSE_ID,SoundEvent.createVariableRangeEvent(SETTINGS_CLOSE_ID));
        GUI_OPEN      = Registry.register(BuiltInRegistries.SOUND_EVENT, GUI_OPEN_ID,      SoundEvent.createVariableRangeEvent(GUI_OPEN_ID));
        GUI_CLOSE     = Registry.register(BuiltInRegistries.SOUND_EVENT, GUI_CLOSE_ID,     SoundEvent.createVariableRangeEvent(GUI_CLOSE_ID));
        FAILURE       = Registry.register(BuiltInRegistries.SOUND_EVENT, FAILURE_ID,       SoundEvent.createVariableRangeEvent(FAILURE_ID));
        HOVER         = Registry.register(BuiltInRegistries.SOUND_EVENT, HOVER_ID,         SoundEvent.createVariableRangeEvent(HOVER_ID));
        SCROLL        = Registry.register(BuiltInRegistries.SOUND_EVENT, SCROLL_ID,        SoundEvent.createVariableRangeEvent(SCROLL_ID));
        TOGGLE        = Registry.register(BuiltInRegistries.SOUND_EVENT, TOGGLE_ID,        SoundEvent.createVariableRangeEvent(TOGGLE_ID));
        SLIDE         = Registry.register(BuiltInRegistries.SOUND_EVENT, SLIDE_ID,         SoundEvent.createVariableRangeEvent(SLIDE_ID));
        DONE          = Registry.register(BuiltInRegistries.SOUND_EVENT, DONE_ID,          SoundEvent.createVariableRangeEvent(DONE_ID));
        ONBOARDING_DONE = Registry.register(BuiltInRegistries.SOUND_EVENT, ONBOARDING_DONE_ID, SoundEvent.createVariableRangeEvent(ONBOARDING_DONE_ID));
        NO_SETTINGS   = Registry.register(BuiltInRegistries.SOUND_EVENT, NO_SETTINGS_ID,     SoundEvent.createVariableRangeEvent(NO_SETTINGS_ID));
        KILL_FIRSTBLOOD = Registry.register(BuiltInRegistries.SOUND_EVENT, KILL_FIRSTBLOOD_ID, SoundEvent.createVariableRangeEvent(KILL_FIRSTBLOOD_ID));
        KILL_DOUBLEKILL = Registry.register(BuiltInRegistries.SOUND_EVENT, KILL_DOUBLEKILL_ID, SoundEvent.createVariableRangeEvent(KILL_DOUBLEKILL_ID));
        KILL_TRIPLEKILL = Registry.register(BuiltInRegistries.SOUND_EVENT, KILL_TRIPLEKILL_ID, SoundEvent.createVariableRangeEvent(KILL_TRIPLEKILL_ID));
        KILL_ULTRAKILL  = Registry.register(BuiltInRegistries.SOUND_EVENT, KILL_ULTRAKILL_ID,  SoundEvent.createVariableRangeEvent(KILL_ULTRAKILL_ID));
        KILL_MONSTERKILL= Registry.register(BuiltInRegistries.SOUND_EVENT, KILL_MONSTERKILL_ID,SoundEvent.createVariableRangeEvent(KILL_MONSTERKILL_ID));
        KILL_RAMPAGE    = Registry.register(BuiltInRegistries.SOUND_EVENT, KILL_RAMPAGE_ID,    SoundEvent.createVariableRangeEvent(KILL_RAMPAGE_ID));
        KILL_GODLIKE    = Registry.register(BuiltInRegistries.SOUND_EVENT, KILL_GODLIKE_ID,    SoundEvent.createVariableRangeEvent(KILL_GODLIKE_ID));
        KILL_HEADSHOT   = Registry.register(BuiltInRegistries.SOUND_EVENT, KILL_HEADSHOT_ID,   SoundEvent.createVariableRangeEvent(KILL_HEADSHOT_ID));
    }

    public static void playKillSound(SoundEvent soundEvent, float volume) {
        if (soundEvent == null || volume <= 0.0f) return;
        MinecraftWrapper mc = MinecraftWrapper.getWrapper();
        if (mc == null || mc.getRaw() == null) return;
        float clampedVol = Math.max(0.05f, Math.min(2.0f, volume));
        Runnable task = () -> {
            try {
                if (mc.getRaw().getSoundManager() != null) {
                    mc.getRaw().getSoundManager().play(SimpleSoundInstance.forUI(soundEvent, 1.0f, clampedVol));
                }
            } catch (Throwable ignored) {}
        };
        if (mc.isOnSameThread()) {
            task.run();
        } else {
            mc.execute(task);
        }
    }





    public static void playEnable()        { play(ENABLE,         1.0f); }
    public static void playDisable()       { play(DISABLE,        1.0f); }
    public static void playSettingsOpen()  { play(SETTINGS_OPEN,  0.8f); }
    public static void playSettingsClose() { play(SETTINGS_CLOSE, 0.8f); }
    public static void playGuiOpen()       { play(GUI_OPEN,       1.0f); }
    public static void playGuiClose()      { play(GUI_CLOSE,      1.0f); }
    public static void playFailure()       { play(FAILURE,        1.0f); }
    public static void playHover()         { play(HOVER,          0.5f); }
    public static void playScroll()        { play(SCROLL,         0.5f); }
    public static void playToggle()        { play(TOGGLE,         0.6f); }
    public static void playSlide()         { play(SLIDE,          0.4f); }
    public static void playDone(float volume) { play(DONE, volume); }
    public static void playOnboardingDone(float volume) { play(ONBOARDING_DONE, volume); }
    public static void playNoSettings()    { play(NO_SETTINGS,    0.8f); }


    private static void play(SoundEvent soundEvent, float volume) {
        if (soundEvent == null) {
            ravex.RaveX.LOGGER.warn("[Sound] Skipped: SoundEvent is null (not registered yet?)");
            return;
        }

        if (!Modules.enabled(ravex.modules.client.Sounds.class)) {
            return;
        }


        ravex.modules.client.Sounds sounds = Modules.get(ravex.modules.client.Sounds.class);
        float multiplier = (sounds != null) ? (float) sounds.volume : 1.0f;
        float finalVolume = volume * multiplier;
        if (finalVolume <= 0.0f) return;


        MinecraftWrapper mc = MinecraftWrapper.getWrapper();
        if (mc == null) return;


        try {
            if (mc.getOptions() != null) {
                var masterOpt = mc.getOptions().getSoundSourceOptionInstance(net.minecraft.sounds.SoundSource.MASTER);
                if (masterOpt != null && masterOpt.get() <= 0.0) {
                    masterOpt.set(1.0);
                    ravex.RaveX.LOGGER.info("[Sound] Master Volume was 0.0, auto-set to 1.0 to enable client sounds.");
                    mc.getOptions().save();
                }
            }
        } catch (Exception e) {
            ravex.RaveX.LOGGER.warn("[Sound] Failed to check/set Master Volume: " + e.getMessage());
        }

        final float fv = finalVolume;
        final SoundEvent se = soundEvent;

        if (mc.isOnSameThread()) {

            dispatchSound(mc, se, fv);
        } else {

            mc.execute(() -> dispatchSound(mc, se, fv));
        }
    }

    private static void dispatchSound(MinecraftWrapper mc, SoundEvent soundEvent, float volume) {
        try {
            if (mc.getRaw().getSoundManager() == null) return;
            if (mc.getPlayer() != null) {
                mc.getPlayer().playSound(soundEvent, volume, 1.0f);
            } else {
                mc.getRaw().getSoundManager().play(SimpleSoundInstance.forUI(soundEvent, 1.0f, volume));
            }
        } catch (Exception e) {
            ravex.RaveX.LOGGER.warn("[Sound] Playback error: " + e.getMessage());
        }
    }
}
