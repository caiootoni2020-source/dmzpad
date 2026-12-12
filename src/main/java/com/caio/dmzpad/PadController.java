package com.caio.dmzpad;

import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.Input;
import net.minecraft.client.gui.screens.Screen;
import net.minecraftforge.client.event.MovementInputUpdateEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.loading.FMLPaths;

import java.nio.file.Path;
import java.util.EnumSet;

/** Coordena tudo: leitura do controle, ações dentro do jogo, modo de telas, câmera e movimento analógico. */
final class PadController {
    static PadController INSTANCE;
    /** true enquanto o menu de config está capturando um botão: desliga o modo cursor. */
    static volatile boolean capturing;

    private final Minecraft mc = Minecraft.getInstance();

    PadController() {
        INSTANCE = this;
    }

    PadConfig config() { return cfg; }
    PadInput pad() { return input; }
    KeyInjector keys() { return injector; }

    /** Aplica e grava as mudanças feitas no menu. */
    void applyConfig() {
        if (!ready) return;
        cfg.save();
        game.releaseAll(sink);
        game.load(cfg.bindings);
        injector.prepareKeys(mc, game.actions(), cfg, FMLPaths.CONFIGDIR.get().resolve("dmzpad-original-keys.txt"));
    }

    private final PadInput input = new PadInput();
    private final BindingEngine game = new BindingEngine();
    private final GuiPad gui = new GuiPad();
    private final KeyInjector injector = new KeyInjector();

    private PadConfig cfg;
    private boolean ready;

    private boolean lastScreenOpen;
    private final EnumSet<PadButton> gameMask = EnumSet.noneOf(PadButton.class);
    private final EnumSet<PadButton> guiMask = EnumSet.noneOf(PadButton.class);

    private boolean analogActive;
    private final boolean[] moveDown = new boolean[4]; // frente, trás, esquerda, direita (estado injetado)
    private long lastFrameNanos = System.nanoTime();

    private final BindingEngine.Sink sink = (action, down) -> {
        if (action.startsWith("@")) {
            if (down) special(action);
        } else {
            injector.set(action, down, cfg.debugLog);
        }
    };

    private void ensureReady() {
        if (ready) return;
        if (mc.options == null) return;
        Path dir = FMLPaths.CONFIGDIR.get();
        cfg = PadConfig.load(dir.resolve("dmzpad.json"));
        game.load(cfg.bindings);
        injector.index(mc);
        injector.prepareKeys(mc, game.actions(), cfg, dir.resolve("dmzpad-original-keys.txt"));
        injector.dumpKeys(mc, dir.resolve("dmzpad-keys.txt"));
        ready = true;
        DmzPadMod.LOGGER.info("[dmzpad] Pronto. Lista de teclas do jogo em config/dmzpad-keys.txt");
    }

    // ------------------------------------------------------------------ tick (20x/s)

    @SubscribeEvent
    public void onClientTick(TickEvent.ClientTickEvent e) {
        if (e.phase != TickEvent.Phase.END) return;
        ensureReady();
        if (!ready) return;

        input.poll(cfg);
        boolean inWorld = mc.player != null && mc.level != null;
        Screen screen = mc.screen;
        boolean screenOpen = screen != null;

        if (!input.connected || !inWorld || !(mc.isWindowActive() || cfg.pollUnfocused)) {
            analogActive = false;
            releaseMoveKeys();
            game.releaseAll(sink);
            VirtualKeys.clear();
            lastScreenOpen = screenOpen;
            gameMask.clear();
            guiMask.clear();
            return;
        }

        if (screenOpen != lastScreenOpen) {
            // Botões segurados na transição são ignorados pelo modo que "assume" (evita B fechar o menu e já dar dash).
            if (screenOpen) guiMask.addAll(input.pressed);
            else gameMask.addAll(input.pressed);
            lastScreenOpen = screenOpen;
        }
        gameMask.retainAll(input.pressed);
        guiMask.retainAll(input.pressed);

        EnumSet<PadButton> p = EnumSet.copyOf(input.pressed);
        p.removeAll(gameMask);
        game.tick(p, !screenOpen, System.currentTimeMillis(), cfg, sink);

        analogActive = !screenOpen;
        updateMoveKeys(screenOpen);
    }

