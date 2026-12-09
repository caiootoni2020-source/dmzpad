package com.caio.dmzpad;

import org.lwjgl.glfw.GLFW;

import java.util.Locale;

/** Botões do controle no padrão Xbox. DualSense: X=Cross, Y=Triangle, A=Square... (ver README). */
public enum PadButton {
    A(GLFW.GLFW_GAMEPAD_BUTTON_A),
    B(GLFW.GLFW_GAMEPAD_BUTTON_B),
    X(GLFW.GLFW_GAMEPAD_BUTTON_X),
    Y(GLFW.GLFW_GAMEPAD_BUTTON_Y),
    LB(GLFW.GLFW_GAMEPAD_BUTTON_LEFT_BUMPER),
    RB(GLFW.GLFW_GAMEPAD_BUTTON_RIGHT_BUMPER),
    BACK(GLFW.GLFW_GAMEPAD_BUTTON_BACK),
    START(GLFW.GLFW_GAMEPAD_BUTTON_START),
    GUIDE(GLFW.GLFW_GAMEPAD_BUTTON_GUIDE),
    LS(GLFW.GLFW_GAMEPAD_BUTTON_LEFT_THUMB),
    RS(GLFW.GLFW_GAMEPAD_BUTTON_RIGHT_THUMB),
    DUP(GLFW.GLFW_GAMEPAD_BUTTON_DPAD_UP),
    DRIGHT(GLFW.GLFW_GAMEPAD_BUTTON_DPAD_RIGHT),
    DDOWN(GLFW.GLFW_GAMEPAD_BUTTON_DPAD_DOWN),
    DLEFT(GLFW.GLFW_GAMEPAD_BUTTON_DPAD_LEFT),
    /** Gatilhos são eixos; tratados como botões. */
    LT(-1),
    RT(-1);

    public final int glfwIndex;

    PadButton(int glfwIndex) {
        this.glfwIndex = glfwIndex;
    }

    public static PadButton parse(String raw) {
        if (raw == null) return null;
        String s = raw.trim().toUpperCase(Locale.ROOT).replace(" ", "").replace("-", "").replace("_", "");
        switch (s) {
            case "L1": case "LEFTBUMPER": return LB;
            case "R1": case "RIGHTBUMPER": return RB;
            case "L2": case "LEFTTRIGGER": return LT;
            case "R2": case "RIGHTTRIGGER": return RT;
            case "L3": case "LSCLICK": case "LEFTSTICK": return LS;
            case "R3": case "RSCLICK": case "RIGHTSTICK": return RS;
            case "VIEW": case "SELECT": case "SHARE": return BACK;
            case "MENU": case "OPTIONS": return START;
            case "CROSS": return A;
            case "CIRCLE": return B;
            case "SQUARE": return X;
            case "TRIANGLE": return Y;
            case "UP": case "DPADUP": return DUP;
            case "DOWN": case "DPADDOWN": return DDOWN;
            case "LEFT": case "DPADLEFT": return DLEFT;
            case "RIGHT": case "DPADRIGHT": return DRIGHT;
            default:
                try {
                    return PadButton.valueOf(s);
                } catch (IllegalArgumentException e) {
                    return null;
                }
        }
    }
}
