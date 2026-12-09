package net.bbsmc.cninit.mixin.client;

import net.bbsmc.cninit.client.BbsmcCnInitClient;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.multiplayer.JoinMultiplayerScreen;
import net.minecraft.client.gui.screens.worldselection.SelectWorldScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

// 26.2 起界面切换从 Minecraft.setScreen 挪到了 Gui.setScreen（Minecraft.setScreenAndShow 也走这里）
@Mixin(Gui.class)
public class GuiMixin {

    @ModifyVariable(method = "setScreen", at = @At("HEAD"), argsOnly = true)
    private Screen onSetScreen(Screen screen) {
        if (screen instanceof SelectWorldScreen || screen instanceof JoinMultiplayerScreen) {
            Screen redirect = BbsmcCnInitClient.interceptScreen();
            if (redirect != null) {
                return redirect;
            }
        }
        return screen;
    }
}
