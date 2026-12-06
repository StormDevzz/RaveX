package ravex.modules.hud;

import ravex.modules.annotations.HudModule;
import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.Identifier;
import ravex.RaveX;
import ravex.utility.render.ColorUtility;
import ravex.modules.client.Hud;
import ravex.utility.render.HudRendererUtility;
import ravex.utility.render.TextureLoaderUtility;
import ravex.utility.render.Render2DUtility;
import ravex.utility.system.SystemUtility;
import ravex.utility.nativelib.NativeLoader;
import ravex.gui.hudeditor.HudEditorScreen;
import java.io.ByteArrayInputStream;
import java.util.Locale;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import ravex.mcwrapper.MinecraftWrapper;
import ravex.modules.Modules;
import org.jetbrains.annotations.Nullable;

@HudModule("MediaHud")
public class MediaHud extends ravex.modules.Module {
    public static native String nativeGetNowPlaying();
    public static native byte[] nativeDownloadArt(String url);
    public static native boolean nativeIsAvailable();
    public static native byte[] nativeGetAppIcon(String rawAppId, String appName);
    public static native String nativeGetAppDisplayName(String rawAppId);

    private static final Identifier ICON = TextureLoaderUtility.HUD_MEDIA_WHITE;
    private static final int IS = HudRendererUtility.getIconSize();

    private volatile String cachedTitle = "";
    private volatile String cachedArtist = "";
    private volatile String cachedSource = "";
    private volatile String cachedRawAppId = "";
    private volatile boolean cachedPlaying = false;
    private volatile long cachedPosition = 0;
    private volatile long cachedLength = 0;

    private String lastLoadedKey = "";
    private String lastAppIconKey = "";
    private int coverSize = 22;
    private DynamicTexture coverTexture;
    private Identifier coverId;
    private DynamicTexture appIconTexture;
    private Identifier appIconId;
    private static final int APP_ICON_TEX_SIZE = 36;
    private static final int COVER_BORDER = 2;
    private volatile long lastPositionTime;
    private volatile long displayPosition;
    private String lastRenderedTitle = "";
    private float trackFade = 1f;
    private float coverFade = 0f;
    private long lastRenderNs = System.nanoTime();

    private volatile long lastSuccessfulPollTime = 0;
    private static final long STALE_GRACE_MS = 3000;
    private long lastSourcePos;
    private long lastSourcePollNanos;
    private long lastFallbackPoll;
    private String cachedFallback = "";

    // native window scan is fast, SMTC gives the timeline, merge both
    private Boolean nativeUsable = null;
    private static final long SMTC_POLL_MS = 1500L;
    private static final long FALLBACK_POLL_MS = 5000L;

    // per-frame layout caches, so text is not measured again every frame
    private static final java.util.HashMap<String, Integer> WIDTH_CACHE = new java.util.HashMap<>();
    private String cachedTimeText = "";
    private long cachedTimePosSecs = Long.MIN_VALUE;
    private long cachedTimeLenSecs = Long.MIN_VALUE;
    private String cachedTimeSource = null;

    private ScheduledExecutorService scheduler;

    private MediaHud() {
        super("MediaHud", 2, 100, 160, 42);
        setX(10);
        setY(310);
        setWidth(160);
        setHeight(42);
    }

    protected void onEnable() {
        startPolling();
    }

    protected void onDisable() {
        stopPolling();
        if (coverTexture != null) {
            coverTexture.close();
            coverTexture = null;
        }
        coverId = null;
        if (appIconTexture != null) {
            appIconTexture.close();
            appIconTexture = null;
        }
        appIconId = null;
        cachedTitle = "";
        cachedArtist = "";
        cachedSource = "";
        cachedRawAppId = "";
        cachedPlaying = false;
        cachedPosition = 0;
        cachedLength = 0;
        lastLoadedKey = "";
        lastAppIconKey = "";
        lastPositionTime = 0;
        lastSourcePos = 0;
        lastSourcePollNanos = 0;
        lastSuccessfulPollTime = 0;
        cachedTimeText = "";
        cachedTimePosSecs = Long.MIN_VALUE;
        cachedTimeLenSecs = Long.MIN_VALUE;
        cachedTimeSource = null;
    }

