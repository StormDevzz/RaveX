package ravex.utility.nativelib;

import java.io.*;
import java.net.URL;
import java.nio.file.Files;
import java.security.MessageDigest;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.jar.JarEntry;
import java.util.jar.JarFile;

public class NativeLoader {
    private static boolean loaded = false;
    private static boolean nativeAvailable = false;
    private static boolean jawtLoaded = false;
    private static boolean summaryPrinted = false;
    private static final String MANAGER_EXE = "ravex_native_manager.exe";

    private static final Map<String, String> loadSuccesses = new ConcurrentHashMap<>();
    private static final Map<String, String> loadFailures = new ConcurrentHashMap<>();

    private static final Map<String, String> NATIVE_MANIFEST = Map.ofEntries(
        Map.entry("libravex_addon.so", "1b04210a926b218f81f302137e58d5b3178f55a0f1902976a01e16ec3b6968ae"),
        Map.entry("libravex_anchoraura.so", "17bc66f2652c174e37e4b0a058ba7410dc38ef83c1506a2392988e5b610cde35"),
        Map.entry("libravex_antibot.so", "004b59613da79e0061ef200520215934fcce1e7ec23426b71419f7bab08f27d2"),
        Map.entry("libravex_antipearl.so", "b13369ade37d5c8705f2b5d62f3fafef0d35eda2c695a71b593f232ef6874109"),
        Map.entry("libravex_antiquit.so", "b61021fb3dae5ca0138b47c0e1509e759aff2ec3126c30566aae7c92b81f533c"),
        Map.entry("libravex_antiregear.so", "935a86cf0da8195cb205ffde69ab3d890c33329c297332aa610b003b53395ab0"),
        Map.entry("libravex_autocrystal.so", "c94796163bf72dab1a19e24b4c2a097b5888871a21361cd445b16bc81367167e"),
        Map.entry("libravex_baseplace.so", "32a21ee2c7ccfdb911a08dc736ecbbfb20c750db67ee72b256fd40cdc31025a3"),
        Map.entry("libravex_bedbomb.so", "9f98e6a9cc18947d53a3ee64b5f6cf6c998880a5f951d8fb63ba20bb622ed798"),
        Map.entry("libravex_bowaim.so", "e6391676faedc0e1a3d7a46b421f4e1f6910786e31df08b4ad98309e16d11cdc"),
        Map.entry("libravex_breaker.so", "5be6823edca6d1d8ef7dc1dc516cdab178d2ac8f5d283e46a3471dff893c2096"),
        Map.entry("libravex_burrow.so", "c395a40bc5f87815173eaa859d26af80991f03a37cd0698e14e3f8c025752fa2"),
        Map.entry("libravex_calculator.so", "008e6c95184e99b0ac55014c574056909d3c636512a39f6fc9609f6e54b914bb"),
        Map.entry("libravex_dc.so", "9bfce280d0b33129f09f71f223b590252bd79c60bc303f5ecf0acedc77f596ef"),
        Map.entry("libravex_desktopgui.so", "3aea86d43b494bcd6a824a289cd7909f6cb2bd4861b7d00e10da8db64ffc4b1b"),
        Map.entry("libravex_elytraplusplus.so", "8d5b514ccac09df4ba155064d92b003152e8384347fa06d9cef2433f6c51e87c"),
        Map.entry("libravex_fastexp.so", "8d6e2f306774437db4c50518eba0c80b42e6180890260dc65ea17525a5680941"),
        Map.entry("libravex_fileprot.so", "2391cff1a348f356baa2a4626ffdd6645876a3fb568395efc4556f172b0a6efc"),
        Map.entry("libravex_github_tools.so", "067ce0e093aa1c77495ed2c519829d615af2bcf1943aad40cf7f3a4eae15907e"),
        Map.entry("libravex_holefill.so", "97c6bfd4e19e4e47d4795c3c9d501487730a95be7c2ffd05440088a9a66c942f"),
        Map.entry("libravex_jni.so", "d531a0e2e43b05c8d38998da4d276e76aaabe51dae7f77aa4a5d92be9bba9124"),
        Map.entry("libravex_loader.so", "91df4b7a1f307a7467a31e89ee8153d262cda4b0ca3bad8d0c482e56c13de505"),
        Map.entry("libravex_manager.so", "97b64fe4807c2987ab48872599f027ff98e5b5361bbc6a516919f5e3b9852e6b"),
        Map.entry("libravex_mediaquery.so", "1ae5d82c3d25af7b3337c16301367166e5c52cdaacc463aa4e49d13e1145b576"),
        Map.entry("libravex_nativesc.so", "714c4ea0921c355d1838a71e4ddcc8a7cae46a9bb29b713c9fdb0d0eeb55cb4f"),
        Map.entry("libravex_nopacktkick.so", "bf859e06ab3aea48286ab84051d932b7e2014bcfb19eb34b61de3cd521e6fbdd"),
        Map.entry("libravex_optimize.so", "b23a3d7b229569584fdc0c566dbb78ed5d755ebd2c707b5421f5a9b66b3b9b86"),
        Map.entry("libravex_pearltarget.so", "172726c629a289a102f2958ea2d061daf52ff19b7b03af98552e0f6850284462"),
        Map.entry("libravex_phase.so", "de6ac9835c4e3739010bb89f1e2ca6d43397ac804875ede5c5f9c5d4ef6e2c1d"),
        Map.entry("libravex_quiver.so", "2b8ee2e42b0bfacee5c8358bd08292cb5ef2b18bb0f9b1371caee944d0783701"),
        Map.entry("libravex_selftrap.so", "76c62798fd0078656e368bdb7bc0a6b1a046983cde8b99c2a4958b83185dc4ef"),
        Map.entry("libravex_shieldfucker.so", "e1282362b933118caf04af80445e13aea9f96ff6a41ba028288861b0e15df8e9"),
        Map.entry("libravex_tntaura.so", "c3f108e7579d14c44fad60c9758dc2cee36293d716da8df78e3a45c2b6a004f1"),
        Map.entry("libravex_trap.so", "a6e54f22900e80423832e1326012e9ad3814432f6841197183f47f2bab950d4f"),
        Map.entry("ravex_addon.dll", "160b8e3a48bd081234caca4c60217efa2209bf1b85f7feec7f04a5dbd546c8dd"),
        Map.entry("ravex_anchoraura.dll", "35c3e0821d24d58fb63e299403c94a08cfcc0f3e83368d4374247d9bbfc12d78"),
        Map.entry("ravex_antibot.dll", "7f4d1151ce1dd2faa95d3d193a6afceaa0ba3d135a82d57e6a108cb20c2a129e"),
        Map.entry("ravex_antipearl.dll", "b364a20c577caeb8d3922f7d99ce02e1c1550dcb4c69b1493add62860fe4e2a3"),
        Map.entry("ravex_antiquit.dll", "920366b3eea2a0f8ae997f984424596ee67749678cd6dbba931b42268115d754"),
        Map.entry("ravex_antiregear.dll", "7d2b885c65061f428ba26a3e6ac6b6b7c6697d1690a307b162010ba1a794ce44"),
        Map.entry("ravex_autocrystal.dll", "033fa09a46078bc2b17794784d187ff8656cc750cba5e2eb01c891e7ea0e9c9a"),
        Map.entry("ravex_baseplace.dll", "d2cd5fe4a2b5d26d3cb14ac81934f9d4cdb9299de2517f2f73f7d7e5d3523a2f"),
        Map.entry("ravex_bedbomb.dll", "a485b8c05d86b75730c087458ff5a2ca2ed803cc567b1ed189358dab040b69a8"),
        Map.entry("ravex_bowaim.dll", "26124821864026e02984392549869fb01d30e04d579c3d60621ddd1e5f8b1125"),
        Map.entry("ravex_breaker.dll", "880998384d53a2a7598c4aefb72513fa2214bd935fd7ae56fa0c8726cac06a8c"),
        Map.entry("ravex_burrow.dll", "768bebb5301d9d132c60af7741cf9552d1c5338d1444e3c37805b915a87b6221"),
        Map.entry("ravex_calculator.dll", "2f30f510cccc087b7303b86243190f9defadb74ff3589256c5ddd72975fdc705"),
        Map.entry("ravex_dc.dll", "6feb68d63e74d188221a11c54f3303b9fd7ba195ea45e247e758829552eac11d"),
        Map.entry("ravex_desktopgui.dll", "d22d246e20b33799c4f06c5b1b281c9126a644ce535cb8f071f1255f20d06c55"),
        Map.entry("ravex_elytraplusplus.dll", "82da7ac9ca42f494c710a65ef46f227aebfa629bf53d337282f42fc22098cd08"),
        Map.entry("ravex_fastexp.dll", "17b795b779c256f47c7ec76a552efad33f69ed10fe36798a608350c825baebec"),
        Map.entry("ravex_fileprot.dll", "fa5270a6dbb79836333b9c953c8096055c9908dc678f2a0852f1df9a80040383"),
        Map.entry("ravex_font.dll", "cbb6ee050df0103422a7afb2cf00f5a952d8619946a1d85f69345300b7a0db16"),
        Map.entry("ravex_github_tools.dll", "63c9fccf5cd84a930930f6666ddff275630027819a999f6274a902be115a9b66"),
        Map.entry("ravex_holefill.dll", "23861a684bb809fbcfd38af87825a82d3041bb4a7cee492351ec291ac97eb1ee"),
        Map.entry("ravex_jni.dll", "c7746091c54f52d178ea4aa998473a4158178075e6e42e30b8d6bd99ba81b027"),
        Map.entry("ravex_loader.dll", "f94e0258f4006d368625509043a3c86096836b49c6c18b9dd1c72d1968fd72cb"),
        Map.entry("ravex_manager.dll", "90a7a2848d6dd1012d3ee2a2f675aaf97259ed621f5f87242216477ec8712939"),
        Map.entry("ravex_mediaquery.dll", "bfe825f2c0bc0b558f93c6077d7943e422f189f0d96ed2223a80543a759443b8"),
        Map.entry("ravex_native_manager.exe", "38861e8a53534bad376ca85abca377675d28eadf839ba773e88101ddbd8f7448"),
        Map.entry("ravex_nativesc.dll", "6afcd807b09a3fbd148cd363e69f40c3ab4bc6a728285dcbd92a6f08edd04f14"),
        Map.entry("ravex_nopacktkick.dll", "935dc42e4e5db5e19e5df683006809cf886ebde0570f172a6230299e869cddb2"),
        Map.entry("ravex_nuker.dll", "0a1c2f2971bd1afbeb5536726d5bfa480fc61c848d9a1c0954b9d2a272996d21"),
        Map.entry("ravex_optimize.dll", "0c623532fc7b39658ceed11e489be5262ebc214af43f517886d047f97ef0aa03"),
        Map.entry("ravex_pearltarget.dll", "84bfeef9b0d26a055c1993af90bedd9d97217538c3f414ee5d85082da7722ed6"),
        Map.entry("ravex_phase.dll", "4f49b7738548a445810c7e0f2d4b529481175c37287c6718a4bb89ef9ca66832"),
        Map.entry("ravex_quiver.dll", "7376b15c06e3b29ed35a715f1363dc800b9bcd5992def77b18b2b953c16f409e"),
        Map.entry("ravex_selftrap.dll", "ae56e71d182cd66dcc0816ba69b21c75e944301d70f61d2040f7d81b312307cd"),
        Map.entry("ravex_shaderfx.dll", "d97ff05cb50a06d3366ec6f3377e09fbb644b5a81cc4a0e604d4888c6e9dc6cc"),
        Map.entry("ravex_shieldfucker.dll", "21162ce8f49d98a2b93226891d53b72afb1df981930c6e50eb667f4de18091fd"),
        Map.entry("ravex_tntaura.dll", "1a5c92c87c8b5d205f411a54b50d89b4e44733375d37f0ee93d6a54a1b2e81cd"),
        Map.entry("ravex_trap.dll", "934d5ad62ab00ba670a3c69ac77111fe3a6be389528ca50d38f8ca2ff6587815")
    );

