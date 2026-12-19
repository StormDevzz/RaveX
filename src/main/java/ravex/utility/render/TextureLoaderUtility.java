package ravex.utility.render;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.FilterMode;
import com.mojang.blaze3d.textures.GpuSampler;
import net.minecraft.client.renderer.texture.AbstractTexture;
import ravex.mcwrapper.MinecraftWrapper;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.Identifier;
import ravex.RaveX;
import org.jetbrains.annotations.Nullable;

import java.io.InputStream;
import java.lang.reflect.Field;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;

public class TextureLoaderUtility {
    private static final Map<Identifier, AbstractTexture> loaded = new HashMap<>();
    private static boolean markerLoaded = false;

    private static final String NS = "ravex";
    private static final String GUI_PREFIX = "gui/";
    private static final String CLASSPATH_PREFIX = "/assets/ravex/textures/";

    private static final int ICON_SIZE = 64;
    private static final int MODULE_ICON_SIZE = 32;
    private static final String MODULES_SUBDIR = "modules/";

    private static final Map<String, Identifier> MODULE_ICONS = new HashMap<>();
    private static final HashSet<String> MODULE_ICON_MISSING = new HashSet<>();

    public static final Identifier SEARCH = id("search");
    public static final Identifier SEARCH_WHITE = id("search_white");
    public static final Identifier SETTINGS = id("settings");
    public static final Identifier SETTINGS_WHITE = id("settings_white");
    public static final Identifier CIRCLE = id("circle");
    public static final Identifier CIRCLE_WHITE = id("circle_white");
    public static final Identifier TRACK = id("track_white");
    public static final Identifier SWITCHER = id("switcher");
    public static final Identifier ARROW = id("arrow");
    private static final Identifier FALLBACK = id("misc");
    private static final Map<String, Identifier> CAT_IDS = new HashMap<>();
    private static final Map<String, Identifier> CAT_WHITE_IDS = new HashMap<>();

    public static final Identifier FEMBOY = Identifier.fromNamespaceAndPath(NS, "img/femboy");
    public static final Identifier WYPHER1 = Identifier.fromNamespaceAndPath(NS, "img/wypher1");
    public static final Identifier BOYKGUN = Identifier.fromNamespaceAndPath(NS, "img/boykgun");
    public static final Identifier CUTIE = Identifier.fromNamespaceAndPath(NS, "img/cutie");
    public static final Identifier KISS = Identifier.fromNamespaceAndPath(NS, "img/kiss");
    public static final Identifier LAYING = Identifier.fromNamespaceAndPath(NS, "img/laying");
    public static final Identifier LICKING = Identifier.fromNamespaceAndPath(NS, "img/licking");
    public static final Identifier PILLOW = Identifier.fromNamespaceAndPath(NS, "img/pillow");
    public static final Identifier CUTIEEEE = Identifier.fromNamespaceAndPath(NS, "img/cutieeee");
    public static final Identifier CUTIEMONSTER = Identifier.fromNamespaceAndPath(NS, "img/cutiemonster");
    public static final Identifier FURIK = Identifier.fromNamespaceAndPath(NS, "img/furik");
    public static final Identifier GODOFCODING = Identifier.fromNamespaceAndPath(NS, "img/godofcoding");

    public static final Identifier TERRYDAVIS = Identifier.fromNamespaceAndPath(NS, "img/terrydavis");
    public static final Identifier MARKER = Identifier.fromNamespaceAndPath(NS, "wp_marker");
    public static final Identifier CAPTURE = Identifier.fromNamespaceAndPath(NS, "capture");
    public static final Identifier CAPTURE_ALPHA = Identifier.fromNamespaceAndPath(NS, "capture_alpha");
    public static final Identifier FIREFLY = Identifier.fromNamespaceAndPath(NS, "firefly");
    public static final Identifier SOLID_CIRCLE = Identifier.fromNamespaceAndPath(NS, "solid_circle");
    public static final Identifier ENABLE = Identifier.fromNamespaceAndPath(NS, "enable");
    public static final Identifier DISABLE = Identifier.fromNamespaceAndPath(NS, "disable");

    public static final Identifier HUD_COORDS = hudId("coords");
    public static final Identifier HUD_TPS = hudId("tps");
    public static final Identifier HUD_INDICATORS = hudId("indicators");
    public static final Identifier HUD_CURRENCY = hudId("currency");
    public static final Identifier HUD_MEDIA = hudId("media");
    public static final Identifier HUD_COOLDOWN = hudId("cooldown");
    public static final Identifier HUD_INVENTORY = hudId("inventory");
    public static final Identifier HUD_CHAT = hudId("chat");
    public static final Identifier HUD_SERVERBRAND = hudId("serverbrand");
    public static final Identifier HUD_WAYPOINT = hudId("waypoint");
    public static final Identifier HUD_FPS = hudId("fps");
    public static final Identifier HUD_ARRAYLIST = hudId("arraylist");

    public static final Identifier HUD_COORDS_WHITE = hudWhiteId("coords");
    public static final Identifier HUD_TPS_WHITE = hudWhiteId("tps");
    public static final Identifier HUD_INDICATORS_WHITE = hudWhiteId("indicators");
    public static final Identifier HUD_CURRENCY_WHITE = hudWhiteId("currency");
    public static final Identifier HUD_MEDIA_WHITE = hudWhiteId("media");
    public static final Identifier HUD_COOLDOWN_WHITE = hudWhiteId("cooldown");
    public static final Identifier HUD_INVENTORY_WHITE = hudWhiteId("inventory");
    public static final Identifier HUD_CHAT_WHITE = hudWhiteId("chat");
    public static final Identifier HUD_SERVERBRAND_WHITE = hudWhiteId("serverbrand");
    public static final Identifier HUD_WAYPOINT_WHITE = hudWhiteId("waypoint");
    public static final Identifier HUD_FPS_WHITE = hudWhiteId("fps");
    public static final Identifier HUD_ARRAYLIST_WHITE = hudWhiteId("arraylist");

    static {
        for (String cat : new String[]{"Combat","Render","Player","Movement","Misc","World","Client","HUD","Custom"}) {
            String name = cat.toLowerCase();
            CAT_IDS.put(cat, id(name));
            CAT_WHITE_IDS.put(cat, id(name + "_white"));
        }
    }

    private static Identifier id(String name) {
        return Identifier.fromNamespaceAndPath(NS, GUI_PREFIX + name);
    }

    private static Identifier hudId(String name) {
        return Identifier.fromNamespaceAndPath(NS, "hud/" + name);
    }

    private static Identifier hudWhiteId(String name) {
        return Identifier.fromNamespaceAndPath(NS, "hud_white/" + name);
    }

