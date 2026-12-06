package ravex.mixin.render;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.gui.render.state.GuiElementRenderState;
import net.minecraft.client.gui.render.state.GuiRenderState;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import ravex.utility.render.GuiGraphicsBridge;

import java.lang.reflect.Field;
import java.lang.reflect.Method;

@Mixin(GuiGraphics.class)
public abstract class MixinGuiGraphics implements GuiGraphicsBridge {

    @Shadow
    @Final
    GuiRenderState guiRenderState;

    @Unique
    private static Field ravex$scissorStackField;

    @Unique
    private static Method ravex$scissorPeekMethod;

    @Unique
    private static boolean ravex$scissorResolved;

    @Override
    public void ravex$submitGuiElement(GuiElementRenderState state) {
        if (this.guiRenderState != null && state != null) {
            this.guiRenderState.submitGuiElement(state);
        }
    }

    @Override
    public ScreenRectangle ravex$peekScissor() {
        try {
            if (!ravex$scissorResolved) {
                ravex$scissorResolved = true;
                for (Field f : GuiGraphics.class.getDeclaredFields()) {
                    if (f.getType().getSimpleName().contains("ScissorStack")) {
                        f.setAccessible(true);
                        ravex$scissorStackField = f;
                        for (Method m : f.getType().getDeclaredMethods()) {
                            if (m.getParameterCount() == 0 && m.getReturnType() == ScreenRectangle.class) {
                                m.setAccessible(true);
                                ravex$scissorPeekMethod = m;
                                break;
                            }
                        }
                        break;
                    }
                }
            }
            if (ravex$scissorStackField != null && ravex$scissorPeekMethod != null) {
                Object stack = ravex$scissorStackField.get(this);
                if (stack != null) {
                    return (ScreenRectangle) ravex$scissorPeekMethod.invoke(stack);
                }
            }
        } catch (Throwable ignored) {}
        return null;
    }
}
