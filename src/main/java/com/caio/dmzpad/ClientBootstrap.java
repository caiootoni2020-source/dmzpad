package com.caio.dmzpad;

import net.minecraftforge.client.ConfigScreenHandler;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.fml.ModLoadingContext;
import net.minecraftforge.fml.event.lifecycle.FMLClientSetupEvent;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;

final class ClientBootstrap {
    private ClientBootstrap() {}

    static void init() {
        // Só cria o controlador depois que o cliente do Minecraft está pronto.
        FMLJavaModLoadingContext.get().getModEventBus().addListener((FMLClientSetupEvent event) -> {
            MinecraftForge.EVENT_BUS.register(new PadController());
            MinecraftForge.EVENT_BUS.register(new ControlsHook());
        });
        // Botão "Config" na lista de mods do Forge.
        ModLoadingContext.get().registerExtensionPoint(ConfigScreenHandler.ConfigScreenFactory.class,
                () -> new ConfigScreenHandler.ConfigScreenFactory((mc, parent) -> new PadSettingsScreen(parent)));
    }
}
