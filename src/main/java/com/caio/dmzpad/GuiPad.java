package com.caio.dmzpad;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.Slot;
import net.minecraftforge.client.event.ScreenEvent;
import net.minecraftforge.common.MinecraftForge;
import org.lwjgl.glfw.GLFW;

import java.util.EnumSet;

/**
 * Modo "tela aberta" (inventário, menus): analógico esquerdo move o cursor,
 * A = clique esquerdo, X = clique direito, Y = shift+clique, B/Start = ESC, D-pad = setas,
 * analógico direito e LB/RB = rolagem. LT = cursor lento, RT = cursor rápido.
 */
final class GuiPad {
    private boolean init;
    private double vx, vy;
    private int heldMouse = -1;
    private Screen heldScreen;
    private final EnumSet<PadButton> prev = EnumSet.noneOf(PadButton.class);
    private final long[] nextRepeat = new long[4];
    private double scrollAcc;

    void reset() {
        init = false;
        heldMouse = -1;
        heldScreen = null;
        prev.clear();
        scrollAcc = 0;
    }

    void frame(Minecraft mc, Screen screen, PadInput in, EnumSet<PadButton> pressed, PadConfig cfg, float dt, long now) {
        double winW = mc.getWindow().getScreenWidth();
        double winH = mc.getWindow().getScreenHeight();

        if (!init) {
            vx = mc.mouseHandler.xpos();
            vy = mc.mouseHandler.ypos();
            init = true;
            prev.clear();
            prev.addAll(pressed);
        }
        if (heldScreen != screen) {
            heldMouse = -1;
            heldScreen = screen;
        }

        // --- roda radial: analógico direito posiciona o cursor a partir do centro ---
        boolean radial = isRadial(screen, cfg);
        float rmag = (float) Math.sqrt(in.rx * in.rx + in.ry * in.ry);
        boolean radialActive = radial && rmag > 0.05f;
        if (radialActive) {
            float scale = radialScale(screen, mc);
            double guiR = Math.min(1f, rmag) * cfg.radialMaxUnits * scale;
            double gcx = mc.getWindow().getGuiScaledWidth() / 2.0;
            double gcy = mc.getWindow().getGuiScaledHeight() / 2.0;
            double tgx = gcx + (in.rx / rmag) * guiR;
            double tgy = gcy + (in.ry / rmag) * guiR;
            vx = Math.max(0, Math.min(winW - 1, tgx * winW / mc.getWindow().getGuiScaledWidth()));
            vy = Math.max(0, Math.min(winH - 1, tgy * winH / mc.getWindow().getGuiScaledHeight()));
            GLFW.glfwSetCursorPos(mc.getWindow().getWindow(), vx, vy);
            screen.mouseMoved(toGuiX(mc, vx), toGuiY(mc, vy));
        }

        // --- cursor ---
        float speedMul = pressed.contains(PadButton.RT) ? 2.2f : (pressed.contains(PadButton.LT) ? 0.35f : 1f);
        double dx = in.lx * cfg.cursorSpeed * speedMul * dt;
        double dy = in.ly * cfg.cursorSpeed * speedMul * dt;
        if (!radialActive && (dx != 0 || dy != 0)) {
            vx = Math.max(0, Math.min(winW - 1, vx + dx));
            vy = Math.max(0, Math.min(winH - 1, vy + dy));
            GLFW.glfwSetCursorPos(mc.getWindow().getWindow(), vx, vy);
            double gx = toGuiX(mc, vx), gy = toGuiY(mc, vy);
            screen.mouseMoved(gx, gy);
            if (heldMouse >= 0) {
                screen.mouseDragged(gx, gy, heldMouse, toGuiX(mc, dx), toGuiY(mc, dy));
            }
        }
        double gx = toGuiX(mc, vx), gy = toGuiY(mc, vy);

        // --- rolagem ---
        if (!radial) scrollAcc += -in.ry * 14.0 * dt;
        while (scrollAcc >= 1.0) { scroll(screen, gx, gy, 1.0); scrollAcc -= 1.0; }
        while (scrollAcc <= -1.0) { scroll(screen, gx, gy, -1.0); scrollAcc += 1.0; }

        // --- botões (bordas) ---
        for (PadButton b : PadButton.values()) {
            boolean now1 = pressed.contains(b);
            boolean was = prev.contains(b);
            if (now1 == was) continue;
            if (now1) onPress(mc, screen, b, gx, gy);
            else onRelease(screen, b, gx, gy);
            if (mc.screen != screen) break; // a tela mudou (fechou/abriu outra)
        }

        // --- D-pad com repetição ---
        PadButton[] dpad = {PadButton.DUP, PadButton.DDOWN, PadButton.DLEFT, PadButton.DRIGHT};
        int[] keys = {GLFW.GLFW_KEY_UP, GLFW.GLFW_KEY_DOWN, GLFW.GLFW_KEY_LEFT, GLFW.GLFW_KEY_RIGHT};
        for (int i = 0; i < 4; i++) {
            if (mc.screen != screen) break;
            if (pressed.contains(dpad[i])) {
                if (!prev.contains(dpad[i])) {
                    nextRepeat[i] = now + 350;
                } else if (now >= nextRepeat[i]) {
                    nextRepeat[i] = now + 100;
                    screen.keyPressed(keys[i], 0, 0);
                }
            }
        }

        prev.clear();
        prev.addAll(pressed);
    }

