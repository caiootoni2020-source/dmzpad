package com.caio.dmzpad;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Configuração em config/dmzpad.json. Apague o arquivo para regenerar os padrões.
 *
 * Formato de cada binding: "BOTÃO[+BOTÃO...]:MODO"
 *   MODO = HOLD (segurado), PRESS (pulso ao apertar), TAP (pulso ao soltar rápido),
 *          LONG (ativo depois de segurar), DOUBLE (pulso no toque duplo).
 * A chave é o nome do KeyMapping (ex.: key.dragonminez.ki_charge) ou uma ação especial (@hotbar_prev, @hotbar_next, @pause).
 */
public final class PadConfig {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();

    public static final int CURRENT_VERSION = 3;
    public int configVersion = CURRENT_VERSION;
    public transient Path path;
    public int preferredJoystick = -1;
    public String preferredName = "";
    /** Tela dividida: continua lendo o controle mesmo com a janela sem foco. */
    public boolean pollUnfocused = false;
    public float stickDeadzone = 0.18f;
    public float triggerThreshold = 0.5f;
    public float cameraSpeed = 240f;
    public float cameraVerticalFactor = 0.8f;
    public float cameraCurve = 1.8f;
    public boolean invertY = false;
    public float cursorSpeed = 900f;
    public float moveKeyThreshold = 0.35f;
    public int tapMs = 300;
    public int longMs = 350;
    public int doubleMs = 350;
    public boolean autoBindUnboundKeys = true;
    /** Ações do DMZ com tecla compartilhada ou com Alt/Ctrl ganham tecla virtual exclusiva (veja dmzpad-original-keys.txt). */
    public boolean isolateKeys = true;
    public boolean debugLog = false;
    /** Telas em que o analógico DIREITO controla o cursor em forma de roda (trecho do nome da classe). */
    public List<String> radialScreens = new ArrayList<>(List.of("UtilityMenuScreen"));
    /** Alcance do analógico na roda, em unidades do menu (anel base 40-86, 1º nível até 128, 2º até 170). */
    public float radialMaxUnits = 130f;
    public Map<String, List<String>> bindings = defaultBindings();

    public static PadConfig load(Path file) {
        PadConfig cfg = null;
        if (Files.exists(file)) {
            try (Reader r = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
                cfg = GSON.fromJson(r, PadConfig.class);
            } catch (Exception e) {
                DmzPadMod.LOGGER.error("[dmzpad] Não consegui ler {}: {}. Usando padrões.", file, e.toString());
            }
        }
        boolean dirty = false;
        if (cfg == null) {
            cfg = new PadConfig();
            dirty = true;
        }
        if (cfg.bindings == null || cfg.configVersion < 2) {
            if (cfg.bindings != null) DmzPadMod.LOGGER.info("[dmzpad] Config antiga (v{}): aplicando o novo layout padrão.", cfg.configVersion);
            cfg.bindings = defaultBindings();
            cfg.configVersion = CURRENT_VERSION;
            dirty = true;
        }
        if (cfg.configVersion < 3) {
            // v3: transformação e "diminuir poder" precisam ser segurados (HOLD), não apertados uma vez.
            for (String action : new String[]{"key.dragonminez.action_key", "key.dragonminez.lower_release"}) {
                List<String> specs = cfg.bindings.get(action);
                if (specs == null) continue;
                List<String> fixed = new ArrayList<>();
                for (String spec : specs) {
                    int c = spec.lastIndexOf(':');
                    fixed.add((c >= 0 ? spec.substring(0, c) : spec) + ":HOLD");
                }
                cfg.bindings.put(action, fixed);
            }
            cfg.configVersion = 3;
            dirty = true;
        }
        cfg.path = file;
        if (dirty) cfg.save();
        return cfg;
    }

    public void save() {
        if (path == null) return;
        try {
            Files.createDirectories(path.getParent());
            try (Writer w = Files.newBufferedWriter(path, StandardCharsets.UTF_8)) {
                GSON.toJson(this, w);
            }
        } catch (IOException e) {
            DmzPadMod.LOGGER.error("[dmzpad] Não consegui salvar {}: {}", path, e.toString());
        }
    }

