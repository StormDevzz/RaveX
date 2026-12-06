package ravex;
import ravex.utility.misc.ScreenUtility;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.loader.api.entrypoint.PreLaunchEntrypoint;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import ravex.di.ServiceLocator;
import ravex.event.EventBusHolder;
import ravex.event.Subscribe;
import ravex.event.client.TickEvent;
import ravex.event.combat.ModuleToggleEvent;
import ravex.gui.clickgui.ClickGUI;
import ravex.manager.*;
import ravex.modules.Module;
import ravex.manager.ModuleManager;
import ravex.nativelayer.NativeLayer;
import ravex.nativelayer.NativeLayerImpl;
import ravex.utility.render.TextureLoaderUtility;
import ravex.utility.sound.SoundEventDispatcherUtility;
import ravex.mcwrapper.MinecraftWrapper;
import ravex.utility.nativelib.NativeLibraryUtility;

public class RaveX implements ModInitializer, ClientModInitializer, PreLaunchEntrypoint {
    public static final String MOD_ID = "ravex";
    public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

    public static final String version = FabricLoader.getInstance()
        .getModContainer(MOD_ID)
        .orElseThrow()
        .getMetadata()
        .getVersion()
        .getFriendlyString();

    private static boolean clickGuiWasDown = false;
    private static boolean onboardingTried = false;
    private static boolean guiScaleForced = false;
    private static boolean historyWarm = false;
    private static boolean updateToastShown = false;
    private static boolean configApplied = false;
    private static Process loaderProcess = null;
    private static boolean loaderProcessClosed = false;

    public static void markClickGuiKeyHandled() {
        clickGuiWasDown = true;
    }

    public static void closeLoaderProcess() {
        if (loaderProcess != null) {
            try {
                LOGGER.info("[RaveX] Game fully loaded! Closing loader process...");
                loaderProcess.destroy();
                loaderProcess = null;
            } catch (Exception e) {
                LOGGER.error("Failed to destroy loader process", e);
            }
        }
    }

    public static void createReadySignal() {
        try {
            java.io.File signal = new java.io.File(System.getProperty("java.io.tmpdir"), ".ravex_ready");
            signal.createNewFile();
        } catch (Exception e) {
            LOGGER.error("Failed to create ready signal file", e);
        }
    }

    public static String getModJarPath() {
        try {
            var container = FabricLoader.getInstance().getModContainer("ravex");
            if (container.isPresent()) {
                java.util.List<java.nio.file.Path> paths = container.get().getOrigin().getPaths();
                if (!paths.isEmpty()) {
                    java.io.File file = paths.get(0).toFile();
                    if (file.exists() && file.isFile() && file.getName().endsWith(".jar")) {
                        return file.getAbsolutePath();
                    }
                }
            }
        } catch (Exception ignored) {}

        try {
            java.io.File file = new java.io.File(
                ravex.loader.RaveXLoader.class.getProtectionDomain()
                    .getCodeSource().getLocation().toURI()
            );
            if (file.exists() && file.isFile() && file.getName().endsWith(".jar")) {
                return file.getAbsolutePath();
            }
        } catch (Exception ignored) {}

        try {
            java.io.File modsDir = new java.io.File(
                FabricLoader.getInstance().getGameDir().toFile(), "mods"
            );
            if (modsDir.exists() && modsDir.isDirectory()) {
                java.io.File[] files = modsDir.listFiles();
                if (files != null) {
                    for (java.io.File f : files) {
                        if (f.isFile() && f.getName().toLowerCase().contains("ravex") && f.getName().endsWith(".jar")) {
                            return f.getAbsolutePath();
                        }
                    }
                }
            }
        } catch (Exception ignored) {}

        return "";
    }

    public static void setLoaderProcess(Process p) {
        loaderProcess = p;
    }

    @Override
    public void onInitialize() {}