    /** Mantém os KeyMappings de andar coerentes com o analógico (mods que leem keyUp/keyLeft diretamente). */
    private void updateMoveKeys(boolean screenOpen) {
        float t = cfg.moveKeyThreshold;
        boolean[] want = new boolean[4];
        if (!screenOpen) {
            want[0] = input.ly < -t;
            want[1] = input.ly > t;
            want[2] = input.lx < -t;
            want[3] = input.lx > t;
        }
        KeyMapping[] keys = {mc.options.keyUp, mc.options.keyDown, mc.options.keyLeft, mc.options.keyRight};
        for (int i = 0; i < 4; i++) {
            if (want[i] != moveDown[i]) {
                moveDown[i] = want[i];
                keys[i].setDown(want[i]);
            }
        }
    }

    private void releaseMoveKeys() {
        KeyMapping[] keys = {mc.options.keyUp, mc.options.keyDown, mc.options.keyLeft, mc.options.keyRight};
        for (int i = 0; i < 4; i++) {
            if (moveDown[i]) {
                moveDown[i] = false;
                keys[i].setDown(false);
            }
        }
    }

    private void special(String action) {
        if (mc.player == null) return;
        switch (action) {
            case "@hotbar_prev":
                mc.player.getInventory().selected = (mc.player.getInventory().selected + 8) % 9;
                break;
            case "@hotbar_next":
                mc.player.getInventory().selected = (mc.player.getInventory().selected + 1) % 9;
                break;
            case "@pause":
                mc.pauseGame(false);
                break;
            default:
                DmzPadMod.LOGGER.warn("[dmzpad] Ação especial desconhecida: {}", action);
        }
    }

    // ------------------------------------------------------------------ frame (câmera e cursor)

    @SubscribeEvent
    public void onRenderTick(TickEvent.RenderTickEvent e) {
        if (e.phase != TickEvent.Phase.START) return;
        long nowN = System.nanoTime();
        float dt = Math.min(0.1f, (nowN - lastFrameNanos) / 1_000_000_000f);
        lastFrameNanos = nowN;
        if (!ready) return;

        input.poll(cfg);
        if (!input.connected || mc.player == null || mc.level == null || !(mc.isWindowActive() || cfg.pollUnfocused)) {
            gui.reset();
            return;
        }

        Screen screen = mc.screen;
        if (screen != null) {
            EnumSet<PadButton> p = EnumSet.copyOf(input.pressed);
            p.removeAll(guiMask);
            guiMask.retainAll(input.pressed);
            if (capturing) {
                gui.reset();
                return;
            }
            gui.frame(mc, screen, input, p, cfg, dt, System.currentTimeMillis());
            return;
        }
        gui.reset();

        if (!mc.mouseHandler.isMouseGrabbed()) return;
        float rx = curve(input.rx, cfg.cameraCurve);
        float ry = curve(input.ry, cfg.cameraCurve);
        if (rx == 0f && ry == 0f) return;
        // Entity.turn() multiplica por 0.15 internamente (graus por "unidade de mouse").
        double yaw = rx * cfg.cameraSpeed * dt / 0.15;
        double pitch = ry * cfg.cameraSpeed * cfg.cameraVerticalFactor * dt / 0.15 * (cfg.invertY ? -1 : 1);
        mc.player.turn(yaw, pitch);
    }

    private static float curve(float v, float exp) {
        if (v == 0f) return 0f;
        return Math.signum(v) * (float) Math.pow(Math.abs(v), exp);
    }

    // ------------------------------------------------------------------ movimento analógico

    @SubscribeEvent
    public void onMovementInput(MovementInputUpdateEvent e) {
        if (!ready || !analogActive || !input.connected) return;
        float x = input.lx, y = input.ly;
        if (x == 0f && y == 0f) return;
        Input in = e.getInput();
        float mag = Math.min(1f, (float) Math.sqrt(x * x + y * y));
        float nx = x, ny = y;
        float len = (float) Math.sqrt(x * x + y * y);
        if (len > 0f) {
            nx = x / len * mag;
            ny = y / len * mag;
        }
        float slow = in.shiftKeyDown ? 0.3f : 1f;
        in.forwardImpulse = -ny * slow;
        in.leftImpulse = -nx * slow;
        in.up = ny < -0.1f;
        in.down = ny > 0.1f;
        in.left = nx < -0.1f;
        in.right = nx > 0.1f;
    }
}