    private void startPolling() {
        if (scheduler != null && !scheduler.isShutdown()) return;
        NativeLoader.loadLibrary("ravex_mediaquery");
        scheduler = Executors.newSingleThreadScheduledExecutor(r -> {
            Thread t = new Thread(r, "RaveX-MediaQuery");
            t.setDaemon(true);
            return t;
        });
        scheduler.scheduleWithFixedDelay(this::pollMedia, 0, 500, TimeUnit.MILLISECONDS);
    }

    private void stopPolling() {
        if (scheduler != null && !scheduler.isShutdown()) {
            scheduler.shutdownNow();
            scheduler = null;
        }
    }

    private static final java.util.Set<String> NON_MEDIA_WINDOW_TITLES = java.util.Set.of(
        "Visual Studio Code", "Discord", "Slack", "Obsidian", "Notion",
        "Element", "Telegram", "Signal", "WhatsApp", "Microsoft Teams",
        "Mozilla Firefox", "Brave", "Opera", "Vivaldi",
        "OpenCode", "Cursor", "Windsurf", "Figma", "Linear",
        "IntelliJ IDEA", "PyCharm", "WebStorm", "Android Studio"
    );

    private static final java.util.Set<String> ALLOWED_BARE_TITLES = java.util.Set.of(
        "spotify", "spotify free", "spotify premium"
    );

    private static final java.util.Set<String> BARE_SERVICE_NAMES = java.util.Set.of(
        "youtube", "soundcloud", "youtube music", "deezer",
        "bandcamp", "pandora", "tidal", "new tab"
    );

    private String queryNativeOrFallback() {
        long now = System.currentTimeMillis();
        String nativeRaw = queryNative();
        boolean nativeValid = nativeRaw != null && !nativeRaw.isEmpty() && !isNonMediaWindow(nativeRaw);

        // SMTC is the only source with a real timeline, poll it fast while something plays
        boolean playingKnown = nativeValid || (cachedFallback != null && cachedFallback.startsWith("Playing"));
        long pollInterval = playingKnown ? SMTC_POLL_MS : FALLBACK_POLL_MS;
        if (now - lastFallbackPoll >= pollInterval) {
            lastFallbackPoll = now;
            try {
                cachedFallback = SystemUtility.getNowPlaying();
            } catch (Throwable ignored) {
                cachedFallback = "";
            }
        }
        String fallback = cachedFallback == null ? "" : cachedFallback;
        String[] fb = fallback.split("\\|", 8);

        if (!nativeValid) {
            return fallback;
        }

        String[] n = nativeRaw.split("\\|", 6);
        String status = n[0];
        String title = n.length > 1 ? n[1].trim() : "";
        String artist = n.length > 2 ? n[2].trim() : "";
        String artUrl = n.length > 3 ? n[3].trim() : "";
        String app = n.length > 4 ? n[4].trim() : "";
        String rawApp = n.length > 5 ? n[5].trim() : "";
        String pos = "0";
        String len = "0";
        if (fb.length >= 7) {
            String fbTitle = fb[1].trim();
            if (!fbTitle.isEmpty() && titlesMatch(fbTitle, title)) {
                if (!fb[0].trim().isEmpty()) status = fb[0].trim();
                pos = fb[5].trim();
                len = fb[6].trim();
                if (artist.isEmpty()) artist = fb[2].trim();
                if (artUrl.isEmpty()) artUrl = fb[3].trim();
                if (!fb[4].trim().isEmpty()) app = fb[4].trim();
                if (fb.length >= 8 && !fb[7].trim().isEmpty()) rawApp = fb[7].trim();
            }
        }
        return status + "|" + title + "|" + artist + "|" + artUrl + "|" + app + "|" + pos + "|" + len + "|" + rawApp;
    }

    private static boolean titlesMatch(String a, String b) {
        String x = a.toLowerCase(Locale.ROOT).trim();
        String y = b.toLowerCase(Locale.ROOT).trim();
        if (x.isEmpty() || y.isEmpty()) return false;
        return x.contains(y) || y.contains(x);
    }

