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

    private static final Set<String> VANILLA_CATEGORIES = Set.of(
            "key.categories.gameplay", "key.categories.movement", "key.categories.inventory",
            "key.categories.multiplayer", "key.categories.misc", "key.categories.creative",
            "key.categories.ui", "key.categories.spectator");

    private static boolean isModifierKey(InputConstants.Key key) {
        if (key.getType() != InputConstants.Type.KEYSYM) return false;
        int c = key.getValue();
        return c >= GLFW.GLFW_KEY_LEFT_SHIFT && c <= GLFW.GLFW_KEY_RIGHT_SUPER;
    }

    private static boolean isVanilla(KeyMapping km) {
        return VANILLA_CATEGORIES.contains(km.getCategory());
    }

    private static int nextVirtualCode(Set<Integer> used) {
        for (int c = GLFW.GLFW_KEY_F13; c <= GLFW.GLFW_KEY_F25; c++) {
            if (!used.contains(c)) return c;
        }
        int c = 1000; // códigos que nenhum teclado gera
        while (used.contains(c)) c++;
        return c;
    }

    /**
     * Dá a cada ação do controle (fora as do Minecraft puro) uma tecla virtual exclusiva e sem modificador quando a tecla original:
     *  - não existe, ou
     *  - exige Alt/Ctrl/Shift (o Forge confere o modificador no teclado real, então o controle nunca ativaria), ou
     *  - é compartilhada com outra ação (apertar uma dispararia as duas).
     * Os valores originais ficam em config/dmzpad-original-keys.txt.
     */
    void prepareKeys(Minecraft mc, Iterable<String> actionNames, PadConfig cfg, Path originalsFile) {
        Map<InputConstants.Key, Integer> uses = new HashMap<>();
        Set<Integer> usedCodes = new HashSet<>();
        for (KeyMapping km : mc.options.keyMappings) {
            if (km.isUnbound()) continue;
            uses.merge(km.getKey(), 1, Integer::sum);
            if (km.getKey().getType() == InputConstants.Type.KEYSYM) usedCodes.add(km.getKey().getValue());
        }

        Set<String> alreadySaved = new HashSet<>();
        try {
            if (Files.exists(originalsFile)) {
                for (String line : Files.readAllLines(originalsFile, StandardCharsets.UTF_8)) {
                    int bar = line.indexOf(" | ");
                    if (bar > 0) alreadySaved.add(line.substring(0, bar));
                }
            }
        } catch (IOException ignored) {
        }

        StringBuilder toSave = new StringBuilder();
        boolean changed = false;
        for (String name : actionNames) {
            if (name.startsWith("@")) continue;
            KeyMapping km = byName.get(name);
            if (km == null) continue;

            boolean needs = false;
            String reason = "";
            if (km.isUnbound()) {
                needs = cfg.autoBindUnboundKeys;
                reason = "sem tecla";
            } else if (cfg.isolateKeys && !isVanilla(km)) {
                if (km.getKeyModifier() != KeyModifier.NONE) {
                    needs = true;
                    reason = "exigia " + km.getKeyModifier();
                } else if (isModifierKey(km.getKey())) {
                    needs = true;
                    reason = "era tecla modificadora";
                } else if (uses.getOrDefault(km.getKey(), 0) > 1) {
                    needs = true;
                    reason = "tecla compartilhada";
                }
            }
            if (!needs) continue;

            if (!km.isUnbound()) {
                if (!alreadySaved.contains(name)) {
                    toSave.append(name).append(" | ").append(km.getKey().getName()).append(" | ").append(km.getKeyModifier()).append('\n');
                    alreadySaved.add(name);
                }
                uses.merge(km.getKey(), -1, Integer::sum);
            }
            int code = nextVirtualCode(usedCodes);
            usedCodes.add(code);
            InputConstants.Key vk = InputConstants.Type.KEYSYM.getOrCreate(code);
            km.setKeyModifierAndCode(KeyModifier.NONE, vk);
            uses.merge(vk, 1, Integer::sum);
            DmzPadMod.LOGGER.info("[dmzpad] {} ({}) -> tecla virtual {}", name, reason, vk.getName());
            changed = true;
        }
        if (toSave.length() > 0) {
            try {
                Files.writeString(originalsFile, toSave.toString(), StandardCharsets.UTF_8,
                        java.nio.file.StandardOpenOption.CREATE, java.nio.file.StandardOpenOption.APPEND);
            } catch (IOException e) {
                DmzPadMod.LOGGER.warn("[dmzpad] Não consegui salvar {}: {}", originalsFile, e.toString());
            }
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
        inject(action, km, down);
        km.setDown(down);
        if (debug) {
            DmzPadMod.LOGGER.info("[dmzpad] {} {}  (tecla={}, isDown={})", down ? "DOWN" : "UP  ", action,
                    km.getKey().getName(), km.isDown());
        }
    }

    static void inject(String action, KeyMapping km, boolean down) {
        if (km.isUnbound()) {
            km.setDown(down);
            return;
        }
        InputConstants.Key key = km.getKey();
        // O DMZ confere a tecla física (GLFW); o mixin responde "sim" para estas enquanto o controle as segura.
        if (key.getType() == InputConstants.Type.KEYSYM && !isVanilla(km)) {
            VirtualKeys.set(action, key.getValue(), down);
        }
        KeyMapping.set(key, down);
        if (down) KeyMapping.click(key);

        if (key.getType() == InputConstants.Type.KEYSYM) {
            int mods = 0;
            KeyModifier m = km.getKeyModifier();
            if (m == KeyModifier.SHIFT) mods |= GLFW.GLFW_MOD_SHIFT;
            else if (m == KeyModifier.CONTROL) mods |= GLFW.GLFW_MOD_CONTROL;
            else if (m == KeyModifier.ALT) mods |= GLFW.GLFW_MOD_ALT;
            int scan = key.getValue() <= GLFW.GLFW_KEY_LAST ? GLFW.glfwGetKeyScancode(key.getValue()) : 0;
            MinecraftForge.EVENT_BUS.post(new InputEvent.Key(key.getValue(), Math.max(scan, 0),
                    down ? GLFW.GLFW_PRESS : GLFW.GLFW_RELEASE, mods));
        }
    }
}
