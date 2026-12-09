package com.caio.dmzpad;

import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.fml.event.lifecycle.FMLClientSetupEvent;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;

final class ClientBootstrap {
    private ClientBootstrap() {}

    static void init() {
        // Só cria o controlador depois que o cliente do Minecraft está pronto.
        FMLJavaModLoadingContext.get().getModEventBus().addListener((FMLClientSetupEvent event) ->
                MinecraftForge.EVENT_BUS.register(new PadController()));
    }
}
