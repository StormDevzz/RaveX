package ravex.mixin.player;

import net.minecraft.core.BlockPos;
import ravex.mcwrapper.MinecraftWrapper;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import org.lwjgl.glfw.GLFW;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import ravex.modules.misc.FastItem;
import ravex.modules.misc.StashFinder;
import ravex.modules.player.ChestHelper;
import ravex.modules.render.Animations;
import ravex.utility.player.InventoryUtility;
import ravex.modules.Modules;

@Mixin(AbstractContainerScreen.class)
public class MixinAbstractContainerScreen {

    private int lastHoveredSlot = -1;
    private long fastItemLastMove = 0;

    @Unique private boolean ravex$animInit = false;
    @Unique private long ravex$openNs = 0L;
    @Unique private boolean ravex$closing = false;
    @Unique private boolean ravex$forceClose = false;
    @Unique private long ravex$closeNs = 0L;
    @Unique private float ravex$frameScale = 1.0f;
    @Unique private float ravex$frameSlideY = 0.0f;
    @Unique private boolean ravex$bgPushed = false;
    @Unique private boolean ravex$fgPushed = false;
    @Unique private boolean ravex$slotPushed = false;

    @Unique
    private void ravex$updateInventoryAnim(AbstractContainerScreen<?> screen) {
        ravex$frameScale = 1.0f;
        ravex$frameSlideY = 0.0f;
        if (!Animations.smoothInvEnabled()) {
            if (ravex$closing && !ravex$forceClose) {
                ravex$forceClose = true;
                screen.onClose();
            }
            return;
        }
        long now = System.nanoTime();
        if (ravex$closing) {
            float t = (now - ravex$closeNs) / 175_000_000f;
            if (t >= 1.0f) {
                ravex$frameScale = 0.50f;
                ravex$frameSlideY = 18.0f;
                if (!ravex$forceClose) {
                    ravex$forceClose = true;
                    screen.onClose();
                }
                return;
            }
            float clamped = Math.max(0f, t);
            float ease = clamped * clamped;
            ravex$frameScale = 1.0f - 0.50f * ease;
            ravex$frameSlideY = ease * 18.0f;
        } else if (ravex$openNs != 0L) {
            float t = (now - ravex$openNs) / 205_000_000f;
            if (t >= 1.0f) {
                ravex$frameScale = 1.0f;
                ravex$frameSlideY = 0.0f;
            } else {
                float u = 1.0f - Math.max(0f, t);
                float ease = 1.0f - u * u * u;
                ravex$frameScale = 0.62f + 0.38f * ease;
                ravex$frameSlideY = (1.0f - ease) * 14.0f;
            }
        }
    }

    @Unique
    private boolean ravex$pushAnimPose(GuiGraphics graphics, AbstractContainerScreen<?> screen) {
        if (Math.abs(ravex$frameScale - 1.0f) <= 0.001f && Math.abs(ravex$frameSlideY) <= 0.05f) {
            return false;
        }
        float cx = screen.width * 0.5f;
        float cy = screen.height * 0.5f;
        var pose = graphics.pose();
        pose.pushMatrix();
        pose.translate(cx, cy + ravex$frameSlideY);
        pose.scale(ravex$frameScale, ravex$frameScale);
        pose.translate(-cx, -cy);
        return true;
    }

    @Inject(method = "init", at = @At("HEAD"))
    private void ravex$onInitAnim(CallbackInfo ci) {
        if (!ravex$animInit) {
            ravex$animInit = true;
            ravex$openNs = System.nanoTime();
            ravex$closing = false;
            ravex$forceClose = false;
            Animations.invAnimOpenNs = ravex$openNs;
            Animations.invAnimClosing = false;
            Animations.invAnimCloseNs = 0L;
        }
    }

    @Inject(method = "onClose", at = @At("HEAD"), cancellable = true)
    private void ravex$onCloseAnim(CallbackInfo ci) {
        if (ravex$forceClose || !Animations.smoothInvEnabled()) return;
        if (!ravex$closing) {
            ravex$closing = true;
            ravex$closeNs = System.nanoTime();
            Animations.invAnimClosing = true;
            Animations.invAnimCloseNs = ravex$closeNs;
        }
        ci.cancel();
    }

