package ravex.mixin.render;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import ravex.event.EventBusHolder;
import ravex.event.client.ScreenEvent;
import ravex.manager.NotificationManager;
import ravex.mcwrapper.MinecraftWrapper;
import ravex.modules.render.NoRender;
import ravex.modules.Modules;
import ravex.modules.client.MainMenu;

@Mixin(Screen.class)
public class MixinScreen {

    private static boolean ravex$menuBackgroundActive() {
        if (MinecraftWrapper.getWrapper().getLevel() != null) return false;
        MainMenu menu = Modules.get(MainMenu.class);
        return menu != null && Modules.enabled(MainMenu.class) && menu.menuBackground;
    }

    @Inject(method = "renderPanorama", at = @At("HEAD"), cancellable = true)
    private void onRenderPanorama(GuiGraphics guiGraphics, float partialTick, CallbackInfo ci) {
        if (ravex$menuBackgroundActive()) {
            ci.cancel();
            ravex.utility.render.MenuBackgroundUtility.render(guiGraphics);
            if ((Object) this instanceof net.minecraft.client.gui.screens.TitleScreen && Modules.enabled(MainMenu.class)) {
                ravex.utility.render.KawaseBlur.requestMenuBackdropCapture(guiGraphics);
            }
        }
    }

    @Inject(method = "renderPanorama", at = @At("RETURN"))
    private void onRenderPanoramaReturn(GuiGraphics guiGraphics, float partialTick, CallbackInfo ci) {
        if (!ravex$menuBackgroundActive()
                && (Object) this instanceof net.minecraft.client.gui.screens.TitleScreen
                && Modules.enabled(MainMenu.class)) {
            ravex.utility.render.KawaseBlur.requestMenuBackdropCapture(guiGraphics);
        }
    }

    @Inject(method = "renderBlurredBackground", at = @At("HEAD"), cancellable = true)
    private void onRenderBlurredBackground(GuiGraphics guiGraphics, CallbackInfo ci) {
        if (ravex$menuBackgroundActive()) ci.cancel();
    }

    @Inject(method = "renderMenuBackground(Lnet/minecraft/client/gui/GuiGraphics;)V", at = @At("HEAD"), cancellable = true)
    private void onRenderMenuBackground(GuiGraphics guiGraphics, CallbackInfo ci) {
        if (ravex$menuBackgroundActive()) ci.cancel();
    }

    @Inject(method = "renderMenuBackground(Lnet/minecraft/client/gui/GuiGraphics;IIII)V", at = @At("HEAD"), cancellable = true)
    private void onRenderMenuBackgroundRegion(GuiGraphics guiGraphics, int x, int y, int width, int height, CallbackInfo ci) {
        if (ravex$menuBackgroundActive()) ci.cancel();
    }

    @Inject(method = "renderTransparentBackground", at = @At("HEAD"), cancellable = true)
    private void onRenderTransparentBackground(GuiGraphics guiGraphics, CallbackInfo ci) {
        if (Modules.enabled(NoRender.class) && Modules.get(NoRender.class).inventoryBackground) {
            if ((Object)this instanceof net.minecraft.client.gui.screens.inventory.AbstractContainerScreen) {
                ci.cancel();
            }
        }
    }

    @org.spongepowered.asm.mixin.Unique
    private boolean ravex$recipeBtnPushed = false;

