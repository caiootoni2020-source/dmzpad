package com.caio.dmzpad;

import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.controls.ControlsScreen;
import net.minecraft.network.chat.Component;
import net.minecraftforge.client.event.ScreenEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;

/** Adiciona o botão "Controle (DMZ Pad)" em Opções > Controles. */
final class ControlsHook {
    @SubscribeEvent
    public void onInit(ScreenEvent.Init.Post event) {
        if (event.getScreen() instanceof ControlsScreen screen) {
            Button b = Button.builder(Component.literal("Controle (DMZ Pad)"),
                            btn -> screen.getMinecraft().setScreen(new PadSettingsScreen(screen)))
                    .bounds(screen.width - 160, 6, 150, 20).build();
            event.addListener(b);
        }
    }
}
