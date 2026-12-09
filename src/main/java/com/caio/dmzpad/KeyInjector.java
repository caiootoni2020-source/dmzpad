package com.caio.dmzpad;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraftforge.client.event.InputEvent;
import net.minecraftforge.client.settings.KeyModifier;
import net.minecraftforge.common.MinecraftForge;
import org.lwjgl.glfw.GLFW;

import java.io.IOException;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/**
 * Simula o que o teclado faria: marca o KeyMapping como apertado, conta o clique
 * (consumeClick) e dispara o InputEvent.Key do Forge (que o DMZ costuma escutar).
 */
final class KeyInjector {
    private final Map<String, KeyMapping> byName = new HashMap<>();
    private final Set<String> missingLogged = new HashSet<>();

    void index(Minecraft mc) {
        byName.clear();
        for (KeyMapping km : mc.options.keyMappings) {
            byName.put(km.getName(), km);
        }
    }

    KeyMapping find(String name) {
        return byName.get(name);
    }

    /** Teclas sem atalho recebem F13..F25 (teclas que um teclado comum não tem) para usar o caminho normal de entrada. */
    void autoBindUnbound(Minecraft mc, Iterable<String> actionNames) {
        Set<Integer> used = new HashSet<>();
        for (KeyMapping km : mc.options.keyMappings) {
            if (!km.isUnbound() && km.getKey().getType() == InputConstants.Type.KEYSYM) used.add(km.getKey().getValue());
        }
        int next = GLFW.GLFW_KEY_F13;
        boolean changed = false;
        for (String name : actionNames) {
            if (name.startsWith("@")) continue;
            KeyMapping km = byName.get(name);
            if (km == null || !km.isUnbound()) continue;
            while (next <= GLFW.GLFW_KEY_F25 && used.contains(next)) next++;
            if (next > GLFW.GLFW_KEY_F25) {
                DmzPadMod.LOGGER.warn("[dmzpad] Sem teclas virtuais livres para {}; usando só o estado 'apertado'.", name);
                continue;
            }
            km.setKey(InputConstants.Type.KEYSYM.getOrCreate(next));
            used.add(next);
            DmzPadMod.LOGGER.info("[dmzpad] {} estava sem tecla -> {} (virtual).", name, km.getTranslatedKeyMessage().getString());
            changed = true;
        }
        if (changed) {
            KeyMapping.resetMapping();
            mc.options.save();
        }
    }

    void dumpKeys(Minecraft mc, Path file) {
        try (Writer w = Files.newBufferedWriter(file, StandardCharsets.UTF_8)) {
            w.write("# Todos os KeyMappings registrados (nome | categoria | tecla | modificador)\n");
            for (KeyMapping km : mc.options.keyMappings) {
                KeyModifier mod = km.getKeyModifier();
                w.write(km.getName() + " | " + km.getCategory() + " | " + km.getKey().getName() + " | " + mod + "\n");
            }
        } catch (IOException e) {
            DmzPadMod.LOGGER.warn("[dmzpad] Não consegui escrever {}: {}", file, e.toString());
        }
    }

    void set(String action, boolean down, boolean debug) {
        KeyMapping km = byName.get(action);
        if (km == null) {
            if (missingLogged.add(action)) {
                DmzPadMod.LOGGER.warn("[dmzpad] KeyMapping '{}' não existe neste modpack (ignorado).", action);
            }
            return;
        }
        inject(km, down);
        km.setDown(down);
        if (debug) {
            DmzPadMod.LOGGER.info("[dmzpad] {} {}  (tecla={}, isDown={})", down ? "DOWN" : "UP  ", action,
                    km.getKey().getName(), km.isDown());
        }
    }

    static void inject(KeyMapping km, boolean down) {
        if (km.isUnbound()) {
            km.setDown(down);
            return;
        }
        InputConstants.Key key = km.getKey();
        KeyMapping.set(key, down);
        if (down) KeyMapping.click(key);

        if (key.getType() == InputConstants.Type.KEYSYM) {
            int mods = 0;
            KeyModifier m = km.getKeyModifier();
            if (m == KeyModifier.SHIFT) mods |= GLFW.GLFW_MOD_SHIFT;
            else if (m == KeyModifier.CONTROL) mods |= GLFW.GLFW_MOD_CONTROL;
            else if (m == KeyModifier.ALT) mods |= GLFW.GLFW_MOD_ALT;
            int scan = GLFW.glfwGetKeyScancode(key.getValue());
            MinecraftForge.EVENT_BUS.post(new InputEvent.Key(key.getValue(), Math.max(scan, 0),
                    down ? GLFW.GLFW_PRESS : GLFW.GLFW_RELEASE, mods));
        }
    }
}