    private String queryNative() {
        if (Boolean.FALSE.equals(nativeUsable)) return null;
        if (nativeUsable == null) {
            try {
                nativeUsable = nativeIsAvailable();
            } catch (Throwable t) {
                nativeUsable = Boolean.FALSE;
                return null;
            }
        }
        if (!nativeUsable) return null;
        try {
            return nativeGetNowPlaying();
        } catch (Throwable t) {
            nativeUsable = Boolean.FALSE;
            return null;
        }
    }

    private static boolean isNonMediaWindow(String raw) {
        String[] parts = raw.split("\\|", 7);
        if (parts.length < 2) return false;
        String title = parts[1].trim();
        String artist = parts.length >= 3 ? parts[2].trim() : "";
        String lowerTitle = title.toLowerCase(Locale.ROOT);
        for (String blocked : NON_MEDIA_WINDOW_TITLES) {
            String lowerBlocked = blocked.toLowerCase(Locale.ROOT);
            if (lowerTitle.equals(lowerBlocked) ||
                lowerTitle.endsWith(" - " + lowerBlocked) ||
                lowerTitle.endsWith(" | " + lowerBlocked)) {
                return true;
            }
        }
        if (BARE_SERVICE_NAMES.contains(lowerTitle) && artist.isEmpty()) {
            return true;
        }
        boolean hasSeparator = title.contains(" - ") || title.contains(" | ") ||
            title.contains(" by ") || title.contains(" \u2014 ") || title.contains(" \u2013 ");
        if (!hasSeparator && artist.isEmpty() && !ALLOWED_BARE_TITLES.contains(lowerTitle)) {
            return true;
        }
        return false;
    }

    private void pollMedia() {
        try {
            long sampleNanos = System.nanoTime();
            String raw = queryNativeOrFallback();
            // stamp after the query, it is not playback time
            long sampleDoneNanos = System.nanoTime();
            if (raw == null || raw.isEmpty()) {
                if (lastSuccessfulPollTime > 0 && System.currentTimeMillis() - lastSuccessfulPollTime < STALE_GRACE_MS) {
                    return;
                }
                clearCache();
                return;
            }

            String[] parts = raw.split("\\|", 8);
            if (parts.length < 2) {
                if (lastSuccessfulPollTime > 0 && System.currentTimeMillis() - lastSuccessfulPollTime < STALE_GRACE_MS) {
                    return;
                }
                clearCache();
                return;
            }
            boolean nowPlaying = "Playing".equals(parts[0]);
            String title = parts[1].trim();
            String artist = parts.length >= 3 ? parts[2].trim() : "";
            String artUrl = parts.length >= 4 ? parts[3].trim() : "";
            String appIcon = parts.length >= 5 ? parts[4].trim() : "";
            long pos = parts.length >= 6 ? parseLongSafe(parts[5]) : 0;
            long len = parts.length >= 7 ? parseLongSafe(parts[6]) : 0;
            String rawAppId = parts.length >= 8 ? parts[7].trim() : "";

            if (title.isEmpty()) {
                if (lastSuccessfulPollTime > 0 && System.currentTimeMillis() - lastSuccessfulPollTime < STALE_GRACE_MS) {
                    return;
                }
                clearCache();
                return;
            }

            if (artist.isEmpty()) {
                String[] split = splitArtistFromTitle(title);
                artist = split[0];
                title = split[1];
            }

            boolean sameTrack = title.equals(cachedTitle) && artist.equals(cachedArtist);
            if (sameTrack && nowPlaying && cachedPlaying && lastPositionTime > 0L) {
                // keep the displayed clock monotonic, sources often report positions late
                long extrapolated = cachedPosition + Math.max(0L, (sampleDoneNanos - lastPositionTime) / 1000L);
                if (pos < extrapolated - 2_000_000L || pos > extrapolated + 2_000_000L) {
                    cachedPosition = pos;
                } else {
                    cachedPosition = Math.max(pos, extrapolated);
                }
            } else {
                cachedPosition = pos;
            }
            lastPositionTime = sampleDoneNanos;
            lastSourcePos = pos;
            lastSourcePollNanos = sampleNanos;

            String resolvedSource = resolveSourceDisplayName(rawAppId, appIcon);
            cachedTitle = title;
            cachedArtist = artist;
            cachedSource = resolvedSource;
            cachedRawAppId = rawAppId;
            cachedPlaying = nowPlaying;
            cachedLength = len;
            lastSuccessfulPollTime = System.currentTimeMillis();

            String key = title + "|" + artist + "|" + artUrl;
            if (!key.isEmpty() && !key.equals(lastLoadedKey)) {
                byte[] imageData = tryDownload(artUrl, appIcon);
                if (imageData != null && imageData.length > 0) {
                    String capturedKey = key;
                    MinecraftWrapper.getWrapper().execute(() -> {
                        if (registerCover(imageData)) {
                            lastLoadedKey = capturedKey;
                        }
                    });
                }
            }

            String appKey = rawAppId + "|" + resolvedSource;
            if (!appKey.equals(lastAppIconKey)) {
                lastAppIconKey = appKey;
                if (rawAppId.isEmpty() && appIcon.isEmpty()) {
                    MinecraftWrapper.getWrapper().execute(this::clearAppIcon);
                } else {
                    java.awt.image.BufferedImage iconImg = fetchAppIconImage(rawAppId, appIcon);
                    if (iconImg != null) {
                        MinecraftWrapper.getWrapper().execute(() -> registerAppIcon(iconImg));
                    } else {
                        MinecraftWrapper.getWrapper().execute(this::clearAppIcon);
                    }
                }
            }
        } catch (Throwable t) {
            clearCache();
        }
    }

