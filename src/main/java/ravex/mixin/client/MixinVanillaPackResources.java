package ravex.mixin.client;

import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.PackResources;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.VanillaPackResources;
import net.minecraft.server.packs.resources.IoSupplier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.io.InputStream;
import java.util.HashSet;
import java.util.Set;

@Mixin(VanillaPackResources.class)
public class MixinVanillaPackResources {

    @Inject(method = "getNamespaces", at = @At("RETURN"), cancellable = true)
    private void onGetNamespaces(PackType type, CallbackInfoReturnable<Set<String>> cir) {
        if (type == PackType.CLIENT_RESOURCES) {
            Set<String> namespaces = cir.getReturnValue();
            if (namespaces != null) {
                Set<String> newNamespaces = new HashSet<>(namespaces);
                newNamespaces.add("ravex");
                cir.setReturnValue(newNamespaces);
            }
        }
    }

    private static boolean isValidTTF(java.io.File file) {
        if (file == null || !file.exists() || file.length() < 12) return false;
        try (java.io.DataInputStream dis = new java.io.DataInputStream(new java.io.FileInputStream(file))) {
            int magic = dis.readInt();
            return magic == 0x00010000 || magic == 0x74727565;
        } catch (Exception e) {
            return false;
        }
    }

    private static InputStream getResourceStream(String path, String idPath) throws java.io.IOException {
        InputStream is = MixinVanillaPackResources.class.getResourceAsStream(path);
        if (is != null) {
            return is;
        }

        java.io.File cacheFile = new java.io.File(System.getProperty("user.home"), ".ravex/" + idPath);
        if (cacheFile.exists() && cacheFile.length() > 0) {
            if (idPath.endsWith(".ttf") && !isValidTTF(cacheFile)) {
                cacheFile.delete();
            } else {
                return new java.io.FileInputStream(cacheFile);
            }
        }

        throw new java.io.FileNotFoundException("Resource not found: " + path);
    }

    private static final String[][] RAVEX_TEXT_SHADERS = {
        {"shaders/core/rendertype_text_intensity.fsh", "/assets/ravex/shaders/core/ravex_text_intensity.fsh"},
        {"shaders/core/rendertype_text_intensity_see_through.fsh", "/assets/ravex/shaders/core/ravex_text_intensity_see_through.fsh"}
    };

    @Inject(method = "getResource", at = @At("HEAD"), cancellable = true)
    private void onGetResource(PackType type, Identifier id, CallbackInfoReturnable<IoSupplier<InputStream>> cir) {
        if (type == PackType.CLIENT_RESOURCES && "ravex".equals(id.getNamespace())) {
            String path = "/assets/ravex/" + id.getPath();
            IoSupplier<InputStream> supplier = () -> getResourceStream(path, id.getPath());
            cir.setReturnValue(supplier);
            return;
        }
        if (type == PackType.CLIENT_RESOURCES && "minecraft".equals(id.getNamespace())) {
            String p = id.getPath();
            for (String[] pair : RAVEX_TEXT_SHADERS) {
                if (pair[0].equals(p)) {
                    String resPath = pair[1];
                    if (MixinVanillaPackResources.class.getResource(resPath) != null) {
                        cir.setReturnValue(() -> getResourceStream(resPath, pair[0]));
                    }
                    return;
                }
            }
        }
    }

    @Inject(method = "listResources", at = @At("TAIL"))
    private void onListResourcesTail(PackType type, String namespace, String path, PackResources.ResourceOutput output, CallbackInfo ci) {
        if (type == PackType.CLIENT_RESOURCES && "minecraft".equals(namespace) && path != null && path.startsWith("shaders")) {
            for (String[] pair : RAVEX_TEXT_SHADERS) {
                if (pair[0].startsWith(path)) {
                    String resPath = pair[1];
                    if (MixinVanillaPackResources.class.getResource(resPath) != null) {
                        Identifier id = Identifier.fromNamespaceAndPath("minecraft", pair[0]);
                        output.accept(id, () -> getResourceStream(resPath, pair[0]));
                    }
                }
            }
        }
    }

    @Inject(method = "listResources", at = @At("HEAD"), cancellable = true)
    private void onListResources(PackType type, String namespace, String path, PackResources.ResourceOutput output, CallbackInfo ci) {
        if (type == PackType.CLIENT_RESOURCES && "ravex".equals(namespace)) {
            String[] assets = {
                "font/comfortaa.json",
                "font/comfortaa.ttf",
                "font/sf_bold.json",
                "font/sf_bold.ttf",
                "font/sf_medium.json",
                "font/sf_medium.ttf",
                "lang/en_us.json",
                "lang/ru_ru.json",
                "natives/libravex_jni.so",
                "natives/libravex_loader.so",
                "shaders/poisoncloud.custom.frag",
                "shaders/custom.frag",
                "shaders/core/ravex_glass_hand.vsh",
                "shaders/core/ravex_glass_hand.fsh",
                "sounds.json",
                "sounds/disable.ogg",
                "sounds/enable.ogg",
                "sounds/gui_close.ogg",
                "sounds/gui_open.ogg",
                "sounds/settings_close.ogg",
                "sounds/settings_open.ogg",
                "sounds/other/boolean.ogg",
                "sounds/other/disable.ogg",
                "sounds/other/enable.ogg",
                "sounds/other/keypress.ogg",
                "sounds/other/keyrelease.ogg",
                "sounds/other/scroll.ogg",
                "sounds/other/swipein.ogg",
                "sounds/other/swipeout.ogg",
                "sounds/done.ogg",
                "sounds/onboarding_done.ogg",
                "sounds/no_settings.ogg",
                "sounds/kill/firstblood.ogg",
                "sounds/kill/doublekill.ogg",
                "sounds/kill/triplekill.ogg",
                "sounds/kill/ultrakill.ogg",
                "sounds/kill/monsterkill.ogg",
                "sounds/kill/rampage.ogg",
                "sounds/kill/godlike.ogg",
                "sounds/kill/headshot.ogg",
                "textures/skull.png"
            };

            for (String asset : assets) {
                if (asset.startsWith(path)) {
                    Identifier id = Identifier.fromNamespaceAndPath(namespace, asset);
                    String resourcePath = "/assets/ravex/" + asset;
                    IoSupplier<InputStream> supplier = () -> getResourceStream(resourcePath, asset);
                    output.accept(id, supplier);
                }
            }
            ci.cancel();
        }
    }
}
