package ravex.mixin.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.ItemInHandRenderer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import ravex.mcwrapper.MinecraftWrapper;
import ravex.utility.player.InventoryUtility;
import ravex.utility.player.PlayerUtility;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import ravex.modules.player.NoSwing;
import ravex.modules.render.Shaders;
import ravex.modules.render.SwingAnimation;
import ravex.modules.render.ViewModel;
import ravex.modules.Modules;

@Mixin(ItemInHandRenderer.class)
public abstract class MixinItemInHandRenderer {

    @Shadow private float mainHandHeight;
    @Shadow private float oMainHandHeight;
    @Shadow private float offHandHeight;
    @Shadow private float oOffHandHeight;
    @Shadow private ItemStack mainHandItem;
    @Shadow private ItemStack offHandItem;

    @Shadow
    protected abstract void renderItem(LivingEntity livingEntity, ItemStack itemStack,
                                       ItemDisplayContext itemDisplayContext, PoseStack poseStack,
                                       SubmitNodeCollector submitNodeCollector, int light);

    private void applyViewModel(PoseStack poseStack, HumanoidArm arm) {
        ViewModel vm = Modules.get(ViewModel.class);
        if (!Modules.enabled(ViewModel.class)) return;

        boolean isRight = arm == HumanoidArm.RIGHT;
        float tx, ty, tz, rx, ry, rz, scale;

        if (isRight) {
            tx    = (float) vm.mainX;
            ty    = (float) vm.mainY;
            tz    = (float) vm.mainZ;
            rx    = (float) vm.mainRotX;
            ry    = (float) vm.mainRotY;
            rz    = (float) vm.mainRotZ;
            scale = (float) vm.mainScale;
        } else {
            tx    = (float) vm.offX;
            ty    = (float) vm.offY;
            tz    = (float) vm.offZ;
            rx    = (float) vm.offRotX;
            ry    = (float) vm.offRotY;
            rz    = (float) vm.offRotZ;
            scale = (float) vm.offScale;
        }

        poseStack.translate(tx, ty, tz);
        if (rx != 0f) poseStack.mulPose(Axis.XP.rotationDegrees(rx));
        if (ry != 0f) poseStack.mulPose(Axis.YP.rotationDegrees(ry));
        if (rz != 0f) poseStack.mulPose(Axis.ZP.rotationDegrees(rz));
        if (scale != 1f) poseStack.scale(scale, scale, scale);
    }

    @Inject(
        method = "renderHandsWithItems(FLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;Lnet/minecraft/client/player/LocalPlayer;I)V",
        at = @At("HEAD")
    )
    private void onRenderHead(float f, PoseStack poseStack, SubmitNodeCollector collector, LocalPlayer player, int i, CallbackInfo ci) {
        Shaders.RENDERING_HAND.set(true);
    }

    @Inject(
        method = "renderHandsWithItems(FLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;Lnet/minecraft/client/player/LocalPlayer;I)V",
        at = @At("RETURN")
    )
    private void onRenderReturn(float f, PoseStack poseStack, SubmitNodeCollector collector, LocalPlayer player, int i, CallbackInfo ci) {
        Shaders.RENDERING_HAND.set(false);
    }

    private static AbstractClientPlayer capturedPlayer;
    private static InteractionHand capturedHand;
    private static ItemStack capturedStack;
    private static float capturedSwingProgress = 0f;
    private static float peakSwingProgress = 0f;

    // capture player (first by var index)
    @ModifyVariable(
        method = "renderArmWithItem(Lnet/minecraft/client/player/AbstractClientPlayer;FFLnet/minecraft/world/InteractionHand;FLnet/minecraft/world/item/ItemStack;FLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;I)V",
        at = @At("HEAD"),
        ordinal = 0,
        argsOnly = true
    )
    private AbstractClientPlayer capturePlayerVariable(AbstractClientPlayer player) {
        capturedPlayer = player;
        return player;
    }