    private static String[] splitArtistFromTitle(String title) {
        String[] delimiters = {" - ", " \u2014 ", " \u2013 ", " ~ ", " / "};
        for (String delim : delimiters) {
            int idx = title.lastIndexOf(delim);
            if (idx > 0 && idx < title.length() - delim.length()) {
                String left = title.substring(0, idx).trim();
                String right = title.substring(idx + delim.length()).trim();
                if (!left.isEmpty() && !right.isEmpty()) {
                    return new String[]{left, right};
                }
            }
        }
        return new String[]{"", title};
    }

    @Nullable
    private byte[] tryDownload(String artUrl, String appIcon) {
        if (!artUrl.isEmpty()) {
            if (artUrl.startsWith("file:///")) {
                byte[] data = SystemUtility.downloadArt(artUrl);
                if (data != null && data.length > 0) return data;
            } else {
                byte[] data = null;
                try {
                    data = nativeDownloadArt(artUrl);
                } catch (Throwable ignored) {}
                if (data == null || data.length == 0) {
                    data = SystemUtility.downloadArt(artUrl);
                }
                if (data != null && data.length > 0) {
                    return data;
                }
            }
        }
        if (!appIcon.isEmpty()) {
            byte[] data = SystemUtility.getAppIcon(appIcon);
            if (data != null && data.length > 0) {
                return data;
            }
        }
        return null;
    }

    private boolean registerCover(byte[] imageData) {
        try {
            NativeImage original = NativeImage.read(new ByteArrayInputStream(imageData));
            NativeImage resized = new NativeImage(original.format(), 128, 128, false);
            original.resizeSubRectTo(0, 0, original.getWidth(), original.getHeight(), resized);
            original.close();

            Identifier texId = Identifier.fromNamespaceAndPath("ravex", "media_cover");
            if (coverTexture != null) coverTexture.close();
            coverTexture = new DynamicTexture(() -> "ravex:media_cover", resized);
            coverId = texId;
            MinecraftWrapper.getWrapper().getTextureManager().register(texId, coverTexture);
            Render2DUtility.setLinearSampler(coverTexture);
            return true;
        } catch (Throwable t) {
            return false;
        }
    }