    @Override
    public void onPreLaunch() {
        try {
            java.io.File signal = new java.io.File(System.getProperty("java.io.tmpdir"), ".ravex_ready");
            if (signal.exists()) signal.delete();
        } catch (Exception ignored) {}

        if (!"true".equals(System.getenv("RAVEX_LOADER_ACTIVE"))) {
            try {
                String jarPath = getModJarPath();
                if (jarPath != null && !jarPath.isEmpty()) {
                    String javaExe = System.getProperty("java.home") + "/bin/java";
                    java.io.File exeFile = new java.io.File(javaExe);
                    if (!exeFile.exists()) javaExe = "java";

                    java.io.File tempDir = new java.io.File(System.getProperty("java.io.tmpdir"), "ravex_loader_libs");
                    tempDir.mkdirs();
                    java.util.List<String> cpEntries = new java.util.ArrayList<>();
                    cpEntries.add(jarPath);
                    try (java.util.jar.JarFile jf = new java.util.jar.JarFile(jarPath)) {
                        java.util.Enumeration<java.util.jar.JarEntry> entries = jf.entries();
                        while (entries.hasMoreElements()) {
                            java.util.jar.JarEntry entry = entries.nextElement();
                            if (entry.getName().startsWith("META-INF/jars/") && entry.getName().endsWith(".jar")) {
                                java.io.File out = new java.io.File(tempDir, new java.io.File(entry.getName()).getName());
                                if (!out.exists() || out.length() != entry.getSize()) {
                                    try (java.io.InputStream is = jf.getInputStream(entry);
                                         java.io.FileOutputStream fos = new java.io.FileOutputStream(out)) {
                                        byte[] buf = new byte[8192];
                                        int n;
                                        while ((n = is.read(buf)) > 0) fos.write(buf, 0, n);
                                    }
                                }
                                cpEntries.add(out.getAbsolutePath());
                            }
                        }
                    } catch (Exception ignored) {}

                    java.util.List<String> cmd = new java.util.ArrayList<>();
                    cmd.add(javaExe);
                    cmd.add("-Djava.awt.headless=false");
                    cmd.add("-cp");
                    cmd.add(String.join(java.io.File.pathSeparator, cpEntries));
                    cmd.add("ravex.loader.RaveXLoader");
                    cmd.add("--integrated-gui");

                    ProcessBuilder pb = new ProcessBuilder(cmd);
                    pb.redirectErrorStream(true);
                    Process p = pb.start();
                    setLoaderProcess(p);

                    new Thread(() -> {
                        try (java.io.BufferedReader r = new java.io.BufferedReader(
                                new java.io.InputStreamReader(p.getInputStream(), java.nio.charset.StandardCharsets.UTF_8))) {
                            String line;
                            while ((line = r.readLine()) != null) {
                                LOGGER.info("[RaveX-Loader] " + line);
                            }
                        } catch (Exception ignored) {}
                    }).start();
                }
            } catch (Exception ignored) {}
        }
    }

    private static final boolean[] keysState = new boolean[512];
    private static boolean texturesPreloaded = false;

    public static void suppressKey(int key) {
        if (key > 0 && key < keysState.length) {
            keysState[key] = true;
        }
    }