    private static boolean isRadial(Screen screen, PadConfig cfg) {
        if (cfg.radialScreens == null) return false;
        String n = screen.getClass().getName();
        for (String part : cfg.radialScreens) {
            if (part != null && !part.isEmpty() && n.contains(part)) return true;
        }
        return false;
    }

    private java.lang.reflect.Method scaleMethod;
    private Class<?> scaleMethodFor;

    /** Escala (pixels de GUI por unidade) usada pela roda do DMZ; consulta o próprio método do menu. */
    private float radialScale(Screen screen, Minecraft mc) {
        try {
            if (scaleMethodFor != screen.getClass()) {
                scaleMethodFor = screen.getClass();
                scaleMethod = null;
                for (Class<?> c = screen.getClass(); c != null && scaleMethod == null; c = c.getSuperclass()) {
                    try {
                        java.lang.reflect.Method m = c.getDeclaredMethod("computeDynamicScale", int.class, int.class);
                        m.setAccessible(true);
                        scaleMethod = m;
                    } catch (NoSuchMethodException ignored) {
                    }
                }
            }
            if (scaleMethod != null) {
                Object r = scaleMethod.invoke(screen, mc.getWindow().getGuiScaledWidth(), mc.getWindow().getGuiScaledHeight());
                if (r instanceof Float f && f > 0f) return f;
            }
        } catch (Throwable ignored) {
        }
        return 1.0f;
    }

    private void onPress(Minecraft mc, Screen screen, PadButton b, double gx, double gy) {
        switch (b) {
            case A:
                mousePress(screen, 0, gx, gy);
                break;
            case X:
                mousePress(screen, 1, gx, gy);
                break;
            case Y:
                quickMove(mc, screen);
                break;
            case B:
            case START:
                screen.keyPressed(GLFW.GLFW_KEY_ESCAPE, 0, 0);
                break;
            case DUP:
                screen.keyPressed(GLFW.GLFW_KEY_UP, 0, 0);
                break;
            case DDOWN:
                screen.keyPressed(GLFW.GLFW_KEY_DOWN, 0, 0);
                break;
            case DLEFT:
                screen.keyPressed(GLFW.GLFW_KEY_LEFT, 0, 0);
                break;
            case DRIGHT:
                screen.keyPressed(GLFW.GLFW_KEY_RIGHT, 0, 0);
                break;
            case LB:
                scroll(screen, gx, gy, 1.0);
                break;
            case RB:
                scroll(screen, gx, gy, -1.0);
                break;
            default:
                break;
        }
    }

    private void onRelease(Screen screen, PadButton b, double gx, double gy) {
        if (b == PadButton.A && heldMouse == 0) mouseRelease(screen, 0, gx, gy);
        if (b == PadButton.X && heldMouse == 1) mouseRelease(screen, 1, gx, gy);
    }

    private void mousePress(Screen screen, int button, double gx, double gy) {
        if (MinecraftForge.EVENT_BUS.post(new ScreenEvent.MouseButtonPressed.Pre(screen, gx, gy, button))) {
            return;
        }
        boolean handled = screen.mouseClicked(gx, gy, button);
        MinecraftForge.EVENT_BUS.post(new ScreenEvent.MouseButtonPressed.Post(screen, gx, gy, button, handled));
        heldMouse = button;
    }

    private void mouseRelease(Screen screen, int button, double gx, double gy) {
        heldMouse = -1;
        if (MinecraftForge.EVENT_BUS.post(new ScreenEvent.MouseButtonReleased.Pre(screen, gx, gy, button))) {
            return;
        }
        boolean handled = screen.mouseReleased(gx, gy, button);
        MinecraftForge.EVENT_BUS.post(new ScreenEvent.MouseButtonReleased.Post(screen, gx, gy, button, handled));
    }

    private void scroll(Screen screen, double gx, double gy, double delta) {
        if (MinecraftForge.EVENT_BUS.post(new ScreenEvent.MouseScrolled.Pre(screen, gx, gy, delta))) {
            return;
        }
        screen.mouseScrolled(gx, gy, delta);
        MinecraftForge.EVENT_BUS.post(new ScreenEvent.MouseScrolled.Post(screen, gx, gy, delta));
    }

    private void quickMove(Minecraft mc, Screen screen) {
        if (screen instanceof AbstractContainerScreen<?> acs && mc.gameMode != null && mc.player != null) {
            Slot slot = acs.getSlotUnderMouse();
            if (slot != null) {
                mc.gameMode.handleInventoryMouseClick(acs.getMenu().containerId, slot.index, 0, ClickType.QUICK_MOVE, mc.player);
            }
        }
    }

    private static double toGuiX(Minecraft mc, double px) {
        return px * mc.getWindow().getGuiScaledWidth() / mc.getWindow().getScreenWidth();
    }

    private static double toGuiY(Minecraft mc, double py) {
        return py * mc.getWindow().getGuiScaledHeight() / mc.getWindow().getScreenHeight();
    }
}
