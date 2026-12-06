package ravex.utility.render;

import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.gui.render.state.GuiElementRenderState;

public interface GuiGraphicsBridge {
    void ravex$submitGuiElement(GuiElementRenderState state);

    ScreenRectangle ravex$peekScissor();
}