    @Override
    public void onInitializeClient() {
        try {
            org.apache.logging.log4j.core.config.Configurator.setLevel("net.minecraft.class_1059", org.apache.logging.log4j.Level.WARN);
            org.apache.logging.log4j.core.config.Configurator.setLevel("net.minecraft.class_310", org.apache.logging.log4j.Level.WARN);
            org.apache.logging.log4j.core.config.Configurator.setLevel("net.minecraft.class_1140", org.apache.logging.log4j.Level.WARN);
            org.apache.logging.log4j.core.config.Configurator.setLevel("net.minecraft.class_3304", org.apache.logging.log4j.Level.WARN);
            org.apache.logging.log4j.core.config.Configurator.setLevel("net.minecraft.class_391", org.apache.logging.log4j.Level.WARN);
        } catch (Throwable ignored) {}
        String osName = ravex.loader.RaveXLoader.getDetailedOSName();
        LOGGER.info("RaveX v{} on {}", version, osName);

        registerServices();

        NativeLayer nativeLayer = ServiceLocator.resolve(NativeLayer.class);
        nativeLayer.load();
        nativeLayer.checkNatives();
        NativeLibraryUtility.enableLoading();

        ModuleManager moduleManager = ServiceLocator.resolve(ModuleManager.class);
        moduleManager.init();
        LOGGER.info("Registered {} modules", moduleManager.getModules().size());

        try {
            ServiceLocator.resolve(AddonManager.class).init();
        } catch (Exception e) {
            LOGGER.error("AddonManager init failed", e);
        }

        ServiceLocator.resolve(MacroManager.class).load();
        int mc = ServiceLocator.resolve(MacroManager.class).getMacros().size();
        if (mc > 0) LOGGER.info("Loaded {} macro(s)", mc);

        ServiceLocator.resolve(ProfileManager.class).load();
        int pc = ServiceLocator.resolve(ProfileManager.class).getProfiles().size();
        if (pc > 0) LOGGER.info("Loaded {} profile(s)", pc);

        // Config is applied on the first client tick, not here. onInitializeClient
        // runs before Minecraft exists, and enabling modules at that point can touch
        // Minecraft.getInstance() through Baritone and crash with an NPE.

        Runtime.getRuntime().addShutdownHook(new Thread(() -> {
            try {
                ServiceLocator.resolveOrNull(AddonManager.class);
                if (ServiceLocator.isRegistered(AddonManager.class)) {
                    ServiceLocator.resolve(AddonManager.class).shutdown();
                }
            } catch (Throwable ignored) {}
            if (ServiceLocator.isRegistered(ConfigManager.class)) {
                // never overwrite the user config if it was not applied yet
                if (configApplied) ServiceLocator.resolve(ConfigManager.class).save("default");
            }
        }));

        Thread updater = new Thread(() -> {
            ChangelogManager.INSTANCE.loadLocal();
            UpdateManager.INSTANCE.checkInBackground();
        }, "RaveX-Updater");
        updater.setDaemon(true);
        updater.start();

        var bus = EventBusHolder.get();
        bus.subscribe(new SoundEventDispatcherUtility());
        bus.subscribe(new NotificationHandler());
    }

    private void registerServices() {
        ServiceLocator.register(NativeLayer.class, new NativeLayerImpl());

        ServiceLocator.register(ModuleManager.class, ModuleManager.INSTANCE);
        ServiceLocator.register(ConfigManager.class, ConfigManager.INSTANCE);
        ServiceLocator.register(ProfileManager.class, ProfileManager.INSTANCE);
        ServiceLocator.register(MacroManager.class, MacroManager.INSTANCE);
        ServiceLocator.register(AddonManager.class, AddonManager.INSTANCE);
        ServiceLocator.register(CmdManager.class, CmdManager.INSTANCE);
        ServiceLocator.register(FriendManager.class, FriendManager.INSTANCE);
        ServiceLocator.register(InventoryManager.class, InventoryManager.INSTANCE);
        ServiceLocator.register(RotationManager.class, RotationManager.INSTANCE);
        ServiceLocator.register(LayoutManager.class, LayoutManager.INSTANCE);
        ServiceLocator.register(ShaderManager.class, ShaderManager.INSTANCE);
        ServiceLocator.register(NotificationManager.class, new NotificationManager());
        ServiceLocator.register(CrystalManager.class, CrystalManager.INSTANCE);
        ServiceLocator.register(UpdateManager.class, UpdateManager.INSTANCE);
        ServiceLocator.register(ChangelogManager.class, ChangelogManager.INSTANCE);

        LOGGER.info("[RaveX] Services registered");
    }