    private String resolveSourceDisplayName(String rawAppId, String appName) {
        String name = appName == null ? "" : appName.trim();
        if (SystemUtility.isWindows() && rawAppId != null && !rawAppId.isEmpty()) {
            boolean looksRaw = name.isEmpty()
                || name.contains("!")
                || name.contains("_")
                || name.contains("-")
                || name.equalsIgnoreCase("msedge")
                || name.matches("^[0-9A-Fa-f]{12,}$");
            if (looksRaw) {
                try {
                    String friendly = nativeGetAppDisplayName(rawAppId);
                    if (friendly != null && !friendly.isEmpty()) {
                        name = friendly.trim();
                    }
                } catch (Throwable ignored) {}
            }
        }
        if (name.equalsIgnoreCase("Microsoft Edge") || name.equalsIgnoreCase("Msedge")) return "Edge";
        if (name.equalsIgnoreCase("Google Chrome")) return "Chrome";
        if (name.equalsIgnoreCase("Mozilla Firefox")) return "Firefox";
        return name;
    }

    @Nullable
    private java.awt.image.BufferedImage fetchAppIconImage(String rawAppId, String appName) {
        try {
            if (SystemUtility.isWindows()) {
                byte[] packed = null;
                try {
                    packed = nativeGetAppIcon(rawAppId == null ? "" : rawAppId, appName == null ? "" : appName);
                } catch (Throwable ignored) {}
                if (packed == null || packed.length < 12) return null;
                int w = (packed[0] & 0xFF) | ((packed[1] & 0xFF) << 8) | ((packed[2] & 0xFF) << 16) | ((packed[3] & 0xFF) << 24);
                int h = (packed[4] & 0xFF) | ((packed[5] & 0xFF) << 8) | ((packed[6] & 0xFF) << 16) | ((packed[7] & 0xFF) << 24);
                if (w <= 0 || h <= 0 || w > 512 || h > 512 || packed.length < 8 + w * h * 4) return null;

                java.awt.image.BufferedImage src = new java.awt.image.BufferedImage(w, h, java.awt.image.BufferedImage.TYPE_INT_ARGB);
                int off = 8;
                for (int y = 0; y < h; y++) {
                    for (int x = 0; x < w; x++) {
                        int r = packed[off++] & 0xFF;
                        int g = packed[off++] & 0xFF;
                        int b = packed[off++] & 0xFF;
                        int a = packed[off++] & 0xFF;
                        src.setRGB(x, y, (a << 24) | (r << 16) | (g << 8) | b);
                    }
                }
                return scaleIconCrisp(src, APP_ICON_TEX_SIZE);
            } else if (appName != null && !appName.isEmpty()) {
                byte[] png = SystemUtility.getAppIcon(appName);
                if (png == null || png.length == 0) return null;
                java.awt.image.BufferedImage src = javax.imageio.ImageIO.read(new ByteArrayInputStream(png));
                if (src == null) return null;
                return scaleIconCrisp(src, APP_ICON_TEX_SIZE);
            }
        } catch (Throwable ignored) {}
        return null;
    }

    private static java.awt.image.BufferedImage scaleIconCrisp(java.awt.image.BufferedImage src, int targetSize) {
        java.awt.image.BufferedImage cur = src;
        int w = src.getWidth();
        int h = src.getHeight();
        while (w / 2 >= targetSize && h / 2 >= targetSize) {
            w = Math.max(targetSize, w / 2);
            h = Math.max(targetSize, h / 2);
            java.awt.image.BufferedImage next = new java.awt.image.BufferedImage(w, h, java.awt.image.BufferedImage.TYPE_INT_ARGB);
            java.awt.Graphics2D g = next.createGraphics();
            g.setRenderingHint(java.awt.RenderingHints.KEY_INTERPOLATION, java.awt.RenderingHints.VALUE_INTERPOLATION_BICUBIC);
            g.setRenderingHint(java.awt.RenderingHints.KEY_RENDERING, java.awt.RenderingHints.VALUE_RENDER_QUALITY);
            g.setRenderingHint(java.awt.RenderingHints.KEY_ANTIALIASING, java.awt.RenderingHints.VALUE_ANTIALIAS_ON);
            g.drawImage(cur, 0, 0, w, h, null);
            g.dispose();
            cur = next;
        }
        if (w != targetSize || h != targetSize) {
            java.awt.image.BufferedImage dst = new java.awt.image.BufferedImage(targetSize, targetSize, java.awt.image.BufferedImage.TYPE_INT_ARGB);
            java.awt.Graphics2D g = dst.createGraphics();
            g.setRenderingHint(java.awt.RenderingHints.KEY_INTERPOLATION, java.awt.RenderingHints.VALUE_INTERPOLATION_BICUBIC);
            g.setRenderingHint(java.awt.RenderingHints.KEY_RENDERING, java.awt.RenderingHints.VALUE_RENDER_QUALITY);
            g.setRenderingHint(java.awt.RenderingHints.KEY_ANTIALIASING, java.awt.RenderingHints.VALUE_ANTIALIAS_ON);
            g.drawImage(cur, 0, 0, targetSize, targetSize, null);
            g.dispose();
            cur = dst;
        }
        return cur;
    }