    // capture hand before swingProgress
    @ModifyVariable(
        method = "renderArmWithItem(Lnet/minecraft/client/player/AbstractClientPlayer;FFLnet/minecraft/world/InteractionHand;FLnet/minecraft/world/item/ItemStack;FLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;I)V",
        at = @At("HEAD"),
        ordinal = 0,
        argsOnly = true
    )
    private InteractionHand ravex$captureSwingHand(InteractionHand hand) {
        capturedHand = hand;
        ravex.utility.shaders.HandRenderState.set(hand);
        return hand;
    }

    // capture item stack
    @ModifyVariable(
        method = "renderArmWithItem(Lnet/minecraft/client/player/AbstractClientPlayer;FFLnet/minecraft/world/InteractionHand;FLnet/minecraft/world/item/ItemStack;FLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;I)V",
        at = @At("HEAD"),
        ordinal = 0,
        argsOnly = true
    )
    private ItemStack ravex$captureStack(ItemStack stack) {
        capturedStack = stack;
        return stack;
    }

    // modify swingProgress after the hand capture
    @ModifyVariable(
        method = "renderArmWithItem(Lnet/minecraft/client/player/AbstractClientPlayer;FFLnet/minecraft/world/InteractionHand;FLnet/minecraft/world/item/ItemStack;FLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;I)V",
        at = @At("HEAD"),
        ordinal = 2,
        argsOnly = true
    )
    private float modifySwingProgress(float swingProgress) {
        if (capturedPlayer == null) {
            capturedSwingProgress = swingProgress;
            return swingProgress;
        }

        boolean isSelf = MinecraftWrapper.getWrapper().getPlayer() == capturedPlayer;

        if (Modules.enabled(NoSwing.class)) {
            capturedSwingProgress = swingProgress;
            if (Modules.get(NoSwing.class).self && isSelf) return 1.0f;
            if (Modules.get(NoSwing.class).others && !isSelf) return 1.0f;
            return swingProgress;
        }


        peakSwingProgress = 0f;
        capturedSwingProgress = swingProgress;
        return swingProgress;
    }

    @ModifyVariable(
        method = "renderArmWithItem(Lnet/minecraft/client/player/AbstractClientPlayer;FFLnet/minecraft/world/InteractionHand;FLnet/minecraft/world/item/ItemStack;FLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;I)V",
        at = @At("HEAD"),
        ordinal = 3,
        argsOnly = true
    )
    private float modifyEquipProgress(float equipProgress) {
        if (!Modules.enabled(SwingAnimation.class)) return equipProgress;
        if (capturedStack != null && capturedStack.is(net.minecraft.world.item.Items.FILLED_MAP)) return equipProgress;
        if ("Swipe".equals(Modules.get(SwingAnimation.class).mode)) return 0.0f;
        return equipProgress;
    }

    @Inject(
        method = "applyItemArmTransform(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/world/entity/HumanoidArm;F)V",
        at = @At("RETURN")
    )
    private void onApplyItemArmTransformReturn(PoseStack poseStack, HumanoidArm arm, float f, CallbackInfo ci) {
        if (capturedStack != null && capturedStack.is(net.minecraft.world.item.Items.FILLED_MAP)) {
            return;
        }
        if (Modules.enabled(SwingAnimation.class) && !Modules.enabled(NoSwing.class)) {
            String mode = Modules.get(SwingAnimation.class).mode;
            if ("Default".equals(mode) || "Akrien".equals(mode) || "Swipe".equals(mode) || "Rich".equals(mode) || "WexSide".equals(mode) || "Wex".equals(mode)) return;
        }
        applyViewModel(poseStack, arm);
    }

