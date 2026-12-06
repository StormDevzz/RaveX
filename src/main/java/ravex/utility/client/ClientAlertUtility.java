package ravex.utility.client;

import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import ravex.manager.ModuleManager;
import ravex.manager.NotificationManager;
import ravex.mcwrapper.MinecraftWrapper;
import ravex.modules.client.Notifications;

public final class ClientAlertUtility {
    public static final int BRAND_COLOR = 0x40A9F8;
    public static final int BRAND_ARGB = 0xFF40A9F8;
    public static final String PREFIX = "§9[§bRaveX§9] ";
    private static final Pattern RAVEX_PREFIX_PATTERN = Pattern.compile(
        "((?:§[0-9a-fk-orA-FK-OR])*)\\[((?:§[0-9a-fk-orA-FK-OR])*)RaveX((?:§[0-9a-fk-orA-FK-OR])*)\\]"
    );

    private ClientAlertUtility() {}

    public static void alert(String message) {
        alert(message, BRAND_ARGB);
    }

    public static void alert(String message, int toastColor) {
        if (message != null) {
            message = message.replace("\u00C2", "").replace("Â", "");
        }
        Notifications notif = null;
        try {
            notif = ModuleManager.get(Notifications.class);
        } catch (Exception ignored) {}

        String mode = notif != null ? notif.clientAlerts : "Text";

        if ("Toast".equalsIgnoreCase(mode)) {
            String clean = stripFormatting(message);
            if (clean.startsWith("[RaveX] ")) {
                clean = clean.substring(8);
            }
            float opacity = notif != null ? (float) notif.toastOpacity : 0.25f;
            int size = notif != null ? (int) notif.toastSize : 16;
            NotificationManager.addToast(clean, toastColor, NotificationManager.ToastType.INFO, opacity, size);
        } else {
            var mc = MinecraftWrapper.getWrapper();
            if (mc.getPlayer() != null) {
                String full = (message != null && (message.startsWith("§9[§bRaveX§9]") || stripFormatting(message).startsWith("[RaveX]")))
                    ? message : (PREFIX + (message != null ? message : ""));
                mc.getPlayer().displayClientMessage(formatChatComponent(full), false);
            }
        }
    }

    public static Component formatChatComponent(String text) {
        if (text == null || text.isEmpty()) {
            return Component.empty();
        }
        Matcher matcher = RAVEX_PREFIX_PATTERN.matcher(text);
        if (!matcher.find()) {
            return Component.literal(text);
        }
        MutableComponent root = Component.empty();
        int lastEnd = 0;
        matcher.reset();
        while (matcher.find()) {
            if (matcher.start() > lastEnd) {
                root.append(Component.literal(text.substring(lastEnd, matcher.start())));
            }
            String leadingCodes = matcher.group(1);
            root.append(Component.literal("[RaveX]").withStyle(Style.EMPTY.withColor(BRAND_COLOR)));

            // If the original message had a single non-prefix color right before [RaveX]
            // (e.g. "§a[RaveX] Saved config"), carry that color to the following text unless
            // the following text already starts with its own § formatting code.
            String after = text.substring(matcher.end());
            String carry = "";
            if (leadingCodes != null && !leadingCodes.isEmpty() && !leadingCodes.equals("§9")) {
                String trimmedAfter = after.stripLeading();
                if (!trimmedAfter.startsWith("§")) {
                    carry = leadingCodes;
                }
            }
            lastEnd = matcher.end();
            if (!carry.isEmpty()) {
                root.append(Component.literal(carry));
            }
        }
        if (lastEnd < text.length()) {
            root.append(Component.literal(text.substring(lastEnd)));
        }
        return root;
    }

    public static String stripFormatting(String text) {
        if (text == null) return "";
        return text.replaceAll("§[0-9a-fk-orA-FK-OR]", "");
    }
}