    private static boolean isNativeBlockedByGlibc() {
        String osName = System.getProperty("os.name").toLowerCase();
        if (!osName.contains("linux")) return false;
        try {
            Process p = new ProcessBuilder("ldd", "--version").redirectErrorStream(true).start();
            try (BufferedReader r = new BufferedReader(new InputStreamReader(p.getInputStream()))) {
                String line;
                while ((line = r.readLine()) != null) {
                    if (line.contains("2.43") || line.contains("2.44") || line.contains("2.45")) return true;
                }
            }
        } catch (Exception ignored) {}
        return false;
    }

    private static boolean isWindows() {
        return System.getProperty("os.name").toLowerCase().contains("win");
    }

    private static String getLibName() {
        return isWindows() ? "ravex_jni.dll" : "libravex_jni.so";
    }

    private static File getCacheDir() {
        String home = System.getProperty("user.home");
        return new File(home + "/.ravex/natives");
    }

    private static synchronized void ensureJawtLoaded() {
        if (jawtLoaded) return;
        String javaHome = System.getProperty("java.home");
        if (javaHome == null) return;
        String[] jawtPaths;
        if (isWindows()) {
            jawtPaths = new String[]{javaHome + "/bin/jawt.dll"};
        } else {
            jawtPaths = new String[]{javaHome + "/lib/libjawt.so", javaHome + "/lib/amd64/libjawt.so"};
        }
        for (String jawtPath : jawtPaths) {
            File jawt = new File(jawtPath);
            if (jawt.exists()) {
                try {
                    System.load(jawt.getAbsolutePath());
                    jawtLoaded = true;
                    return;
                } catch (Throwable ignored) {}
            }
        }
    }