    @Inject(
        method = "renderBackground",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/client/gui/screens/inventory/AbstractContainerScreen;renderBg(Lnet/minecraft/client/gui/GuiGraphics;FII)V",
            shift = At.Shift.BEFORE
        )
    )
    private void ravex$beforeRenderBg(GuiGraphics graphics, int mouseX, int mouseY, float partialTicks, CallbackInfo ci) {
        AbstractContainerScreen<?> screen = (AbstractContainerScreen<?>)(Object)this;
        ravex$updateInventoryAnim(screen);
        ravex$bgPushed = ravex$pushAnimPose(graphics, screen);
        Animations.invAnimOpenNs = ravex$openNs;
        Animations.invAnimClosing = ravex$closing;
        Animations.invAnimCloseNs = ravex$closeNs;
        if (ravex$bgPushed) {
            Animations.invAnimActive = true;
            Animations.invAnimScale = ravex$frameScale;
            Animations.invAnimSlideY = ravex$frameSlideY;
            Animations.invAnimCenterX = screen.width * 0.5f;
            Animations.invAnimCenterY = screen.height * 0.5f;
        } else {
            Animations.invAnimActive = false;
        }
    }

    @Inject(
        method = "renderBackground",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/client/gui/screens/inventory/AbstractContainerScreen;renderBg(Lnet/minecraft/client/gui/GuiGraphics;FII)V",
            shift = At.Shift.AFTER
        )
    )
    private void ravex$afterRenderBg(GuiGraphics graphics, int mouseX, int mouseY, float partialTicks, CallbackInfo ci) {
        Animations.invAnimActive = false;
        if (ravex$bgPushed) {
            graphics.pose().popMatrix();
            ravex$bgPushed = false;
        }
    }

    @Inject(method = "renderContents", at = @At("HEAD"))
    private void ravex$onRenderContentsHead(GuiGraphics graphics, int mouseX, int mouseY, float partialTicks, CallbackInfo ci) {
        AbstractContainerScreen<?> screen = (AbstractContainerScreen<?>)(Object)this;
        ravex$updateInventoryAnim(screen);
        Animations.invAnimOpenNs = ravex$openNs;
        Animations.invAnimClosing = ravex$closing;
        Animations.invAnimCloseNs = ravex$closeNs;
        ravex$fgPushed = ravex$pushAnimPose(graphics, screen);
    }

    @Inject(method = "renderContents", at = @At("RETURN"))
    private void ravex$onRenderContentsReturn(GuiGraphics graphics, int mouseX, int mouseY, float partialTicks, CallbackInfo ci) {
        if (ravex$fgPushed) {
            graphics.pose().popMatrix();
            ravex$fgPushed = false;
        }
    }

    @Inject(method = "renderSlot", at = @At("HEAD"), cancellable = true)
    private void ravex$beforeRenderSlot(GuiGraphics graphics, Slot slot, int mouseX, int mouseY, CallbackInfo ci) {
        ravex$slotPushed = false;
        if (!Animations.smoothInvEnabled() || slot == null || slot.getItem().isEmpty()) return;

        long now = System.nanoTime();
        int col = Math.max(0, slot.x / 18);
        int row = Math.max(0, slot.y / 18);

        if (ravex$closing) {
            float elapsedMs = (now - ravex$closeNs) / 1_000_000f;
            float delayMs = Math.min(55f, (8 - Math.min(8, col)) * 4f + (5 - Math.min(5, row)) * 5f);
            float durMs = 110f;
            float rawT = (elapsedMs - delayMs) / durMs;
            if (rawT <= 0.0f) return;
            if (rawT >= 1.0f) {
                ci.cancel();
                return;
            }
            float ease = rawT * rawT;
            float scale = Math.max(0.01f, 1.0f - ease);
            float slideY = ease * 4.0f;
            float cx = slot.x + 8.0f;
            float cy = slot.y + 8.0f;
            var pose = graphics.pose();
            pose.pushMatrix();
            pose.translate(cx, cy + slideY);
            pose.scale(scale, scale);
            pose.translate(-cx, -cy);
            ravex$slotPushed = true;
            return;
        }

        if (ravex$openNs == 0L) return;
        float elapsedMs = (now - ravex$openNs) / 1_000_000f;
        float delayMs = 30f + Math.min(185f, row * 22f + col * 11f);
        float durMs = 190f;
        if (elapsedMs >= delayMs + durMs) return;

        float rawT = (elapsedMs - delayMs) / durMs;
        if (rawT <= 0.005f) {
            ci.cancel();
            return;
        }
        // Smooth back-out spring overshoot (peaks subtly ~1.07x and settles cleanly at 1.0x)
        float c1 = 1.45f;
        float c3 = c1 + 1.0f;
        float u = rawT - 1.0f;
        float scale = Math.max(0.01f, 1.0f + c3 * u * u * u + c1 * u * u);
        float easeOut = 1.0f - (1.0f - rawT) * (1.0f - rawT) * (1.0f - rawT);
        float slideY = (1.0f - easeOut) * 5.0f;
        float cx = slot.x + 8.0f;
        float cy = slot.y + 8.0f;
        var pose = graphics.pose();
        pose.pushMatrix();
        pose.translate(cx, cy + slideY);
        pose.scale(scale, scale);
        pose.translate(-cx, -cy);
        ravex$slotPushed = true;
    }

    @Inject(method = "renderSlot", at = @At("TAIL"))
    private void ravex$afterRenderSlot(GuiGraphics graphics, Slot slot, int mouseX, int mouseY, CallbackInfo ci) {
        if (ravex$slotPushed) {
            graphics.pose().popMatrix();
            ravex$slotPushed = false;
        }
    }

    @Inject(method = "mouseClicked", at = @At("HEAD"), cancellable = true)
    private void onMouseClickedHead(net.minecraft.client.input.MouseButtonEvent event, boolean handled, CallbackInfoReturnable<Boolean> cir) {
        if (ravex$closing) {
            cir.setReturnValue(true);
            return;
        }
        AbstractContainerScreen<?> screen = (AbstractContainerScreen<?>)(Object)this;
        if (Modules.get(ChestHelper.class).onMouseClicked(screen, (int) event.x(), (int) event.y()))
            cir.setReturnValue(true);
    }

    @Inject(method = "render", at = @At("TAIL"))
    private void onRenderTail(GuiGraphics graphics, int mouseX, int mouseY, float partialTicks, CallbackInfo ci) {
        try {
            ravex$runContainerHelpers(graphics, mouseX, mouseY);
        } finally {
            if (ravex$fgPushed) {
                graphics.pose().popMatrix();
                ravex$fgPushed = false;
            }
        }
    }

    @Unique
    private void ravex$runContainerHelpers(GuiGraphics graphics, int mouseX, int mouseY) {
        AbstractContainerScreen<?> screen = (AbstractContainerScreen<?>)(Object)this;
        Modules.get(ChestHelper.class).onRenderButtons(screen, graphics, mouseX, mouseY);

        if (Modules.enabled(StashFinder.class)) {
            var menu = screen.getMenu();
            var mc = MinecraftWrapper.getInstance();
            if (mc.player != null && menu instanceof net.minecraft.world.inventory.ChestMenu) {
                java.util.List<ItemStack> contents = new java.util.ArrayList<>();
                int containerSize = Math.min(menu.slots.size() - 36, 54);
                for (int i = 0; i < containerSize; i++) {
                    contents.add(menu.slots.get(i).getItem());
                }
                BlockPos pos = mc.player.blockPosition();
                Modules.get(StashFinder.class).onContainerOpened(pos, contents);
            }
        }

        if (Modules.enabled(FastItem.class)) {
            var mc = MinecraftWrapper.getInstance();
            if (mc.player == null || mc.gameMode == null) return;
            long handle = GLFW.glfwGetCurrentContext();
            if (handle == 0) return;
            boolean shift = GLFW.glfwGetKey(handle, GLFW.GLFW_KEY_LEFT_SHIFT) == GLFW.GLFW_PRESS
                         || GLFW.glfwGetKey(handle, GLFW.GLFW_KEY_RIGHT_SHIFT) == GLFW.GLFW_PRESS;
            boolean lmb = GLFW.glfwGetMouseButton(handle, GLFW.GLFW_MOUSE_BUTTON_1) == GLFW.GLFW_PRESS;
            if (!shift || !lmb) {
                lastHoveredSlot = -1;
                return;
            }
            long delay = Modules.get(FastItem.class).getDelayMs();
            long now = System.currentTimeMillis();
            if (delay > 0 && now - fastItemLastMove < delay) return;
            Slot slot = ((AccessorContainerScreen)screen).getHoveredSlot();
            if (slot == null) {
                int left = ((AccessorContainerScreen)screen).getLeftPos();
                int top = ((AccessorContainerScreen)screen).getTopPos();
                for (Slot s : screen.getMenu().slots) {
                    if (mouseX >= left + s.x && mouseX < left + s.x + 18
                     && mouseY >= top + s.y && mouseY < top + s.y + 18) {
                        slot = s;
                        break;
                    }
                }
            }
            if (slot == null || !slot.hasItem()) return;
            if (slot.index == lastHoveredSlot && delay > 0) return;
            lastHoveredSlot = slot.index;
            fastItemLastMove = now;
            if (screen instanceof net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen) {
                if (slot.container == AccessorCreativeModeInventoryScreen.getContainer()) return;
                ((AccessorContainerScreen)screen).invokeSlotClicked(slot, 0, slot.index, InventoryUtility.QUICK_MOVE);
            } else {
                InventoryUtility.quickMoveSlot(ravex.mcwrapper.MinecraftWrapper.getWrapper(), screen.getMenu().containerId, slot.index);
            }
        }
    }
}