    private static NativeImage downscaleTo(NativeImage image, int maxDim) {
        int sw = image.getWidth();
        int sh = image.getHeight();
        if (sw <= maxDim && sh <= maxDim) return image;
        float scale = Math.min((float) maxDim / sw, (float) maxDim / sh);
        int tw = Math.max(1, Math.round(sw * scale));
        int th = Math.max(1, Math.round(sh * scale));
        NativeImage dst = new NativeImage(tw, th, false);

        for (int dy = 0; dy < th; dy++) {
            int sy0 = dy * sh / th;
            int sy1 = Math.max(sy0 + 1, Math.min(sh, (dy + 1) * sh / th));
            for (int dx = 0; dx < tw; dx++) {
                int sx0 = dx * sw / tw;
                int sx1 = Math.max(sx0 + 1, Math.min(sw, (dx + 1) * sw / tw));

                long sumA = 0, sumR = 0, sumG = 0, sumB = 0;
                int count = 0;
                for (int sy = sy0; sy < sy1; sy++) {
                    for (int sx = sx0; sx < sx1; sx++) {
                        int px = image.getPixel(sx, sy);
                        int a = (px >>> 24) & 0xFF;
                        int r = (px >>> 16) & 0xFF;
                        int g = (px >>> 8) & 0xFF;
                        int b = px & 0xFF;
                        sumA += a;
                        sumR += (long) r * a;
                        sumG += (long) g * a;
                        sumB += (long) b * a;
                        count++;
                    }
                }
                int outA = count > 0 ? (int) Math.min(255, Math.round(sumA / (double) count)) : 0;
                if (outA == 0 || sumA == 0) {
                    dst.setPixel(dx, dy, 0);
                } else {
                    int outR = (int) Math.min(255, Math.round(sumR / (double) sumA));
                    int outG = (int) Math.min(255, Math.round(sumG / (double) sumA));
                    int outB = (int) Math.min(255, Math.round(sumB / (double) sumA));
                    dst.setPixel(dx, dy, (outA << 24) | (outR << 16) | (outG << 8) | outB);
                }
            }
        }

        image.close();
        return dst;
    }

    private static NativeImage removeBackground(NativeImage image, String name) {
        if ("boykgun".equals(name) || "cutie".equals(name)) {
            return removeWhiteBackground(image);
        }
        return removeBackground(image);
    }