    private static void put(Map<String, List<String>> m, String action, String... specs) {
        m.computeIfAbsent(action, k -> new ArrayList<>()).addAll(Arrays.asList(specs));
    }

    public static Map<String, List<String>> defaultBindings() {
        Map<String, List<String>> m = new LinkedHashMap<>();

        // ---- Minecraft básico ----
        put(m, "key.attack", "X:HOLD");                 // quebrar bloco / atacar
        put(m, "key.use", "Y:HOLD");                    // usar / colocar bloco
        put(m, "key.jump", "A:HOLD");
        put(m, "key.sprint", "LS:HOLD");
        put(m, "key.sneak", "LB+LS:HOLD");
        put(m, "key.inventory", "DLEFT:TAP");
        put(m, "key.togglePerspective", "DRIGHT:TAP");
        put(m, "key.drop", "RB+DDOWN:PRESS");
        put(m, "key.swapOffhand", "RB+DUP:PRESS");
        put(m, "key.pickItem", "RB+DRIGHT:PRESS");
        put(m, "key.chat", "RB+DLEFT:PRESS");
        put(m, "@hotbar_prev", "LB:TAP");
        put(m, "@hotbar_next", "RB:TAP");
        put(m, "@pause", "START:PRESS");

        // ---- Dragon Mine Z ----
        put(m, "key.dragonminez.ki_charge", "RT:HOLD");              // carregar Ki
        put(m, "key.dragonminez.block_key", "LT:HOLD");              // guarda
        put(m, "key.dragonminez.dash_key", "B:PRESS");               // dash / esquiva
        put(m, "key.dragonminez.fly_key", "A:DOUBLE");               // voar (toque duplo no A)
        put(m, "key.dragonminez.descend", "DDOWN:HOLD");
        put(m, "key.dragonminez.lock_on", "RS:PRESS");
        put(m, "key.dragonminez.stats_menu", "BACK:TAP");
        put(m, "key.dragonminez.utility_menu", "DLEFT:LONG");        // segurar D-pad esquerdo
        put(m, "key.dragonminez.ki_sense", "DRIGHT:LONG");           // segurar D-pad direito
        put(m, "key.dragonminez.instant_transform", "DUP:PRESS");
        put(m, "key.dragonminez.action_key", "LB+RB:HOLD");
        put(m, "key.dragonminez.second_function_key", "BACK+RB:HOLD");
        put(m, "key.dragonminez.lower_release", "LB+DDOWN:HOLD");
        put(m, "key.dragonminez.instant_transmission", "LB+DRIGHT:PRESS");
        put(m, "key.dragonminez.spacepod_menu", "LB+DLEFT:PRESS");
        // Técnicas: LB + A/B/X/Y = slots 1-4 ; RB + A/B/X/Y = slots 5-8
        put(m, "key.dragonminez.technique_slot_1", "LB+X:HOLD");
        put(m, "key.dragonminez.technique_slot_2", "LB+Y:HOLD");
        put(m, "key.dragonminez.technique_slot_3", "LB+B:HOLD");
        put(m, "key.dragonminez.technique_slot_4", "LB+A:HOLD");
        put(m, "key.dragonminez.technique_slot_5", "RB+X:HOLD");
        put(m, "key.dragonminez.technique_slot_6", "RB+Y:HOLD");
        put(m, "key.dragonminez.technique_slot_7", "RB+B:HOLD");
        put(m, "key.dragonminez.technique_slot_8", "RB+A:HOLD");

        // ---- DMZ: Sparking (nomes vindos da lista do Control Flex; ignorados se não existirem) ----
        put(m, "key.dmzsparking.hub", "BACK+DUP:PRESS");
        put(m, "key.dmzsparking.meditate", "BACK+DDOWN:LONG");
        put(m, "key.dmzsparking.lock_cycle", "RB+RS:PRESS");
        put(m, "key.dmzsparking.star_chart", "BACK+DRIGHT:PRESS");
        put(m, "key.dmzsparking.pod_autopilot", "BACK+DLEFT:PRESS");

        // ---- Outros ----
        put(m, "key.curios.open.desc", "BACK+START:PRESS");
        return m;
    }
}