    private void registerAppIcon(java.awt.image.BufferedImage iconImg) {
        try {
            int w = iconImg.getWidth();
            int h = iconImg.getHeight();
            NativeImage nativeImg = new NativeImage(w, h, false);
            for (int y = 0; y < h; y++) {
                for (int x = 0; x < w; x++) {
                    nativeImg.setPixel(x, y, iconImg.getRGB(x, y));
                }
            }
            Identifier texId = Identifier.fromNamespaceAndPath("ravex", "media_app_icon");
            if (appIconTexture != null) appIconTexture.close();
            appIconTexture = new DynamicTexture(() -> "ravex:media_app_icon", nativeImg);
            appIconId = texId;
            MinecraftWrapper.getWrapper().getTextureManager().register(texId, appIconTexture);
            Render2DUtility.setLinearSampler(appIconTexture);
        } catch (Throwable t) {
            clearAppIcon();
        }
    }

    private void clearAppIcon() {
        if (appIconTexture != null) {
            try { appIconTexture.close(); } catch (Throwable ignored) {}
            appIconTexture = null;
        }
        appIconId = null;
    }

    private void clearCache() {
        cachedTitle = "";
        cachedArtist = "";
        cachedSource = "";
        cachedRawAppId = "";
        cachedPlaying = false;
        cachedPosition = 0;
        cachedLength = 0;
        lastSuccessfulPollTime = 0;
        lastSourcePos = 0;
        lastSourcePollNanos = 0;
        lastPositionTime = 0;
        lastAppIconKey = "";
        MinecraftWrapper.getWrapper().execute(this::clearAppIcon);
    }

    private static long parseLongSafe(String s) {
        try { return Long.parseLong(s.trim()); } catch (Throwable t) { return 0; }
    }

    private static String formatTime(long micros) {
        long secs = Math.max(0, micros / 1000000);
        long min = secs / 60;
        long sec = secs % 60;
        return sec < 10 ? min + ":0" + sec : min + ":" + sec;
    }

    // reconstructed only when the visible second or source changes
    private String buildTimeText(long pos, long len, String source) {
        long posSecs = pos / 1000000L;
        long lenSecs = len / 1000000L;
        String src = source == null ? "" : source;
        if (posSecs == cachedTimePosSecs && lenSecs == cachedTimeLenSecs && src.equals(cachedTimeSource)) {
            return cachedTimeText;
        }
        String time;
        if (len > 0) {
            time = formatTime(pos) + " / " + formatTime(len);
        } else if (pos > 0) {
            time = formatTime(pos);
        } else {
            time = "";
        }
        if (!src.isEmpty()) {
            time = time.isEmpty() ? src : src + " \u2022 " + time;
        }
        cachedTimePosSecs = posSecs;
        cachedTimeLenSecs = lenSecs;
        cachedTimeSource = src;
        cachedTimeText = time;
        return time;
    }

    private static int widthCacheFontHeight = -1;

    private static int cachedTextWidth(String text) {
        int fh = HudRendererUtility.fontHeight();
        if (fh != widthCacheFontHeight) {
            WIDTH_CACHE.clear();
            widthCacheFontHeight = fh;
        }
        Integer cached = WIDTH_CACHE.get(text);
        if (cached != null) return cached;
        int width = HudRendererUtility.textWidth(text);
        if (WIDTH_CACHE.size() > 64) WIDTH_CACHE.clear();
        WIDTH_CACHE.put(text, width);
        return width;
    }