    private static NativeImage removeWhiteBackground(NativeImage image) {
        int w = image.getWidth();
        int h = image.getHeight();
        if (w <= 0 || h <= 0) return image;
        int threshold = 230;
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                int rgba = image.getPixel(x, y);
                if (((rgba >> 24) & 0xFF) > 0) {
                    int r = (rgba >> 16) & 0xFF;
                    int g = (rgba >> 8) & 0xFF;
                    int b = rgba & 0xFF;
                    if (r >= threshold && g >= threshold && b >= threshold) {
                        image.setPixel(x, y, 0);
                    }
                }
            }
        }
        return image;
    }

    private static NativeImage removeBackground(NativeImage image) {
        int w = image.getWidth();
        int h = image.getHeight();
        if (w <= 0 || h <= 0) return image;

        int bgR = 255, bgG = 255, bgB = 255;
        int sampleSize = Math.min(5, Math.min(w / 2, h / 2));
        int totalR = 0, totalG = 0, totalB = 0, samples = 0;
        int[][] corners = {{0, 0}, {w - 1, 0}, {0, h - 1}, {w - 1, h - 1}};
        for (int[] corner : corners) {
            int cx = corner[0], cy = corner[1];
            int sx = cx == 0 ? 0 : w - sampleSize;
            int sy = cy == 0 ? 0 : h - sampleSize;
            for (int x = sx; x < sx + sampleSize; x++) {
                for (int y = sy; y < sy + sampleSize; y++) {
                    int c = image.getPixel(x, y);
                    if (((c >> 24) & 0xFF) > 0) {
                        totalR += (c >> 16) & 0xFF;
                        totalG += (c >> 8) & 0xFF;
                        totalB += c & 0xFF;
                        samples++;
                    }
                }
            }
        }
        if (samples > 0) {
            bgR = totalR / samples;
            bgG = totalG / samples;
            bgB = totalB / samples;
        }

        int tolerance = 40;
        boolean[][] bg = new boolean[w][h];
        java.util.ArrayDeque<int[]> queue = new java.util.ArrayDeque<>();

        for (int x = 0; x < w; x++) {
            for (int y : new int[]{0, h - 1}) {
                if (!bg[x][y] && isClose(image.getPixel(x, y), bgR, bgG, bgB, tolerance)) {
                    bg[x][y] = true;
                    queue.addLast(new int[]{x, y});
                }
            }
        }
        for (int y = 0; y < h; y++) {
            for (int x : new int[]{0, w - 1}) {
                if (!bg[x][y] && isClose(image.getPixel(x, y), bgR, bgG, bgB, tolerance)) {
                    bg[x][y] = true;
                    queue.addLast(new int[]{x, y});
                }
            }
        }

        while (!queue.isEmpty()) {
            int[] p = queue.removeFirst();
            int px = p[0], py = p[1];
            for (int dx = -1; dx <= 1; dx++) {
                for (int dy = -1; dy <= 1; dy++) {
                    if (dx == 0 && dy == 0) continue;
                    int nx = px + dx, ny = py + dy;
                    if (nx < 0 || nx >= w || ny < 0 || ny >= h || bg[nx][ny]) continue;
                    if (isClose(image.getPixel(nx, ny), bgR, bgG, bgB, tolerance)) {
                        bg[nx][ny] = true;
                        queue.addLast(new int[]{nx, ny});
                    }
                }
            }
        }

        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                if (bg[x][y]) {
                    image.setPixel(x, y, 0);
                }
            }
        }
        return image;
    }

    private static boolean isClose(int rgba, int bgR, int bgG, int bgB, int tolerance) {
        int a = (rgba >> 24) & 0xFF;
        if (a == 0) return false;
        int r = (rgba >> 16) & 0xFF;
        int g = (rgba >> 8) & 0xFF;
        int b = rgba & 0xFF;
        return Math.abs(r - bgR) <= tolerance
            && Math.abs(g - bgG) <= tolerance
            && Math.abs(b - bgB) <= tolerance;
    }

    @Nullable public static Identifier getCategoryTexture(String cat) {
        if ("Custom".equals(cat)) cat = "Misc";
        Identifier id = CAT_IDS.get(cat);
        if (ensureLoaded(id, cat.toLowerCase())) return id;
        if (ensureLoaded(FALLBACK, "misc")) return FALLBACK;
        return null;
    }

    @Nullable public static Identifier getSearchTexture() {
        return ensureLoaded(SEARCH, "search") ? SEARCH : null;
    }

    @Nullable public static Identifier getSettingsTexture() {
        return ensureLoaded(SETTINGS, "settings") ? SETTINGS : null;
    }

    public static final Identifier PALETTE = Identifier.fromNamespaceAndPath(NS, "hud/palette");

    @Nullable public static Identifier getPaletteTexture() {
        if (loaded.containsKey(PALETTE)) return PALETTE;
        String resourcePath = "/assets/ravex/textures/hud/palette.png";
        try (InputStream stream = TextureLoaderUtility.class.getResourceAsStream(resourcePath)) {
            if (stream == null) {
                RaveX.LOGGER.warn("[TextureLoaderUtility] Palette icon not found: {}", resourcePath);
                return null;
            }
            NativeImage image = NativeImage.read(stream);
            for (int y = 0; y < image.getHeight(); y++) {
                for (int x = 0; x < image.getWidth(); x++) {
                    int rgba = image.getPixel(x, y);
                    int a = (rgba >>> 24) & 0xFF;
                    image.setPixel(x, y, (a << 24) | 0x00FFFFFF);
                }
            }
            image = downscaleTo(image, ICON_SIZE);
            AbstractTexture tex = createLinearTexture(image);
            MinecraftWrapper.getWrapper().getTextureManager().register(PALETTE, tex);
            loaded.put(PALETTE, tex);
            return PALETTE;
        } catch (Exception e) {
            RaveX.LOGGER.warn("[TextureLoaderUtility] Failed to load palette icon: {}", e.getMessage());
            return null;
        }
    }

    @Nullable public static Identifier getSettingsWhiteTexture() {
        if (!loaded.containsKey(SETTINGS_WHITE)) {
            if (!ensureLoaded(SETTINGS, "settings")) return null;
            try (InputStream stream = TextureLoaderUtility.class.getResourceAsStream(CLASSPATH_PREFIX + "settings.png")) {
                if (stream == null) return null;
                NativeImage image = NativeImage.read(stream);
                for (int y = 0; y < image.getHeight(); y++) {
                    for (int x = 0; x < image.getWidth(); x++) {
                        int rgba = image.getPixel(x, y);
                        int a = (rgba >> 24) & 0xFF;
                        image.setPixel(x, y, (a << 24) | 0xFFFFFF);
                    }
                }
                image = downscaleTo(image, ICON_SIZE);
                AbstractTexture tex = createLinearTexture(image);
                MinecraftWrapper.getWrapper().getTextureManager().register(SETTINGS_WHITE, tex);
                loaded.put(SETTINGS_WHITE, tex);
            } catch (Exception e) {
                RaveX.LOGGER.warn("[TextureLoaderUtility] Failed to load white settings: {}", e.getMessage());
                return null;
            }
        }
        return SETTINGS_WHITE;
    }

    @Nullable public static Identifier getCategoryTextureWhite(String cat) {
        if ("Custom".equals(cat)) cat = "Misc";
        Identifier whiteId = CAT_WHITE_IDS.get(cat);
        if (whiteId == null) return getCategoryTexture(cat);
        if (loaded.containsKey(whiteId)) return whiteId;
        Identifier originalId = CAT_IDS.get(cat);
        if (!ensureLoaded(originalId, cat.toLowerCase())) return null;
        Identifier result = makeWhiteCopy(originalId, whiteId, cat.toLowerCase());
        return result != null ? result : originalId;
    }

    @Nullable public static Identifier getSearchWhiteTexture() {
        if (loaded.containsKey(SEARCH_WHITE)) return SEARCH_WHITE;
        if (!ensureLoaded(SEARCH, "search")) return null;
        Identifier result = makeWhiteCopy(SEARCH, SEARCH_WHITE, "search");
        return result != null ? result : SEARCH;
    }

    @Nullable private static Identifier makeWhiteCopy(Identifier sourceId, Identifier targetId, String name) {
        try (InputStream stream = TextureLoaderUtility.class.getResourceAsStream(CLASSPATH_PREFIX + name + ".png")) {
            if (stream == null) return null;
            NativeImage image = NativeImage.read(stream);
            for (int y = 0; y < image.getHeight(); y++) {
                for (int x = 0; x < image.getWidth(); x++) {
                    int rgba = image.getPixel(x, y);
                    int a = (rgba >> 24) & 0xFF;
                    image.setPixel(x, y, (a << 24) | 0xFFFFFF);
                }
            }
            image = downscaleTo(image, ICON_SIZE);
            AbstractTexture tex = createLinearTexture(image);
            MinecraftWrapper.getWrapper().getTextureManager().register(targetId, tex);
            loaded.put(targetId, tex);
            return targetId;
        } catch (Exception e) {
            RaveX.LOGGER.warn("[TextureLoaderUtility] Failed to load white {}: {}", name, e.getMessage());
            return null;
        }
    }

    @Nullable public static Identifier getCircleWhiteTexture() {
        if (!loaded.containsKey(CIRCLE_WHITE)) {
            if (!ensureLoaded(CIRCLE, "circle")) return null;
            try (InputStream stream = TextureLoaderUtility.class.getResourceAsStream(CLASSPATH_PREFIX + "circle.png")) {
                if (stream == null) return null;
                NativeImage image = NativeImage.read(stream);
                for (int y = 0; y < image.getHeight(); y++) {
                    for (int x = 0; x < image.getWidth(); x++) {
                        int rgba = image.getPixel(x, y);
                        int a = (rgba >> 24) & 0xFF;
                        image.setPixel(x, y, (a << 24) | 0xFFFFFF);
                    }
                }
                image = downscaleTo(image, ICON_SIZE);
                AbstractTexture tex = createLinearTexture(image);
                MinecraftWrapper.getWrapper().getTextureManager().register(CIRCLE_WHITE, tex);
                loaded.put(CIRCLE_WHITE, tex);
            } catch (Exception e) {
                RaveX.LOGGER.warn("[TextureLoaderUtility] Failed to load white circle: {}", e.getMessage());
                return null;
            }
        }
        return CIRCLE_WHITE;
    }

    @Nullable public static Identifier getCaptureAlphaTexture() {
        if (!loaded.containsKey(CAPTURE_ALPHA)) {
            if (!ensureLoaded(CAPTURE, "capture")) return null;
            try (InputStream stream = TextureLoaderUtility.class.getResourceAsStream(CLASSPATH_PREFIX + "capture.png")) {
                if (stream == null) return null;
                NativeImage image = NativeImage.read(stream);
                for (int y = 0; y < image.getHeight(); y++) {
                    for (int x = 0; x < image.getWidth(); x++) {
                        int rgba = image.getPixel(x, y);
                        int r = rgba & 0xFF;
                        int g = (rgba >> 8) & 0xFF;
                        int b = (rgba >> 16) & 0xFF;
                        int brightness = (r + g + b) / 3;
                        int a = brightness < 10 ? 0 : Math.min(255, brightness * 2);
                        image.setPixel(x, y, (a << 24) | (b << 16) | (g << 8) | r);
                    }
                }
                AbstractTexture tex = createLinearTexture(image);
                MinecraftWrapper.getWrapper().getTextureManager().register(CAPTURE_ALPHA, tex);
                loaded.put(CAPTURE_ALPHA, tex);
            } catch (Exception e) {
                RaveX.LOGGER.warn("[TextureLoaderUtility] Failed to load capture alpha: {}", e.getMessage());
                return null;
            }
        }
        return CAPTURE_ALPHA;
    }

    public static Identifier getTrackWhiteTexture() {
        if (!loaded.containsKey(TRACK)) {
            int w = 34;
            int h = 16;
            NativeImage image = new NativeImage(w, h, true);
            float r = h / 2.0f;
            for (int y = 0; y < h; y++) {
                for (int x = 0; x < w; x++) {
                    float px = x + 0.5f;
                    float py = y + 0.5f;
                    float cx = Math.max(r, Math.min(w - r, px));
                    float cy = Math.max(r, Math.min(h - r, py));
                    float dx = px - cx;
                    float dy = py - cy;
                    float dist = (float) Math.sqrt(dx * dx + dy * dy) - r;
                    float alpha = Math.max(0, Math.min(1, 0.5f - dist));
                    int a = Math.round(alpha * 255);
                    image.setPixel(x, y, a > 0 ? ((a << 24) | 0xFFFFFF) : 0);
                }
            }
            AbstractTexture tex = createLinearTexture(image);
            MinecraftWrapper.getWrapper().getTextureManager().register(TRACK, tex);
            loaded.put(TRACK, tex);
        }
        return TRACK;
    }

    public static Identifier getSolidCircleTexture() {
        if (!loaded.containsKey(SOLID_CIRCLE)) {
            int size = 64;
            NativeImage image = new NativeImage(size, size, true);
            float cx = size / 2.0f;
            float cy = size / 2.0f;
            float r = size / 2.0f - 1.0f;
            float r2 = r * r;
            for (int y = 0; y < size; y++) {
                for (int x = 0; x < size; x++) {
                    float dx = x + 0.5f - cx;
                    float dy = y + 0.5f - cy;
                    float d2 = dx * dx + dy * dy;
                    if (d2 <= r2) {
                        float dist = (float) Math.sqrt(d2);
                        float delta = r - dist;
                        int alpha = Math.max(0, Math.min(255, Math.round(Math.clamp(delta * 2.0f, 0.0f, 1.0f) * 255)));
                        image.setPixel(x, y, alpha > 0 ? ((alpha << 24) | 0xFFFFFF) : 0);
                    } else {
                        image.setPixel(x, y, 0);
                    }
                }
            }
            AbstractTexture tex = createLinearTexture(image);
            MinecraftWrapper.getWrapper().getTextureManager().register(SOLID_CIRCLE, tex);
            loaded.put(SOLID_CIRCLE, tex);
        }
        return SOLID_CIRCLE;
    }

    @Nullable public static Identifier getSwitcherTexture() {
        if (!loaded.containsKey(SWITCHER)) {
            try (InputStream stream = TextureLoaderUtility.class.getResourceAsStream(CLASSPATH_PREFIX + "switcher.png")) {
                if (stream == null) {
                    RaveX.LOGGER.warn("[TextureLoaderUtility] Switcher texture not found");
                    return null;
                }
                NativeImage image = NativeImage.read(stream);
                for (int y = 0; y < image.getHeight(); y++) {
                    for (int x = 0; x < image.getWidth(); x++) {
                        int rgba = image.getPixel(x, y);
                        int a = (rgba >> 24) & 0xFF;
                        int r = (rgba >> 16) & 0xFF;
                        int g = (rgba >> 8) & 0xFF;
                        int b = rgba & 0xFF;
                        if (r > 200 && g > 200 && b > 200) {
                            image.setPixel(x, y, 0);
                        } else {
                            image.setPixel(x, y, (a << 24) | 0x808080);
                        }
                    }
                }
                image = downscaleTo(image, ICON_SIZE);
                AbstractTexture tex = createLinearTexture(image);
                MinecraftWrapper.getWrapper().getTextureManager().register(SWITCHER, tex);
                loaded.put(SWITCHER, tex);
            } catch (Exception e) {
                RaveX.LOGGER.warn("[TextureLoaderUtility] Failed to load switcher: {}", e.getMessage());
                return null;
            }
        }
        return SWITCHER;
    }

    private static Identifier tintedParticleId(String name) {
        return Identifier.fromNamespaceAndPath(NS, "tinted/" + name.toLowerCase());
    }

    private static final class ParticleBase {
        final int width;
        final int height;
        final int[] pixels;

        ParticleBase(int width, int height, int[] pixels) {
            this.width = width;
            this.height = height;
            this.pixels = pixels;
        }
    }

    private static final Map<String, ParticleBase> PARTICLE_BASES = new HashMap<>();
    private static final Map<Identifier, Integer> lastTintedColor = new HashMap<>();

    @Nullable private static ParticleBase getParticleBase(String name) {
        ParticleBase cached = PARTICLE_BASES.get(name);
        if (cached != null) return cached;
        String resPath = "/assets/ravex/particles/" + name + ".png";
        try (InputStream stream = TextureLoaderUtility.class.getResourceAsStream(resPath)) {
            if (stream == null) {
                RaveX.LOGGER.warn("[TextureLoaderUtility] Particle stream NULL: {}", resPath);
                return null;
            }
            NativeImage image = NativeImage.read(stream);
            try {
                int w = image.getWidth();
                int h = image.getHeight();
                int[] pixels = new int[w * h];
                for (int y = 0; y < h; y++) {
                    for (int x = 0; x < w; x++) {
                        pixels[y * w + x] = image.getPixel(x, y);
                    }
                }
                ParticleBase base = new ParticleBase(w, h, pixels);
                PARTICLE_BASES.put(name, base);
                return base;
            } finally {
                image.close();
            }
        } catch (Exception e) {
            RaveX.LOGGER.warn("[TextureLoaderUtility] Failed to load particle base {}: {}", name, e.getMessage());
            return null;
        }
    }

    private static void releaseTexture(Identifier id) {
        AbstractTexture old = loaded.remove(id);
        lastTintedColor.remove(id);
        if (old != null) {
            try {
                if (old instanceof AutoCloseable closeable) {
                    closeable.close();
                }
            } catch (Exception e) {
                RaveX.LOGGER.debug("[TextureLoaderUtility] Failed to release texture {}: {}", id, e.getMessage());
            }
        }
    }

    @Nullable public static Identifier getParticleTexture(String name, int color) {
        name = name.toLowerCase();
        if ("snow".equals(name)) name = "snowflake";
        Identifier tintedId = tintedParticleId(name);
        if (loaded.containsKey(tintedId) && lastTintedColor.getOrDefault(tintedId, -1) == color) {
            return tintedId;
        }

        ParticleBase base = getParticleBase(name);
        if (base == null) {
            Identifier baseId = Identifier.fromNamespaceAndPath(NS, "particles/" + name);
            if (loaded.containsKey(baseId)) return baseId;
            return null;
        }

        try {
            NativeImage image = new NativeImage(base.width, base.height, false);
            int cR = (color >> 16) & 0xFF;
            int cG = (color >> 8) & 0xFF;
            int cB = color & 0xFF;
            for (int y = 0; y < base.height; y++) {
                for (int x = 0; x < base.width; x++) {
                    int rgba = base.pixels[y * base.width + x];
                    int a = (rgba >> 24) & 0xFF;
                    image.setPixel(x, y, (a << 24) | (cR << 16) | (cG << 8) | cB);
                }
            }
            AbstractTexture tex = createLinearTexture(image);
            releaseTexture(tintedId);
            MinecraftWrapper.getWrapper().getTextureManager().register(tintedId, tex);
            loaded.put(tintedId, tex);
            lastTintedColor.put(tintedId, color);
            return tintedId;
        } catch (Exception e) {
            RaveX.LOGGER.warn("[TextureLoaderUtility] Failed to tint particle {}: {}", name, e.getMessage());
            Identifier baseId = Identifier.fromNamespaceAndPath(NS, "particles/" + name);
            if (loaded.containsKey(baseId)) return baseId;
            return null;
        }
    }

    public static void preloadAll() {
        ensureLoaded(SEARCH, "search");
        ensureLoaded(SETTINGS, "settings");
        getSettingsWhiteTexture();
        getCircleWhiteTexture();
        getSearchWhiteTexture();
        getTrackWhiteTexture();
        getSwitcherTexture();
        for (Map.Entry<String, Identifier> e : CAT_IDS.entrySet()) {
            if ("Custom".equals(e.getKey())) continue;
            ensureLoaded(e.getValue(), e.getKey().toLowerCase());
            getCategoryTextureWhite(e.getKey());
        }
        ensureLoaded(FEMBOY, "femboy");
        ensureLoaded(WYPHER1, "wypher1");
        ensureLoaded(BOYKGUN, "boykgun");
        ensureLoaded(CUTIE, "cutie");
        ensureLoaded(KISS, "kiss");
        ensureLoaded(LAYING, "laying");
        ensureLoaded(LICKING, "licking");
        ensureLoaded(PILLOW, "pillow");
        ensureLoaded(CUTIEEEE, "cutieeee");
        ensureLoaded(CUTIEMONSTER, "cutiemonster");
        ensureLoaded(FURIK, "furik");
        ensureLoaded(GODOFCODING, "godofcoding");
        ensureLoaded(TERRYDAVIS, "terrydavis");
        ensureLoaded3D(CAPTURE, "capture");
        ensureLoaded3D(FIREFLY, "firefly");
        ensureLoaded3D(ENABLE, "enable");
        ensureLoaded3D(DISABLE, "disable");
        getSolidCircleTexture();
        try (InputStream stream = TextureLoaderUtility.class.getResourceAsStream("/assets/ravex/textures/marker.png")) {
            if (stream != null) {
                NativeImage image = NativeImage.read(stream);
                AbstractTexture tex = createLinearTexture(image);
                MinecraftWrapper.getWrapper().getTextureManager().register(MARKER, tex);
                loaded.put(MARKER, tex);
            }
        } catch (Exception e) {
            RaveX.LOGGER.warn("[TextureLoaderUtility] Failed to load marker: {}", e.getMessage());
        }

        for (String hudName : new String[]{"coords", "tps", "indicators", "currency", "media", "cooldown", "inventory", "chat", "serverbrand", "waypoint", "fps", "arraylist", "speedometer"}) {
            getHudIconWhite(hudName);
        }
        getPotionIcon();
        getUserIcon();
        getClockIcon();

        try {
            Render2DUtility.prewarmGuiShapes();
            for (ravex.modules.Module m : ravex.manager.ModuleManager.INSTANCE.getModules()) {
                getModuleIcon(m.getName());
            }
            ravex.manager.LayoutManager.INSTANCE.load();
            ravex.gui.clickgui.ClickGUI.getOrCreate();
        } catch (Throwable ignored) {}
    }

    public static Identifier getMarkerTexture(int color) {
        Identifier tintedId = Identifier.fromNamespaceAndPath(NS, "wp_marker_tinted");
        if (loaded.containsKey(tintedId) && lastTintedColor.getOrDefault(tintedId, -1) == color) {
            return tintedId;
        }

        if (!loaded.containsKey(MARKER)) {
            try (InputStream stream = TextureLoaderUtility.class.getResourceAsStream("/assets/ravex/textures/marker.png")) {
                if (stream != null) {
                    NativeImage image = NativeImage.read(stream);
                    AbstractTexture tex = createLinearTexture(image);
                    MinecraftWrapper.getWrapper().getTextureManager().register(MARKER, tex);
                    loaded.put(MARKER, tex);
                }
            } catch (Exception e) {
                RaveX.LOGGER.warn("[TextureLoaderUtility] Failed to load marker base: {}", e.getMessage());
            }
        }

        try (InputStream stream = TextureLoaderUtility.class.getResourceAsStream("/assets/ravex/textures/marker.png")) {
            if (stream == null) return MARKER;
            NativeImage image = NativeImage.read(stream);
            int cR = (color >> 16) & 0xFF;
            int cG = (color >> 8) & 0xFF;
            int cB = color & 0xFF;
            for (int y = 0; y < image.getHeight(); y++) {
                for (int x = 0; x < image.getWidth(); x++) {
                    int rgba = image.getPixel(x, y);
                    int a = (rgba >> 24) & 0xFF;
                    image.setPixel(x, y, (a << 24) | (cR << 16) | (cG << 8) | cB);
                }
            }
            AbstractTexture tex = createLinearTexture(image);
            MinecraftWrapper.getWrapper().getTextureManager().register(tintedId, tex);
            loaded.put(tintedId, tex);
            lastTintedColor.put(tintedId, color);
            return tintedId;
        } catch (Exception e) {
            RaveX.LOGGER.warn("[TextureLoaderUtility] Failed to tint marker: {}", e.getMessage());
            return MARKER;
        }
    }

    @Nullable public static Identifier getModuleIcon(String moduleKey) {
        if (MODULE_ICON_MISSING.contains(moduleKey)) return null;
        Identifier cached = MODULE_ICONS.get(moduleKey);
        if (cached != null) return cached;
        String fileName = moduleKey.toLowerCase().replaceAll("[^a-z0-9/._-]", "");
        if (fileName.isEmpty()) {
            MODULE_ICON_MISSING.add(moduleKey);
            return null;
        }
        Identifier id = Identifier.fromNamespaceAndPath(NS, GUI_PREFIX + MODULES_SUBDIR + fileName);
        if (ensureModuleIcon(id, fileName)) {
            MODULE_ICONS.put(moduleKey, id);
            return id;
        }
        MODULE_ICON_MISSING.add(moduleKey);
        return null;
    }

    @Nullable public static Identifier getHudIcon(String name) {
        Identifier id = hudId(name);
        if (loaded.containsKey(id)) return id;
        if (ensureHudIcon(id, name)) return id;
        return null;
    }

    @Nullable public static Identifier getHudIconWhite(String name) {
        Identifier colored = getHudIcon(name);
        if (colored == null) return null;
        Identifier whiteId = Identifier.fromNamespaceAndPath(NS, "hud_white/" + name);
        if (loaded.containsKey(whiteId)) return whiteId;
        Identifier result = makeWhiteCopy(colored, whiteId, "hud/" + name);
        return result != null ? result : colored;
    }

    private static boolean ensureHudIcon(Identifier id, String name) {
        if (loaded.containsKey(id)) return true;
        String resourcePath = "/assets/ravex/textures/hud/" + name + ".png";
        try (InputStream stream = TextureLoaderUtility.class.getResourceAsStream(resourcePath)) {
            if (stream == null) {
                RaveX.LOGGER.warn("[TextureLoaderUtility] HUD icon not found: {}", resourcePath);
                return false;
            }
            NativeImage image = NativeImage.read(stream);
            image = downscaleTo(image, ICON_SIZE);
            AbstractTexture tex = createLinearTexture(image);
            MinecraftWrapper.getWrapper().getTextureManager().register(id, tex);
            loaded.put(id, tex);
            return true;
        } catch (Exception e) {
            RaveX.LOGGER.warn("[TextureLoaderUtility] Failed to load HUD icon {}: {}", name, e.getMessage());
            return false;
        }
    }

    private static boolean ensureModuleIcon(Identifier guiId, String fileName) {
        if (loaded.containsKey(guiId)) return true;
        String resourcePath = CLASSPATH_PREFIX + MODULES_SUBDIR + fileName + ".png";
        try (InputStream stream = TextureLoaderUtility.class.getResourceAsStream(resourcePath)) {
            if (stream == null) return false;
            NativeImage image = NativeImage.read(stream);
            removeBackground(image);
            image = downscaleTo(image, MODULE_ICON_SIZE);
            AbstractTexture tex = createLinearTexture(image);
            MinecraftWrapper.getWrapper().getTextureManager().register(guiId, tex);
            loaded.put(guiId, tex);
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    private static boolean ensureLoaded(Identifier guiId, String name) {
        if (loaded.containsKey(guiId)) return true;

        String resourcePath;
        if (guiId.getPath().startsWith("companion/") || guiId.getPath().startsWith("img/") || guiId.getPath().startsWith("particles/")) {
            resourcePath = "/assets/ravex/" + guiId.getPath() + ".png";
        } else {
            resourcePath = CLASSPATH_PREFIX + name + ".png";
        }

        try (InputStream stream = TextureLoaderUtility.class.getResourceAsStream(resourcePath)) {
            if (stream == null) {
                RaveX.LOGGER.warn("[TextureLoaderUtility] Resource not found on classpath: {}", resourcePath);
                return false;
            }
            NativeImage image = NativeImage.read(stream);
            boolean isImage = guiId.getPath().startsWith("img/");
            if (isImage) {
                removeBackground(image, name);
            } else {
                image = downscaleTo(image, ICON_SIZE);
            }
            AbstractTexture tex = createLinearTexture(image);
            MinecraftWrapper.getWrapper().getTextureManager().register(guiId, tex);
            loaded.put(guiId, tex);
            return true;
        } catch (Exception e) {
            RaveX.LOGGER.warn("[TextureLoaderUtility] Failed to load {}: {}", guiId, e.getMessage());
            return false;
        }
    }

    private static boolean ensureLoaded3D(Identifier guiId, String name) {
        if (loaded.containsKey(guiId)) return true;
        String resourcePath = CLASSPATH_PREFIX + name + ".png";
        try (InputStream stream = TextureLoaderUtility.class.getResourceAsStream(resourcePath)) {
            if (stream == null) {
                RaveX.LOGGER.warn("[TextureLoaderUtility] 3D Resource not found: {}", resourcePath);
                return false;
            }
            NativeImage image;
            if (name.equals("firefly")) {
                int width = 64;
                int height = 64;
                image = new NativeImage(width, height, true);
                float centerX = width / 2.0f;
                float centerY = height / 2.0f;
                float maxRadius = width / 2.0f;

                for (int y = 0; y < height; y++) {
                    for (int x = 0; x < width; x++) {
                        float dx = x - centerX + 0.5f;
                        float dy = y - centerY + 0.5f;
                        float dist = (float) Math.sqrt(dx * dx + dy * dy);

                        float factor = dist / maxRadius;
                        int alpha = 0;
                        if (factor < 1.0f) {
                            alpha = (int) (255.0f * Math.exp(-3.5f * factor * factor));
                            if (alpha < 0) alpha = 0;
                            if (alpha > 255) alpha = 255;
                        }
                        image.setPixel(x, y, (alpha << 24) | 0xFFFFFF);
                    }
                }
            } else {
                image = NativeImage.read(stream);
            }
            AbstractTexture tex = createLinearTexture(image);
            MinecraftWrapper.getWrapper().getTextureManager().register(guiId, tex);
            loaded.put(guiId, tex);
            return true;
        } catch (Exception e) {
            RaveX.LOGGER.warn("[TextureLoaderUtility] Failed to load 3D {}: {}", guiId, e.getMessage());
            return false;
        }
    }

    private static Field cachedSamplerField = null;
    private static boolean samplerFieldResolved = false;

    private static void applySampler(AbstractTexture tex, FilterMode filterMode) {
        try {
            if (!samplerFieldResolved) {
                samplerFieldResolved = true;
                for (Field f : AbstractTexture.class.getDeclaredFields()) {
                    if (GpuSampler.class.isAssignableFrom(f.getType())) {
                        f.setAccessible(true);
                        cachedSamplerField = f;
                        break;
                    }
                }
            }
            if (cachedSamplerField != null) {
                GpuSampler sampler = RenderSystem.getSamplerCache().getClampToEdge(filterMode);
                cachedSamplerField.set(tex, sampler);
            }
        } catch (Exception e) {
            RaveX.LOGGER.warn("[TextureLoaderUtility] Failed to set sampler: {}", e.getMessage());
        }
    }

    private static AbstractTexture createNearestTexture(NativeImage image) {
        DynamicTexture tex = new DynamicTexture(() -> "nearest_icon", image);
        applySampler(tex, FilterMode.NEAREST);
        return tex;
    }

    public static final Identifier POTION_FLASK_ICON = Identifier.fromNamespaceAndPath(NS, "hud_white/potion_flask");
    public static final Identifier USER_HUD_ICON = Identifier.fromNamespaceAndPath(NS, "hud_white/user_hud");
    public static final Identifier CLOCK_HUD_ICON = Identifier.fromNamespaceAndPath(NS, "hud_white/clock_hud");

    private static final Map<String, Identifier> CRISP_ICON_CACHE = new HashMap<>();
    private static final Map<String, byte[]> CRISP_ALPHA_SOURCES = new HashMap<>();
    private static final Map<String, int[]> CRISP_SOURCE_DIMS = new HashMap<>();
    private static final HashSet<String> CRISP_SOURCE_MISSING = new HashSet<>();

    private static float sdfSeg(float px, float py, float ax, float ay, float bx, float by) {
        float dx = bx - ax, dy = by - ay;
        float lenSq = dx * dx + dy * dy;
        float t = lenSq < 1e-5f ? 0f : Math.max(0f, Math.min(1f, ((px - ax) * dx + (py - ay) * dy) / lenSq));
        float ex = px - (ax + t * dx), ey = py - (ay + t * dy);
        return (float) Math.sqrt(ex * ex + ey * ey);
    }

    private static float sdfRoundRect(float px, float py, float cx, float cy, float hw, float hh, float r) {
        float qx = Math.abs(px - cx) - (hw - r);
        float qy = Math.abs(py - cy) - (hh - r);
        float ox = Math.max(qx, 0f), oy = Math.max(qy, 0f);
        return (float) Math.sqrt(ox * ox + oy * oy) + Math.min(Math.max(qx, qy), 0f) - r;
    }

    private static NativeImage buildPotionFlaskImage(int s) {
        NativeImage img = new NativeImage(s, s, true);
        float pad = Math.max(1.0f, s * 0.06f);
        float inner = Math.max(4f, s - pad * 2f);
        float sw = Math.max(0.052f, 0.85f / inner);
        int ss = 4;
        float invSs = 1f / ss;
        for (int y = 0; y < s; y++) {
            for (int x = 0; x < s; x++) {
                float covAcc = 0f;
                for (int sy = 0; sy < ss; sy++) {
                    float py = y + (sy + 0.5f) * invSs;
                    float v = (py - pad) / inner;
                    for (int sx = 0; sx < ss; sx++) {
                        float px = x + (sx + 0.5f) * invSs;
                        float u = (px - pad) / inner;

                        // Rim lip at top of flask
                        float dRim = sdfRoundRect(u, v, 0.50f, 0.13f, 0.17f, Math.max(0.045f, sw * 0.85f), 0.035f);
                        // Neck walls
                        float dNeckL = sdfSeg(u, v, 0.40f, 0.16f, 0.40f, 0.36f) - sw;
                        float dNeckR = sdfSeg(u, v, 0.60f, 0.16f, 0.60f, 0.36f) - sw;
                        // Sloped flask body + rounded bottom corners + flat base
                        float dSideL = sdfSeg(u, v, 0.40f, 0.36f, 0.16f, 0.81f) - sw;
                        float dSideR = sdfSeg(u, v, 0.60f, 0.36f, 0.84f, 0.81f) - sw;
                        float dCornerL = sdfSeg(u, v, 0.16f, 0.81f, 0.23f, 0.90f) - sw;
                        float dCornerR = sdfSeg(u, v, 0.84f, 0.81f, 0.77f, 0.90f) - sw;
                        float dBase = sdfSeg(u, v, 0.23f, 0.90f, 0.77f, 0.90f) - sw;

                        float dOutline = Math.min(dRim, Math.min(Math.min(dNeckL, dNeckR),
                            Math.min(Math.min(dSideL, dSideR), Math.min(dBase, Math.min(dCornerL, dCornerR)))));
                        float outCov = Math.max(0f, Math.min(1f, 0.5f - dOutline * inner));

                        // Bright filled liquid inside bottom half of flask
                        float liqCov = 0f;
                        if (v >= 0.54f && v <= 0.89f) {
                            float t = Math.max(0f, Math.min(1f, (v - 0.36f) / (0.81f - 0.36f)));
                            float leftU = 0.40f - t * (0.40f - 0.16f) + sw * 0.7f;
                            float rightU = 0.60f + t * (0.84f - 0.60f) - sw * 0.7f;
                            float dInX = Math.max(leftU - u, u - rightU);
                            float dInY = Math.max(0.57f - v, v - 0.87f);
                            float dLiq = Math.max(dInX, dInY);
                            if (s >= 22) {
                                float b1 = (float) Math.hypot(u - 0.43f, v - 0.71f) - 0.045f;
                                float b2 = (float) Math.hypot(u - 0.58f, v - 0.77f) - 0.032f;
                                dLiq = Math.max(dLiq, -Math.min(b1, b2));
                            }
                            liqCov = Math.max(0f, Math.min(1f, 0.5f - dLiq * inner)) * 0.84f;
                        }
                        covAcc += Math.max(outCov, liqCov);
                    }
                }
                int a = Math.max(0, Math.min(255, Math.round((covAcc / (ss * ss)) * 255f)));
                img.setPixel(x, y, a > 0 ? ((a << 24) | 0x00FFFFFF) : 0);
            }
        }
        return img;
    }

    private static NativeImage buildUserImage(int s) {
        NativeImage img = new NativeImage(s, s, true);
        float pad = Math.max(1.0f, s * 0.06f);
        float inner = Math.max(4f, s - pad * 2f);
        int ss = 4;
        float invSs = 1f / ss;
        for (int y = 0; y < s; y++) {
            for (int x = 0; x < s; x++) {
                float covAcc = 0f;
                for (int sy = 0; sy < ss; sy++) {
                    float v = (y + (sy + 0.5f) * invSs - pad) / inner;
                    for (int sx = 0; sx < ss; sx++) {
                        float u = (x + (sx + 0.5f) * invSs - pad) / inner;
                        float dHead = (float) Math.hypot(u - 0.50f, v - 0.29f) - 0.185f;
                        float ex = (u - 0.50f) / 0.36f;
                        float ey = (v - 0.86f) / 0.29f;
                        float dBody = ((float) Math.sqrt(ex * ex + ey * ey) - 1f) * 0.30f;
                        dBody = Math.max(dBody, v - 0.90f);
                        float d = Math.min(dHead, dBody);
                        covAcc += Math.max(0f, Math.min(1f, 0.5f - d * inner));
                    }
                }
                int a = Math.max(0, Math.min(255, Math.round((covAcc / (ss * ss)) * 255f)));
                img.setPixel(x, y, a > 0 ? ((a << 24) | 0x00FFFFFF) : 0);
            }
        }
        return img;
    }

    private static NativeImage buildClockImage(int s) {
        NativeImage img = new NativeImage(s, s, true);
        float pad = Math.max(1.0f, s * 0.06f);
        float inner = Math.max(4f, s - pad * 2f);
        float sw = Math.max(0.062f, 0.90f / inner);
        int ss = 4;
        float invSs = 1f / ss;
        for (int y = 0; y < s; y++) {
            for (int x = 0; x < s; x++) {
                float covAcc = 0f;
                for (int sy = 0; sy < ss; sy++) {
                    float v = (y + (sy + 0.5f) * invSs - pad) / inner;
                    for (int sx = 0; sx < ss; sx++) {
                        float u = (x + (sx + 0.5f) * invSs - pad) / inner;
                        float rDist = (float) Math.hypot(u - 0.50f, v - 0.50f);
                        float dRing = Math.abs(rDist - 0.40f) - sw;
                        float dHand1 = sdfSeg(u, v, 0.50f, 0.50f, 0.50f, 0.24f) - sw * 0.88f;
                        float dHand2 = sdfSeg(u, v, 0.50f, 0.50f, 0.69f, 0.59f) - sw * 0.88f;
                        float d = Math.min(dRing, Math.min(dHand1, dHand2));
                        covAcc += Math.max(0f, Math.min(1f, 0.5f - d * inner));
                    }
                }
                int a = Math.max(0, Math.min(255, Math.round((covAcc / (ss * ss)) * 255f)));
                img.setPixel(x, y, a > 0 ? ((a << 24) | 0x00FFFFFF) : 0);
            }
        }
        return img;
    }

    public static Identifier getPotionIcon() {
        if (!loaded.containsKey(POTION_FLASK_ICON)) {
            AbstractTexture tex = createLinearTexture(buildPotionFlaskImage(48));
            MinecraftWrapper.getWrapper().getTextureManager().register(POTION_FLASK_ICON, tex);
            loaded.put(POTION_FLASK_ICON, tex);
        }
        return POTION_FLASK_ICON;
    }

    public static Identifier getUserIcon() {
        if (!loaded.containsKey(USER_HUD_ICON)) {
            AbstractTexture tex = createLinearTexture(buildUserImage(48));
            MinecraftWrapper.getWrapper().getTextureManager().register(USER_HUD_ICON, tex);
            loaded.put(USER_HUD_ICON, tex);
        }
        return USER_HUD_ICON;
    }

    public static Identifier getClockIcon() {
        if (!loaded.containsKey(CLOCK_HUD_ICON)) {
            AbstractTexture tex = createLinearTexture(buildClockImage(48));
            MinecraftWrapper.getWrapper().getTextureManager().register(CLOCK_HUD_ICON, tex);
            loaded.put(CLOCK_HUD_ICON, tex);
        }
        return CLOCK_HUD_ICON;
    }

    private static boolean loadCrispAlphaSource(String resourcePath) {
        if (CRISP_ALPHA_SOURCES.containsKey(resourcePath)) return true;
        if (CRISP_SOURCE_MISSING.contains(resourcePath)) return false;
        try (InputStream stream = TextureLoaderUtility.class.getResourceAsStream(resourcePath)) {
            if (stream == null) {
                CRISP_SOURCE_MISSING.add(resourcePath);
                return false;
            }
            NativeImage src = NativeImage.read(stream);
            try {
                int w = src.getWidth();
                int h = src.getHeight();
                byte[] alpha = new byte[w * h];
                for (int y = 0; y < h; y++) {
                    int row = y * w;
                    for (int x = 0; x < w; x++) {
                        alpha[row + x] = (byte) ((src.getPixel(x, y) >>> 24) & 0xFF);
                    }
                }
                CRISP_ALPHA_SOURCES.put(resourcePath, alpha);
                CRISP_SOURCE_DIMS.put(resourcePath, new int[]{w, h});
                return true;
            } finally {
                src.close();
            }
        } catch (Exception e) {
            CRISP_SOURCE_MISSING.add(resourcePath);
            RaveX.LOGGER.warn("[TextureLoaderUtility] Failed to read crisp icon source {}: {}", resourcePath, e.getMessage());
            return false;
        }
    }

    @Nullable
    private static Identifier getCrispProceduralIcon(String kind, int devSize) {
        String key = "proc_" + kind + "_" + devSize;
        Identifier cached = CRISP_ICON_CACHE.get(key);
        if (cached != null) return cached;
        NativeImage img = switch (kind) {
            case "potion" -> buildPotionFlaskImage(devSize);
            case "user" -> buildUserImage(devSize);
            case "clock" -> buildClockImage(devSize);
            default -> null;
        };
        if (img == null) return null;
        AbstractTexture tex = createLinearTexture(img);
        Identifier id = Identifier.fromNamespaceAndPath(NS, "crisp/" + key);
        MinecraftWrapper.getWrapper().getTextureManager().register(id, tex);
        CRISP_ICON_CACHE.put(key, id);
        return id;
    }

    @Nullable
    private static Identifier getCrispMaskIcon(String resourcePath, int devSize) {
        String safeName = resourcePath.replace("/assets/ravex/textures/", "")
            .replace(".png", "").replace('/', '_').replaceAll("[^a-z0-9_]", "");
        String key = "png_" + safeName + "_" + devSize;
        Identifier cached = CRISP_ICON_CACHE.get(key);
        if (cached != null) return cached;
        if (!loadCrispAlphaSource(resourcePath)) return null;

        byte[] srcAlpha = CRISP_ALPHA_SOURCES.get(resourcePath);
        int[] dims = CRISP_SOURCE_DIMS.get(resourcePath);
        int sw = dims[0];
        int sh = dims[1];

        // Reserve a clean 1..2px transparent margin around the icon so edge strokes never clip
        int pad = Math.max(1, Math.round(devSize * 0.05f));
        int inner = Math.max(4, devSize - pad * 2);
        NativeImage dst = new NativeImage(devSize, devSize, true);
        dst.fillRect(0, 0, devSize, devSize, 0);

        // Two-pass area average with peak-coverage normalization so thin line-art icons
        // (Combat, Render, Player, Movement, World, Search) render crisp & bright like filled icons
        float[] covGrid = new float[inner * inner];
        float maxCov = 0f;
        for (int dy = 0; dy < inner; dy++) {
            int sy0 = dy * sh / inner;
            int sy1 = Math.max(sy0 + 1, Math.min(sh, (dy + 1) * sh / inner));
            for (int dx = 0; dx < inner; dx++) {
                int sx0 = dx * sw / inner;
                int sx1 = Math.max(sx0 + 1, Math.min(sw, (dx + 1) * sw / inner));

                long sumA = 0;
                int count = 0;
                for (int sy = sy0; sy < sy1; sy++) {
                    int row = sy * sw;
                    for (int sx = sx0; sx < sx1; sx++) {
                        sumA += (srcAlpha[row + sx] & 0xFF);
                        count++;
                    }
                }
                float cov = count > 0 ? (float) (sumA / (count * 255.0)) : 0f;
                covGrid[dy * inner + dx] = cov;
                if (cov > maxCov) maxCov = cov;
            }
        }

        boolean thinLineArt = maxCov > 0.02f && maxCov < 0.88f;
        float normDenom = Math.max(0.42f, maxCov);
        double gain = thinLineArt ? 1.24 : 1.12;
        double gamma = thinLineArt ? 0.58 : 0.72;

        for (int dy = 0; dy < inner; dy++) {
            for (int dx = 0; dx < inner; dx++) {
                float cov = covGrid[dy * inner + dx];
                if (cov > 0.002f) {
                    double norm = Math.min(1.0, (cov / normDenom) * gain);
                    double shaped = Math.pow(norm, gamma);
                    int outA = Math.max(0, Math.min(255, (int) Math.round(shaped * 255.0)));
                    dst.setPixel(dx + pad, dy + pad, outA > 0 ? ((outA << 24) | 0x00FFFFFF) : 0);
                } else {
                    dst.setPixel(dx + pad, dy + pad, 0);
                }
            }
        }

        AbstractTexture tex = createLinearTexture(dst);
        Identifier id = Identifier.fromNamespaceAndPath(NS, "crisp/" + key);
        MinecraftWrapper.getWrapper().getTextureManager().register(id, tex);
        CRISP_ICON_CACHE.put(key, id);
        return id;
    }

    private static void blitExactDeviceIcon(net.minecraft.client.gui.GuiGraphics g, Identifier tex,
                                            float x, float y, float size, int devSize, int color) {
        if (tex == null) return;
        int a = (color >>> 24) & 0xFF;
        if (a == 0 || size <= 0.5f) return;
        var pose = g.pose();
        float[] base = Render2DUtility.getGuiUnitDeviceScale();
        boolean axisAligned = pose.m00 > 0.01f && pose.m11 > 0.01f
            && Math.abs(pose.m01) < 1e-3f && Math.abs(pose.m10) < 1e-3f;
        if (axisAligned) {
            float kx = pose.m00 * base[0];
            float ky = pose.m11 * base[1];
            float devCx = (pose.m00 * (x + size * 0.5f) + pose.m20) * base[0];
            float devCy = (pose.m11 * (y + size * 0.5f) + pose.m21) * base[1];
            int snapDevX = Math.round(devCx - devSize * 0.5f);
            int snapDevY = Math.round(devCy - devSize * 0.5f);
            float localX = (snapDevX / base[0] - pose.m20) / pose.m00;
            float localY = (snapDevY / base[1] - pose.m21) / pose.m11;
            pose.pushMatrix();
            pose.translate(localX, localY);
            pose.scale(1f / kx, 1f / ky);
            g.blit(net.minecraft.client.renderer.RenderPipelines.GUI_TEXTURED, tex,
                0, 0, 0f, 0f, devSize, devSize, devSize, devSize, color);
            pose.popMatrix();
        } else {
            pose.pushMatrix();
            pose.translate(x, y);
            pose.scale(size / devSize, size / devSize);
            g.blit(net.minecraft.client.renderer.RenderPipelines.GUI_TEXTURED, tex,
                0, 0, 0f, 0f, devSize, devSize, devSize, devSize, color);
            pose.popMatrix();
        }
    }

    private static int computeIconDevSize(net.minecraft.client.gui.GuiGraphics g, float size) {
        float effScale = Render2DUtility.getEffectiveDeviceScale(g);
        return Math.max(10, Math.min(128, Math.round(size * effScale)));
    }

    public static void drawCrispCategoryIcon(net.minecraft.client.gui.GuiGraphics g, String category,
                                             float x, float y, float size, int color) {
        if ("Custom".equals(category)) category = "Misc";
        int devSize = computeIconDevSize(g, size);
        String resPath = CLASSPATH_PREFIX + category.toLowerCase() + ".png";
        Identifier tex = getCrispMaskIcon(resPath, devSize);
        if (tex == null) {
            tex = getCrispMaskIcon(CLASSPATH_PREFIX + "misc.png", devSize);
        }
        blitExactDeviceIcon(g, tex, x, y, size, devSize, color);
    }

    public static void drawCrispPaletteIcon(net.minecraft.client.gui.GuiGraphics g,
                                            float x, float y, float size, int color) {
        int devSize = computeIconDevSize(g, size);
        Identifier tex = getCrispMaskIcon(CLASSPATH_PREFIX + "hud/palette.png", devSize);
        blitExactDeviceIcon(g, tex, x, y, size, devSize, color);
    }

    public static void drawCrispSearchIcon(net.minecraft.client.gui.GuiGraphics g,
                                           float x, float y, float size, int color) {
        int devSize = computeIconDevSize(g, size);
        Identifier tex = getCrispMaskIcon(CLASSPATH_PREFIX + "search.png", devSize);
        blitExactDeviceIcon(g, tex, x, y, size, devSize, color);
    }

    public static void drawCrispHudIcon(net.minecraft.client.gui.GuiGraphics g, Identifier hudIconId,
                                        float x, float y, float size, int color) {
        if (hudIconId == null) return;
        int devSize = computeIconDevSize(g, size);
        Identifier tex = null;
        if (POTION_FLASK_ICON.equals(hudIconId)) {
            tex = getCrispProceduralIcon("potion", devSize);
        } else if (USER_HUD_ICON.equals(hudIconId)) {
            tex = getCrispProceduralIcon("user", devSize);
        } else if (CLOCK_HUD_ICON.equals(hudIconId)) {
            tex = getCrispProceduralIcon("clock", devSize);
        } else {
            String path = hudIconId.getPath();
            String hudName = null;
            if (path.startsWith("hud_white/")) {
                hudName = path.substring("hud_white/".length());
            } else if (path.startsWith("hud/")) {
                hudName = path.substring("hud/".length());
            }
            if (hudName != null && !hudName.isEmpty()) {
                tex = getCrispMaskIcon(CLASSPATH_PREFIX + "hud/" + hudName + ".png", devSize);
            }
        }
        if (tex != null) {
            blitExactDeviceIcon(g, tex, x, y, size, devSize, color);
        } else {
            int isz = Math.max(1, Math.round(size));
            g.blit(net.minecraft.client.renderer.RenderPipelines.GUI_TEXTURED, hudIconId,
                Math.round(x), Math.round(y), 0f, 0f, isz, isz, isz, isz, color);
        }
    }

    private static AbstractTexture createLinearTexture(NativeImage image) {
        DynamicTexture tex = new DynamicTexture(() -> "linear_icon", image);
        applySampler(tex, FilterMode.LINEAR);
        return tex;
    }
}
