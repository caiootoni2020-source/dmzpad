package com.caio.dmzpad;

import org.lwjgl.glfw.GLFW;
import org.lwjgl.glfw.GLFWGamepadState;

import java.util.EnumSet;
import java.util.Locale;

/** Lê o estado do controle via API de gamepad do GLFW (mapeia Xbox/XInput, DualSense, 8BitDo, etc.). */
final class PadInput {
    private final GLFWGamepadState state = GLFWGamepadState.calloc();
    private int jid = -1;

    /** Força nova busca do controle (usado quando o usuário troca o número). */
    void forceRescan() { jid = -1; }
    private long lastScan;
    private boolean ltSeenRest, rtSeenRest;
    private boolean ltDown, rtDown;

    final EnumSet<PadButton> pressed = EnumSet.noneOf(PadButton.class);
    float lx, ly, rx, ry, lt, rt;
    boolean connected;
    String name = "";

    void poll(PadConfig cfg) {
        pressed.clear();
        lx = ly = rx = ry = lt = rt = 0f;
        connected = false;

        if (jid >= 0 && !(GLFW.glfwJoystickPresent(jid) && GLFW.glfwJoystickIsGamepad(jid))) {
            DmzPadMod.LOGGER.info("[dmzpad] Controle desconectado (jid {}).", jid);
            jid = -1;
            ltSeenRest = rtSeenRest = false;
            ltDown = rtDown = false;
        }
        if (jid < 0) {
            long now = System.currentTimeMillis();
            if (now - lastScan < 1000) return;
            lastScan = now;
            scan(cfg);
            if (jid < 0) return;
        }
        if (!GLFW.glfwGetGamepadState(jid, state)) return;
        connected = true;

        for (PadButton b : PadButton.values()) {
            if (b.glfwIndex >= 0 && state.buttons(b.glfwIndex) == GLFW.GLFW_PRESS) pressed.add(b);
        }

        float dz = cfg.stickDeadzone;
        float[] l = stick(state.axes(GLFW.GLFW_GAMEPAD_AXIS_LEFT_X), state.axes(GLFW.GLFW_GAMEPAD_AXIS_LEFT_Y), dz);
        float[] r = stick(state.axes(GLFW.GLFW_GAMEPAD_AXIS_RIGHT_X), state.axes(GLFW.GLFW_GAMEPAD_AXIS_RIGHT_Y), dz);
        lx = l[0];
        ly = l[1];
        rx = r[0];
        ry = r[1];

        float rawLt = state.axes(GLFW.GLFW_GAMEPAD_AXIS_LEFT_TRIGGER);
        float rawRt = state.axes(GLFW.GLFW_GAMEPAD_AXIS_RIGHT_TRIGGER);
        // Alguns drivers reportam 0 até o gatilho ser tocado; só confia depois de ver o valor de repouso (-1).
        if (rawLt < -0.5f) ltSeenRest = true;
        if (rawRt < -0.5f) rtSeenRest = true;
        lt = ltSeenRest ? (rawLt + 1f) / 2f : 0f;
        rt = rtSeenRest ? (rawRt + 1f) / 2f : 0f;

        float thr = cfg.triggerThreshold;
        ltDown = lt > (ltDown ? thr - 0.1f : thr);
        rtDown = rt > (rtDown ? thr - 0.1f : thr);
        if (ltDown) pressed.add(PadButton.LT);
        if (rtDown) pressed.add(PadButton.RT);
    }

    private void scan(PadConfig cfg) {
        int chosen = -1;
        String want = cfg.preferredName == null ? "" : cfg.preferredName.toLowerCase(Locale.ROOT);
        for (int i = 0; i <= GLFW.GLFW_JOYSTICK_LAST; i++) {
            if (!GLFW.glfwJoystickPresent(i) || !GLFW.glfwJoystickIsGamepad(i)) continue;
            if (cfg.preferredJoystick >= 0) {
                if (i == cfg.preferredJoystick) { chosen = i; break; }
                continue;
            }
            String n = nameOf(i).toLowerCase(Locale.ROOT);
            if (!want.isEmpty()) {
                if (n.contains(want)) { chosen = i; break; }
                if (chosen < 0) chosen = i; // fallback: primeiro gamepad
                continue;
            }
            chosen = i;
            break;
        }
        if (chosen >= 0) {
            jid = chosen;
            name = nameOf(chosen);
            DmzPadMod.LOGGER.info("[dmzpad] Controle conectado: '{}' (jid {}).", name, jid);
        }
    }

    private static String nameOf(int id) {
        String n = GLFW.glfwGetGamepadName(id);
        if (n == null) n = GLFW.glfwGetJoystickName(id);
        return n == null ? "?" : n;
    }

    private static float[] stick(float x, float y, float dz) {
        float m = (float) Math.sqrt(x * x + y * y);
        if (m < dz) return new float[]{0f, 0f};
        float scaled = (Math.min(m, 1f) - dz) / (1f - dz);
        float k = scaled / m;
        return new float[]{x * k, y * k};
    }
}