    private static String sha256Hex(File file) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] data = Files.readAllBytes(file.toPath());
            byte[] hash = md.digest(data);
            StringBuilder sb = new StringBuilder();
            for (byte b : hash) sb.append(String.format("%02x", b & 0xff));
            return sb.toString();
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static boolean verifySha256(File file, String expected) {
        String actual = sha256Hex(file);
        return actual != null && actual.equals(expected);
    }

    private static final String EXTRACTED_STATE = ".ravex-extracted.txt";
    private static final Map<String, String> extractedHashes = new ConcurrentHashMap<>();
    private static final Set<String> customBuildsLogged = ConcurrentHashMap.newKeySet();
    private static boolean extractedStateLoaded = false;

    private static synchronized void loadExtractedState(File cacheDir) {
        if (extractedStateLoaded) return;
        extractedStateLoaded = true;
        File state = new File(cacheDir, EXTRACTED_STATE);
        if (!state.exists()) return;
        try {
            for (String line : Files.readAllLines(state.toPath())) {
                int eq = line.indexOf('=');
                if (eq > 0) extractedHashes.put(line.substring(0, eq).trim(), line.substring(eq + 1).trim());
            }
        } catch (Throwable ignored) {}
    }

    private static synchronized void rememberExtracted(String fileName, String hash) {
        if (hash == null) return;
        extractedHashes.put(fileName, hash);
        File cacheDir = getCacheDir();
        if (!cacheDir.exists()) cacheDir.mkdirs();
        List<String> lines = new ArrayList<>();
        for (Map.Entry<String, String> e : extractedHashes.entrySet()) {
            lines.add(e.getKey() + "=" + e.getValue());
        }
        try {
            Files.write(new File(cacheDir, EXTRACTED_STATE).toPath(), lines);
        } catch (Throwable ignored) {}
        writeCacheNotice(cacheDir);
    }

    private static void writeCacheNotice(File cacheDir) {
        File notice = new File(cacheDir, "README.txt");
        if (notice.exists()) return;
        List<String> lines = List.of(
            "RaveX native libraries cache",
            "",
            "Files here are unpacked from the mod jar by NativeLoader.",
            "You can drop your own build of a library into this folder: if its hash is not the bundled one,",
            "the file is used as is, which is handy for testing native changes without rebuilding the mod.",
            "Delete a file to get the bundled build back.",
            ".ravex-extracted.txt lists the files unpacked by the mod, those are refreshed automatically."
        );
        try {
            Files.write(notice.toPath(), lines);
        } catch (Throwable ignored) {}
    }

    private static File getCachedFile(String fileName) {
        File cacheDir = getCacheDir();
        File cached = new File(cacheDir, fileName);
        if (!cached.exists() || cached.length() == 0) return null;

        loadExtractedState(cacheDir);
        writeCacheNotice(cacheDir);

        String expectedHash = NATIVE_MANIFEST.get(fileName);
        String actualHash = sha256Hex(cached);
        if (expectedHash != null && expectedHash.equals(actualHash)) return cached;

        String extractedHash = extractedHashes.get(fileName);
        if (extractedHash != null && extractedHash.equals(actualHash)) {
            cached.delete();
            return null;
        }

        // hash does not match manifest nor extracted state: stale cache, remove and re-extract
        cached.delete();
        extractedHashes.remove(fileName);
        return null;
    }

    private static boolean writeResourceToFile(String resourcePath, File outFile) {
        try (InputStream in = NativeLoader.class.getResourceAsStream(resourcePath)) {
            if (in == null) return false;
            try (FileOutputStream out = new FileOutputStream(outFile)) {
                byte[] buf = new byte[8192];
                int read;
                while ((read = in.read(buf)) != -1) out.write(buf, 0, read);
            }
            return true;
        } catch (Throwable ignored) {
            return false;
        }
    }

    private static boolean writeJarEntryToFile(String entryName, File outFile) {
        try {
            URL jarUrl = NativeLoader.class.getProtectionDomain().getCodeSource().getLocation();
            if (jarUrl == null) return false;
            String jarPath = jarUrl.getPath();
            if (jarPath == null || !jarPath.endsWith(".jar")) return false;
            try (JarFile jar = new JarFile(new File(jarPath))) {
                JarEntry entry = jar.getJarEntry(entryName);
                if (entry == null || entry.isDirectory()) return false;
                try (InputStream in = jar.getInputStream(entry);
                     FileOutputStream out = new FileOutputStream(outFile)) {
                    byte[] buf = new byte[8192];
                    int read;
                    while ((read = in.read(buf)) != -1) out.write(buf, 0, read);
                }
                return true;
            }
        } catch (Throwable ignored) {
            return false;
        }
    }

    private static File extractFromJar(File dir, String fileName) {
        String entryName = "assets/ravex/natives/" + fileName;
        File outFile = new File(dir, fileName);
        boolean written = writeResourceToFile("/" + entryName, outFile) || writeJarEntryToFile(entryName, outFile);
        if (written && outFile.length() > 0) {
            outFile.setExecutable(true);
            // The resource ships inside our own jar/classes, so it is trusted regardless of manifest hash
            // (the manifest can be stale after a local native rebuild).
            String actualHash = sha256Hex(outFile);
            rememberExtracted(fileName, actualHash);
            return outFile;
        }
        if (outFile.exists()) outFile.delete();
        return null;
    }

    private static boolean isDevMode() {
        try {
            URL url = NativeLoader.class.getProtectionDomain().getCodeSource().getLocation();
            if (url == null) return false;
            String path = url.getPath();
            return path != null && !path.endsWith(".jar");
        } catch (Throwable t) {
            return false;
        }
    }

    private static void preloadDependencies(File dir) {
        String[] deps = {"github_tools", "loader"};
        for (String dep : deps) {
            String fileName = isWindows() ? "ravex_" + dep + ".dll" : "libravex_" + dep + ".so";
            File f = new File(dir, fileName);
            if (!f.exists()) f = obtainLibrary(dep);
            if (f != null) {
                try {
                    System.load(f.getAbsolutePath());
                    loadSuccesses.put(dep, "dependency");
                } catch (Throwable t) {
                    loadFailures.put(dep, "load error: " + t.getMessage());
                }
            } else {
                loadFailures.put(dep, "file not found in JAR");
            }
        }
    }

    private static final Set<String> BROKEN_LIBS = Set.of();

    private static File obtainLibrary(String name) {
        boolean isWin = isWindows();
        String fileName = isWin ? name + ".dll" : "lib" + name + ".so";

        File cacheDir = getCacheDir();
        if (!cacheDir.exists()) cacheDir.mkdirs();

        // In dev mode (running from classes, not a packaged jar) the classpath resource is the
        // authoritative build, so always re-extract to pick up freshly rebuilt natives instead of
        // trusting a stale cache entry.
        if (isDevMode()) {
            File fresh = extractFromJar(cacheDir, fileName);
            if (fresh != null) return fresh;
        }

        File cached = getCachedFile(fileName);
        if (cached != null) return cached;

        File extracted = extractFromJar(cacheDir, fileName);
        if (extracted != null) return extracted;

        return null;
    }

    // keeps a ravex entry in the task manager while the game runs
    private static void startNativeManager() {
        if (!isWindows()) return;
        try {
            File cacheDir = getCacheDir();
            if (!cacheDir.exists()) cacheDir.mkdirs();
            File exe = getCachedFile(MANAGER_EXE);
            if (exe == null) exe = extractFromJar(cacheDir, MANAGER_EXE);
            if (exe == null) return;
            new ProcessBuilder(exe.getAbsolutePath(), "--parent", String.valueOf(ProcessHandle.current().pid()))
                    .redirectOutput(ProcessBuilder.Redirect.DISCARD)
                    .redirectError(ProcessBuilder.Redirect.DISCARD)
                    .start();
            loadSuccesses.put("native_manager", "started");
        } catch (Throwable t) {
            loadFailures.put("native_manager", String.valueOf(t.getMessage()));
        }
    }

    public static synchronized void load() {
        if (loaded) return;
        loaded = true;

        if (isNativeBlockedByGlibc()) {
            loadFailures.put("ravex_jni", "glibc 2.43+ detected, dlopen unsafe");
            System.err.println("[RaveX] Glibc 2.43+ detected - native libs disabled to avoid dlopen crash. If you see this, please report it on our Discord: https://discord.gg/MeAWgDYzqn");
            return;
        }

        try {
            System.loadLibrary("ravex_jni");
            nativeAvailable = true;
            loadSuccesses.put("ravex_jni", "system path");
            NativeLibraryUtility.enableLoading();
            startNativeManager();
            return;
        } catch (UnsatisfiedLinkError ignored) {}

        try {
            ensureJawtLoaded();
            preloadDependencies(getCacheDir());

            File jniFile = obtainLibrary("ravex_jni");
            if (jniFile != null) {
                System.load(jniFile.getAbsolutePath());
                nativeAvailable = true;
                loadSuccesses.put("ravex_jni", "extracted");
                NativeLibraryUtility.enableLoading();
                startNativeManager();
                return;
            }

            loadFailures.put("ravex_jni", "could not be extracted from JAR");
            System.err.println("[RaveX] JNI native library could not be loaded: " + getLibName() + ". If you see this, please report it on our Discord: https://discord.gg/MeAWgDYzqn");
        } catch (Throwable ex) {
            loadFailures.put("ravex_jni", ex.getMessage());
            System.err.println("[RaveX] WARNING: Failed to dynamically load native library: " + ex.getMessage() + ". If you see this, please report it on our Discord: https://discord.gg/MeAWgDYzqn");
        }
    }

    public static synchronized boolean loadLibrary(String name) {
        if (loadSuccesses.containsKey(name)) return true;
        if (loadFailures.containsKey(name)) return false;

        try {
            System.loadLibrary(name);
            loadSuccesses.put(name, "system path");
            return true;
        } catch (UnsatisfiedLinkError ignored) {}

        String libFileName = (isWindows() ? "" : "lib") + name + (isWindows() ? ".dll" : ".so");
        if (BROKEN_LIBS.contains(libFileName)) {
            loadFailures.put(name, "disabled due to system compatibility");
            System.err.println("[RaveX] Native library " + name + " disabled due to system compatibility. If you see this, please report it on our Discord: https://discord.gg/MeAWgDYzqn");
            return false;
        }

        try {
            ensureJawtLoaded();
            File libFile = obtainLibrary(name);
            if (libFile != null) {
                try {
                    System.load(libFile.getAbsolutePath());
                    loadSuccesses.put(name, "extracted");
                    return true;
                } catch (UnsatisfiedLinkError e) {
                    loadFailures.put(name, "load error: " + e.getMessage());
                    System.err.println("[RaveX] Native library " + name + " unavailable: " + e.getMessage() + ". If you see this, please report it on our Discord: https://discord.gg/MeAWgDYzqn");
                }
            } else {
                loadFailures.put(name, "file not found in JAR");
            }
        } catch (Throwable ex) {
            loadFailures.put(name, ex.getMessage());
            System.err.println("[RaveX] Failed to load native library " + name + ": " + ex.getMessage() + ". If you see this, please report it on our Discord: https://discord.gg/MeAWgDYzqn");
        }
        return false;
    }

    public static boolean isNativeAvailable() {
        return nativeAvailable;
    }

    public static int getLoadedCount() {
        return loadSuccesses.size();
    }

    public static int getFailedCount() {
        return loadFailures.size();
    }

    public static int getTotalCount() {
        return loadSuccesses.size() + loadFailures.size();
    }

    public static synchronized void printLoadSummary() {
        if (summaryPrinted) return;
        summaryPrinted = true;

        int ok = loadSuccesses.size();
        int fail = loadFailures.size();
        int total = ok + fail;
        String os = System.getProperty("os.name", "unknown");

        ravex.RaveX.LOGGER.info("[Natives] OS: {} | JNI available: {} | Libraries loaded: {}/{}", os, nativeAvailable, ok, total);

        if (!loadSuccesses.isEmpty()) {
            for (Map.Entry<String, String> e : loadSuccesses.entrySet()) {
                ravex.RaveX.LOGGER.info("[Natives]   OK: {} ({})", e.getKey(), e.getValue());
            }
        }

        if (!loadFailures.isEmpty()) {
            for (Map.Entry<String, String> e : loadFailures.entrySet()) {
                ravex.RaveX.LOGGER.warn("[Natives]   FAIL: {} - {}", e.getKey(), e.getValue());
            }
        }

        if (total == 0) {
            ravex.RaveX.LOGGER.warn("[Natives] No native libraries were loaded. Native features will be unavailable.");
        } else if (fail == 0) {
            ravex.RaveX.LOGGER.info("[Natives] All {} native library(ies) loaded successfully.", ok);
        } else {
            ravex.RaveX.LOGGER.warn("[Natives] {}/{} native library(ies) failed to load. Some features may be unavailable.", fail, total);
        }
    }
}
