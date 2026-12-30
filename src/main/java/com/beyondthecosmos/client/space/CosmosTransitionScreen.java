package com.beyondthecosmos.client.space;

import java.util.function.BooleanSupplier;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.ReceivingLevelScreen;

/** Live 3D scene while chunks arrive. */
public final class CosmosTransitionScreen extends ReceivingLevelScreen {
    public CosmosTransitionScreen(BooleanSupplier ready, Reason reason) {
        super(ready, reason);
        CosmosTravelView.beginCrossing(ready);
    }
    @Override protected void init() {
        super.init();
        if (minecraft.isWindowActive() && CosmosTravelView.shouldRestoreMouse()) minecraft.mouseHandler.grabMouse();
    }
    @Override
    public void render(GuiGraphics gui, int mouseX, int mouseY, float partialTick) {
        CosmosTravelView.draw(gui, 0);
    }
    @Override public void renderBackground(GuiGraphics gui, int mouseX, int mouseY, float partialTick) {
    }
    @Override public void onClose() { CosmosTravelView.arrived(); super.onClose(); }
}