    @Inject(
        method = "renderArmWithItem(Lnet/minecraft/client/player/AbstractClientPlayer;FFLnet/minecraft/world/InteractionHand;FLnet/minecraft/world/item/ItemStack;FLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;I)V",
        at = @At("HEAD"),
        cancellable = true
    )
    private void onRenderArmWithItem(AbstractClientPlayer player, float partialTick, float pitch,
                                      InteractionHand hand, float swingProgress, ItemStack stack,
                                      float equipProgress, PoseStack poseStack,
                                      SubmitNodeCollector collector, int light, CallbackInfo ci) {
        capturedPlayer = player;

        ViewModel vm = Modules.get(ViewModel.class);
        if (Modules.enabled(ViewModel.class)) {
            if (hand == InteractionHand.MAIN_HAND && vm.hideMainHand) {
                ci.cancel();
                return;
            }
            if (hand == InteractionHand.OFF_HAND && vm.hideOffHand) {
                ci.cancel();
                return;
            }
        }

        if (!Modules.enabled(SwingAnimation.class) || Modules.enabled(NoSwing.class) || stack.isEmpty() || stack.is(net.minecraft.world.item.Items.FILLED_MAP)) {
            capturedStack = null;
            return;
        }
        if ("Vanilla".equals(Modules.get(SwingAnimation.class).mode)) {
            capturedStack = null;
            return;
        }
        if (hand != InteractionHand.MAIN_HAND) {
            capturedStack = null;
            return;
        }
        // using item: that hand keeps the vanilla pose
        if (PlayerUtility.isUsingItem(player) && player.getUsedItemHand() == hand) {
            capturedStack = null;
            return;
        }

        ci.cancel();

        String mode = Modules.get(SwingAnimation.class).mode;
        HumanoidArm arm = player.getMainArm();
        boolean rightHand = arm == HumanoidArm.RIGHT;

        poseStack.pushPose();

        float ep = (capturedSwingProgress > 0f) ? 0f : equipProgress;
        switch (mode) {
            case "Default" -> Modules.get(SwingAnimation.class).applyDefault(poseStack, capturedSwingProgress, ep, rightHand);
            case "Akrien"  -> Modules.get(SwingAnimation.class).applyFourteen(poseStack, capturedSwingProgress, ep);
            case "Swipe"   -> Modules.get(SwingAnimation.class).applySwipe(poseStack, capturedSwingProgress, ep);
            case "Rich"    -> Modules.get(SwingAnimation.class).applyRich(poseStack, capturedSwingProgress, ep, rightHand);
            case "WexSide", "Wex" -> Modules.get(SwingAnimation.class).applyWexSide(poseStack, capturedSwingProgress);
        }

        applyViewModel(poseStack, arm);

        ItemDisplayContext context = rightHand
            ? ItemDisplayContext.FIRST_PERSON_RIGHT_HAND
            : ItemDisplayContext.FIRST_PERSON_LEFT_HAND;

        renderItem(player, stack, context, poseStack, collector, light);

        poseStack.popPose();
        capturedStack = null;
    }

    @Inject(method = "tick", at = @At("TAIL"))
    private void onTickTail(CallbackInfo ci) {
        if (Modules.enabled(SwingAnimation.class)) {
            String mode = Modules.get(SwingAnimation.class).mode;
            if ("Default".equals(mode) || "Akrien".equals(mode)) {
                LocalPlayer player = MinecraftWrapper.getWrapper().getPlayer();
                if (player != null) {
                    if (mainHandItem != null && mainHandItem.getItem() == InventoryUtility.getMainHand(player).getItem()) {
                        mainHandHeight = 1.0f;
                        oMainHandHeight = 1.0f;
                        mainHandItem = InventoryUtility.getMainHand(player);
                    }
                    if (offHandItem != null && offHandItem.getItem() == InventoryUtility.getOffhand(player).getItem()) {
                        offHandHeight = 1.0f;
                        oOffHandHeight = 1.0f;
                        offHandItem = InventoryUtility.getOffhand(player);
                    }
                }
            }
        }
    }
}