    private static void drawScrollingText(GuiGraphics graphics, String text, int x, int y, int maxWidth, int color, boolean shadow) {
        int textW = cachedTextWidth(text);
        if (textW <= maxWidth) {
            HudRendererUtility.drawText(graphics, text, x, y, color, shadow);
            return;
        }

        String extended = text + "      ";
        int extW = cachedTextWidth(extended);
        double speed = 20.0;
        double timeSecs = System.currentTimeMillis() / 1000.0;
        int scrollX = (int) ((timeSecs * speed) % extW);

        Render2DUtility.pushScissor(graphics, x, y - 1, maxWidth, HudRendererUtility.fontHeight() + 3);
        HudRendererUtility.drawText(graphics, extended, x - scrollX, y, color, shadow);
        if (x - scrollX + extW < x + maxWidth) {
            HudRendererUtility.drawText(graphics, extended, x - scrollX + extW, y, color, shadow);
        }
        Render2DUtility.popScissor(graphics);
    }

    public void render(GuiGraphics graphics, float partialTicks) {
        if (!Modules.enabled(Hud.class)) return;

        boolean inEditor = MinecraftWrapper.getWrapper().getScreen() instanceof HudEditorScreen;
        String title = cachedTitle;
        String artist = cachedArtist;
        String source = cachedSource;
        boolean playing = cachedPlaying;
        long pos = cachedPosition;
        long len = cachedLength;

        if (title.isEmpty()) {
            if (inEditor) {
                title = "Music Track";
                artist = "Artist Name";
                source = "Spotify";
                playing = true;
                pos = 45000000L;
                len = 180000000L;
            } else {
                return;
            }
        }

        int activeColor = ColorUtility.getActiveColor();
        int bx = getX();
        int by = getY();
        int pw = 175;
        int ph = 46;

        // fade in again when track or cover changes
        long frameNow = System.nanoTime();
        float frameDelta = Math.min(50f, (frameNow - lastRenderNs) / 1_000_000f);
        lastRenderNs = frameNow;
        if (!title.equals(lastRenderedTitle)) {
            lastRenderedTitle = title;
            trackFade = 0f;
            coverFade = 0f;
        }
        trackFade = Math.min(1f, trackFade + frameDelta / 220f);
        int trackAlpha = Math.round(255 * trackFade);

        setWidth(pw);
        setHeight(ph);

        if (playing && len > 0 && !inEditor && lastPositionTime > 0L) {
            long elapsed = Math.max(0L, (System.nanoTime() - lastPositionTime) / 1000);
            pos = Math.min(cachedPosition + elapsed, len);
        }
        displayPosition = pos;

        boolean hasArt = coverTexture != null && coverId != null;

        int bgColor = 0x880A0A10;
        HudRendererUtility.drawBackground(graphics, bx, by, pw, ph);

        if (hasArt) {
            coverFade = Math.min(1f, coverFade + frameDelta / 240f);
            int coverAlpha = Math.round(255 * coverFade);
            graphics.blit(net.minecraft.client.renderer.RenderPipelines.GUI_TEXTURED, coverId,
                bx + 5, by + 5, 0.0F, 0.0F, 36, 36, 36, 36,
                (coverAlpha << 24) | 0x00FFFFFF);
        } else {
            Render2DUtility.drawRound(graphics, bx + 5, by + 5, 36, 36, 18, 0xFF14141E);
            Render2DUtility.drawRound(graphics, bx + 11, by + 11, 24, 24, 12, 0xFF222232);
            Render2DUtility.drawRound(graphics, bx + 17, by + 17, 12, 12, 6, activeColor);
            Render2DUtility.drawRound(graphics, bx + 21, by + 21, 4, 4, 2, 0xFF0A0A12);
        }

        // Source app icon badge at bottom-right of cover art (only shown when real app icon is available)
        if (appIconTexture != null && appIconId != null && !cachedTitle.isEmpty()) {
            int badgeSize = 15;
            int iconDrawSize = 11;
            int badgeX = bx + 5 + 36 - badgeSize + 1;
            int badgeY = by + 5 + 36 - badgeSize + 1;
            int badgeAlpha = Math.round(230 * trackFade);
            int borderAlpha = Math.round(52 * trackFade);
            Render2DUtility.drawRound(graphics, badgeX, badgeY, badgeSize, badgeSize, 4,
                ColorUtility.withAlpha(0xFF0B0E16, badgeAlpha));
            Render2DUtility.drawSmoothRoundOutline(graphics, badgeX, badgeY, badgeSize, badgeSize, 4, 1,
                ColorUtility.withAlpha(0xFFFFFFFF, borderAlpha));
            graphics.blit(net.minecraft.client.renderer.RenderPipelines.GUI_TEXTURED, appIconId,
                badgeX + 2, badgeY + 2, 0.0F, 0.0F,
                iconDrawSize, iconDrawSize,
                APP_ICON_TEX_SIZE, APP_ICON_TEX_SIZE, APP_ICON_TEX_SIZE, APP_ICON_TEX_SIZE,
                (trackAlpha << 24) | 0x00FFFFFF);
        }

        int textX = bx + 48;
        int maxTextWidth = pw - 48 - 6;

        String titleStr = (playing ? "\u25B6 " : "\u23F8 ") + title;
        String artistStr = (!artist.isEmpty()) ? artist : "";
        // real time when known, no useless 0:00 / 0:00
        String timeStr = buildTimeText(pos, len, source);

        int titleColor = ColorUtility.withAlpha(playing ? 0xFFE0E0FF : 0xFF8080A0, trackAlpha);
        int artistColor = ColorUtility.withAlpha(0xFFA0A0BA, trackAlpha);
        int timeColor = ColorUtility.withAlpha(0xFF707090, trackAlpha);

        if (!artistStr.isEmpty()) {
            drawScrollingText(graphics, titleStr, textX, by + 5, maxTextWidth, titleColor, true);
            drawScrollingText(graphics, artistStr, textX, by + 17, maxTextWidth, artistColor, false);
            if (timeStr.isEmpty()) {
                // nothing to show, skip the row
            } else if (cachedTextWidth(timeStr) > maxTextWidth) {
                drawScrollingText(graphics, timeStr, textX, by + 29, maxTextWidth, timeColor, false);
            } else {
                HudRendererUtility.drawText(graphics, timeStr, textX, by + 29, timeColor, false);
            }
        } else {
            drawScrollingText(graphics, titleStr, textX, by + (timeStr.isEmpty() ? 14 : 9), maxTextWidth, titleColor, true);
            if (!timeStr.isEmpty()) {
                if (cachedTextWidth(timeStr) > maxTextWidth) {
                    drawScrollingText(graphics, timeStr, textX, by + 24, maxTextWidth, timeColor, false);
                } else {
                    HudRendererUtility.drawText(graphics, timeStr, textX, by + 24, timeColor, false);
                }
            }
        }

        if (len > 0) {
            float progress = Math.min(1f, (float) pos / (float) len);
            int barW = pw - 2;
            int filled = (int) (barW * progress);

            Render2DUtility.drawRect(graphics, bx + 1, by + ph - 2, pw - 2, 2, 0x15FFFFFF);
            if (filled > 0) {
                // bar pulses while playing, stays still when paused
                int barAlpha = 255;
                if (playing) {
                    double pulse = Math.sin(frameNow / 1_000_000_000.0 * Math.PI * 1.1) * 0.5 + 0.5;
                    barAlpha = (int) Math.round(205 + 50 * pulse);
                }
                Render2DUtility.drawRect(graphics, bx + 1, by + ph - 2, filled, 2,
                    ColorUtility.withAlpha(activeColor, barAlpha));
                int dotX = bx + Math.max(0, Math.min(pw - 4, filled - 2));
                Render2DUtility.drawRound(graphics, dotX, by + ph - 3, 3, 3, 1,
                    ColorUtility.withAlpha(0xFFFFFFFF, Math.round(150 * trackFade)));
            }
        }
    }
}