    public static void onClientTick() {
        MinecraftWrapper mc = MinecraftWrapper.getWrapper();
        if (!configApplied && mc.isAvailable()) {
            configApplied = true;
            try {
                ServiceLocator.resolve(ConfigManager.class).load("default");
            } catch (Exception e) {
                LOGGER.error("Failed to load default config", e);
            }
        }

        if (!texturesPreloaded) {
            if (mc.getWindow() != null) {
                TextureLoaderUtility.preloadAll();
                texturesPreloaded = true;
            }
        }

        if (!loaderProcessClosed) {
            closeLoaderProcess();
            createReadySignal();
            loaderProcessClosed = true;
        }

        EventBusHolder.get().post(new TickEvent.Client());
        ravex.addon.core.CAddonManager.onTick();
        ServiceLocator.resolve(ModuleManager.class).onTick();

        if (!updateToastShown && UpdateManager.INSTANCE.getState() == UpdateManager.State.AVAILABLE) {
            updateToastShown = true;
            String version = UpdateManager.INSTANCE.getLatestVersion();
            NotificationManager.addToast(
                ravex.utility.misc.LanguageUtility.t("upd_toast",
                        version == null ? "?" : version),
                0xFF40A9F8,
                NotificationManager.ToastType.INFO);
        }

        if (mc.getWindow() == null) return;

        // force gui scale 2 on every start
        if (!guiScaleForced) {
            guiScaleForced = true;
            try {
                if (mc.getOptions().guiScale().get() != 2) {
                    mc.getOptions().guiScale().set(2);
                    mc.getWindow().setGuiScale(2);
                }
            } catch (Throwable t) {
                RaveX.LOGGER.info("[Startup] Could not force gui scale: {}", t.getMessage());
            }
        }

        // warm commit history for the title screen date
        if (!historyWarm) {
            historyWarm = true;
            Thread warm = new Thread(() -> {
                ravex.manager.ChangelogManager.INSTANCE.loadLocal();
                ravex.manager.ChangelogManager.INSTANCE.loadRemote();
            }, "RaveX-HistoryWarm");
            warm.setDaemon(true);
            warm.start();
        }

        if (!onboardingTried && !ravex.gui.onboarding.OnboardingScreen.isCompleted()) {
            if (ScreenUtility.isTitleScreen(mc) && !(mc.getCurrentScreen() instanceof ravex.gui.onboarding.OnboardingScreen)) {
                onboardingTried = true;
                mc.setScreen(new ravex.gui.onboarding.OnboardingScreen());
            }
        }

        com.mojang.blaze3d.platform.Window window = mc.getWindow();

        int clickGuiBind = org.lwjgl.glfw.GLFW.GLFW_KEY_RIGHT_SHIFT;
        try {
            ravex.modules.Module clickGuiModule = ModuleManager.delegate(ravex.modules.client.ClickGui.class);
            if (clickGuiModule != null) {
                int configured = clickGuiModule.getKeyBind();
                if (configured != org.lwjgl.glfw.GLFW.GLFW_KEY_UNKNOWN)
                    clickGuiBind = configured;
                else
                    clickGuiModule.setKeyBind(clickGuiBind);
            }
        } catch (Exception ignored) {}
        boolean isDown = clickGuiBind > 0 && com.mojang.blaze3d.platform.InputConstants.isKeyDown(window, clickGuiBind);
        if (isDown && !clickGuiWasDown) {
            if (mc.getCurrentScreen() instanceof ClickGUI clickGui) {
                clickGui.onClose();
            } else if (mc.getCurrentScreen() == null || ScreenUtility.isTitleScreen(ravex.mcwrapper.MinecraftWrapper.getWrapper())) {
                mc.setScreen(ClickGUI.getOrCreate());
            }
        }
        clickGuiWasDown = isDown;

        boolean bindingUi = ravex.gui.clickgui.ClickGUI.bindingModuleButton != null
                || ravex.gui.clickgui.ClickGUI.activeKeybindElement != null;
        boolean screenOpen = mc.getCurrentScreen() != null;
        for (Module m : ServiceLocator.resolve(ModuleManager.class).getModules()) {
            if (m instanceof ravex.modules.ModuleProxy proxy && proxy.getComponent() instanceof ravex.modules.client.ClickGui)
                continue;
            if (m.getName().equals("ClickGui"))
                continue;
            int bind = m.getKeyBind();
            if (bind > 0 && bind < keysState.length) {
                boolean isKeyBindDown = com.mojang.blaze3d.platform.InputConstants.isKeyDown(window, bind);
                if (isKeyBindDown && !keysState[bind]) {
                    if (!bindingUi && !screenOpen && !m.consumesKeyBindPress()) {
                        m.toggle();
                    }
                }
                keysState[bind] = isKeyBindDown;
            }
        }

        // swap bind works while the module is off
        try {
            ravex.modules.player.ElytraHelper elytraHelper = ModuleManager.get(ravex.modules.player.ElytraHelper.class);
            if (elytraHelper != null) elytraHelper.handleGlobalBind();
        } catch (Exception ignored) {}
    }

    private static class NotificationHandler {
        @Subscribe
        public void onModuleToggle(ModuleToggleEvent event) {
            ravex.modules.client.Notifications.notifyToggle(event.getModule(), event.isEnabled());
        }
    }
}
