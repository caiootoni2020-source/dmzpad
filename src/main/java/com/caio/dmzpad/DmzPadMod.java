package com.caio.dmzpad;

import com.mojang.logging.LogUtils;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.IExtensionPoint;
import net.minecraftforge.fml.ModLoadingContext;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.loading.FMLEnvironment;
import org.slf4j.Logger;

/** Mod somente-cliente: lê o controle e injeta as teclas do Minecraft/DMZ. */
@Mod(DmzPadMod.MOD_ID)
public class DmzPadMod {
    public static final String MOD_ID = "dmzpad";
    public static final Logger LOGGER = LogUtils.getLogger();

    public DmzPadMod() {
        // Permite entrar em servidores que não têm este mod.
        ModLoadingContext.get().registerExtensionPoint(IExtensionPoint.DisplayTest.class,
                () -> new IExtensionPoint.DisplayTest(() -> IExtensionPoint.DisplayTest.IGNORESERVERONLY, (remote, isServer) -> true));

        if (FMLEnvironment.dist == Dist.CLIENT) {
            ClientBootstrap.init();
        }
    }
}