    @Inject(
        method = "render",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/client/gui/components/Renderable;render(Lnet/minecraft/client/gui/GuiGraphics;IIF)V",
            shift = At.Shift.BEFORE
        )
    )
    private void ravex$beforeRenderWidget(GuiGraphics guiGraphics, int mouseX, int mouseY, float partialTick, CallbackInfo ci) {
        ravex$recipeBtnPushed = false;
        if (!((Object) this instanceof net.minecraft.client.gui.screens.inventory.AbstractRecipeBookScreen<?> screen)) return;
        if (!ravex.modules.render.Animations.smoothInvEnabled()) return;

        long now = System.nanoTime();
        float scale = 1.0f;
        float slideY = 0.0f;
        if (ravex.modules.render.Animations.invAnimClosing) {
            float t = (now - ravex.modules.render.Animations.invAnimCloseNs) / 145_000_000f;
            float cl = Math.max(0f, Math.min(1f, t));
            float ease = cl * cl;
            scale = Math.max(0.01f, 1.0f - ease);
            slideY = ease * 6.0f;
        } else if (ravex.modules.render.Animations.invAnimOpenNs != 0L) {
            float elapsedMs = (now - ravex.modules.render.Animations.invAnimOpenNs) / 1_000_000f;
            float delayMs = 55f;
            float durMs = 210f;
            if (elapsedMs >= delayMs + durMs) return;
            float rawT = Math.max(0f, Math.min(1f, (elapsedMs - delayMs) / durMs));
            if (rawT <= 0.01f) {
                scale = 0.001f;
            } else {
                float c1 = 1.65f;
                float c3 = c1 + 1.0f;
                float u = rawT - 1.0f;
                scale = Math.max(0.01f, 1.0f + c3 * u * u * u + c1 * u * u);
            }
            float easeOut = 1.0f - (1.0f - rawT) * (1.0f - rawT) * (1.0f - rawT);
            slideY = (1.0f - easeOut) * 6.0f;
        } else {
            return;
        }

        // Find the green recipe book ImageButton center if present
        float cx = screen.width * 0.5f;
        float cy = screen.height * 0.5f;
        for (var child : screen.children()) {
            if (child instanceof net.minecraft.client.gui.components.ImageButton btn) {
                cx = btn.getX() + btn.getWidth() * 0.5f;
                cy = btn.getY() + btn.getHeight() * 0.5f;
                break;
            }
        }
        var pose = guiGraphics.pose();
        pose.pushMatrix();
        pose.translate(cx, cy + slideY);
        pose.scale(scale, scale);
        pose.translate(-cx, -cy);
        ravex$recipeBtnPushed = true;
    }

    @Inject(
        method = "render",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/client/gui/components/Renderable;render(Lnet/minecraft/client/gui/GuiGraphics;IIF)V",
            shift = At.Shift.AFTER
        )
    )
    private void ravex$afterRenderWidget(GuiGraphics guiGraphics, int mouseX, int mouseY, float partialTick, CallbackInfo ci) {
        if (ravex$recipeBtnPushed) {
            guiGraphics.pose().popMatrix();
            ravex$recipeBtnPushed = false;
        }
    }

    @Inject(method = "render", at = @At("TAIL"))
    private void onRenderTail(GuiGraphics guiGraphics, int mouseX, int mouseY, float partialTick, CallbackInfo ci) {
        NotificationManager.renderToasts(guiGraphics);

        if ((Object)this instanceof net.minecraft.client.gui.screens.ChatScreen) {
            var drag = ravex.modules.client.Hud.draggingHud;
            if (drag != null) {
                int nx = mouseX - ravex.modules.client.Hud.dragOffX;
                int ny = mouseY - ravex.modules.client.Hud.dragOffY;
                nx = Math.max(0, Math.min(guiGraphics.guiWidth() - Math.round(drag.getWidth() * drag.getUserScale()), nx));
                ny = Math.max(0, Math.min(guiGraphics.guiHeight() - Math.round(drag.getHeight() * drag.getUserScale()), ny));
                drag.setX(nx);
                drag.setY(ny);
                float follow = 0.5f;
                float dx = drag.getDisplayX() + (nx - drag.getDisplayX()) * follow;
                float dy = drag.getDisplayY() + (ny - drag.getDisplayY()) * follow;
                if (Math.abs(dx - nx) < 0.4f) dx = nx;
                if (Math.abs(dy - ny) < 0.4f) dy = ny;
                drag.setDisplayX(dx);
                drag.setDisplayY(dy);
                drag.setHudPositionCustomized(true);
            }
        }
    }

    @Inject(method = "<init>(Lnet/minecraft/network/chat/Component;)V", at = @At("TAIL"))
    private void onScreenOpen(CallbackInfo ci) {
        EventBusHolder.get().post(new ScreenEvent(ScreenEvent.ScreenAction.OPEN, (Screen)(Object)this));
    }

    @Inject(method = "removed", at = @At("HEAD"))
    private void onScreenClose(CallbackInfo ci) {
        if ((Object)this instanceof net.minecraft.client.gui.screens.ChatScreen) {
            ravex.modules.client.Hud.draggingHud = null;
            ravex.manager.ConfigManager.INSTANCE.save("default");
        }
        ravex.utility.misc.CursorUtility.reset();
        EventBusHolder.get().post(new ScreenEvent(ScreenEvent.ScreenAction.CLOSE, (Screen)(Object)this));
    }
}
