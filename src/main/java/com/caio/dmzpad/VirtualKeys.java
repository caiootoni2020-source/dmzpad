package com.caio.dmzpad;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Registro das teclas que o controle está "segurando". O DMZ pergunta ao GLFW se a tecla está fisicamente apertada
 * (InputConstants.isKeyDown) e desliga a ação se a resposta for não; o mixin consulta este registro para responder sim.
 */
public final class VirtualKeys {
    private static final Map<String, Integer> HELD = new ConcurrentHashMap<>();

    private VirtualKeys() {}

    static void set(String action, int keyCode, boolean down) {
        if (down) HELD.put(action, keyCode);
        else HELD.remove(action);
    }

    static void clear() {
        HELD.clear();
    }

    /** Chamado pelo mixin em InputConstants.isKeyDown. */
    public static boolean isHeld(int keyCode) {
        if (HELD.isEmpty()) return false;
        for (int code : HELD.values()) {
            if (code == keyCode) return true;
        }
        return false;
    }
}
