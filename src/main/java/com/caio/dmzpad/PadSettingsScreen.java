package com.caio.dmzpad;

import net.minecraft.ChatFormatting;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/** Menu para remapear o controle: escolha uma ação, aperte o botão (ou combo) no controle e pronto. */
public class PadSettingsScreen extends Screen {
    private static final String[] MODES = {"HOLD", "PRESS", "TAP", "LONG", "DOUBLE"};
    private static final String[] MODE_LABELS = {"Segurar", "Apertar", "Toque", "Seg. longo", "Duplo"};

    private final Screen parent;
    private final PadController ctl;
    private final Minecraft mc = Minecraft.getInstance();

    private int rows;
    private int page;
    private String filter = "";
    private List<String> filtered = new ArrayList<>();

    private EditBox filterBox;
    private Button[] bindBtn, modeBtn, clearBtn;
    private final String[] rowAction = new String[64];
    private Button restoreBtn;
    private boolean confirmRestore;

    private String capturing;
    private final EnumSet<PadButton> captured = EnumSet.noneOf(PadButton.class);
    private final EnumSet<PadButton> captureMask = EnumSet.noneOf(PadButton.class);
    private String message = "";

    public PadSettingsScreen(Screen parent) {
        super(Component.literal("DMZ Pad - Controles"));
        this.parent = parent;
        this.ctl = PadController.INSTANCE;
    }

    // ------------------------------------------------------------------ montagem

    @Override
    protected void init() {
        if (ctl == null || ctl.config() == null) {
            message = "Controle ainda não inicializado. Entre no jogo e tente de novo.";
        }
        int left = this.width / 2 - 230;
        rows = Math.max(3, Math.min(14, (this.height - 60 - 70) / 22));
        bindBtn = new Button[rows];
        modeBtn = new Button[rows];
        clearBtn = new Button[rows];

        filterBox = new EditBox(this.font, left, 34, 130, 18, Component.literal("Filtro"));
        filterBox.setValue(filter);
        filterBox.setHint(Component.literal("Filtrar ações..."));
        filterBox.setResponder(s -> {
            filter = s;
            page = 0;
            refresh();
        });
        addRenderableWidget(filterBox);

        addRenderableWidget(Button.builder(Component.literal(padLabel()), b -> {
            if (cfg() != null) {
                int j = cfg().preferredJoystick + 1;
                if (j > 3) j = -1;
                cfg().preferredJoystick = j;
                b.setMessage(Component.literal(padLabel()));
                if (ctl != null) ctl.pad().forceRescan();
                save();
            }
        }).bounds(left + 134, 33, 90, 20).build());
        addRenderableWidget(Button.builder(Component.literal("Sem foco: " + onOff(unfocused())), b -> {
            if (cfg() != null) {
                cfg().pollUnfocused = !cfg().pollUnfocused;
                b.setMessage(Component.literal("Sem foco: " + onOff(cfg().pollUnfocused)));
                save();
            }
        }).bounds(left + 228, 33, 100, 20).build());

        addRenderableWidget(Button.builder(Component.literal("<"), b -> { page--; refresh(); })
                .bounds(left + 330, 33, 20, 20).build());
        addRenderableWidget(Button.builder(Component.literal(">"), b -> { page++; refresh(); })
                .bounds(left + 435, 33, 20, 20).build());

        for (int i = 0; i < rows; i++) {
            final int row = i;
            int y = 60 + i * 22;
            bindBtn[i] = Button.builder(Component.literal("—"), b -> startCapture(rowAction[row]))
                    .bounds(left + 205, y, 150, 20).build();
            modeBtn[i] = Button.builder(Component.literal(""), b -> cycleMode(rowAction[row]))
                    .bounds(left + 360, y, 70, 20).build();
            clearBtn[i] = Button.builder(Component.literal("X"), b -> clearBinding(rowAction[row]))
                    .bounds(left + 435, y, 20, 20).build();
            addRenderableWidget(bindBtn[i]);
            addRenderableWidget(modeBtn[i]);
            addRenderableWidget(clearBtn[i]);
        }

        int by = this.height - 26;
        restoreBtn = Button.builder(Component.literal("Restaurar padrão"), b -> restoreDefaults())
                .bounds(left, by, 112, 20).build();
        addRenderableWidget(restoreBtn);
        addRenderableWidget(Button.builder(Component.literal("Log: " + onOff(debug())), b -> {
            if (cfg() != null) {
                cfg().debugLog = !cfg().debugLog;
                b.setMessage(Component.literal("Log: " + onOff(cfg().debugLog)));
                save();
            }
        }).bounds(left + 116, by, 90, 20).build());
        addRenderableWidget(Button.builder(Component.literal("Inverter Y: " + onOff(invertY())), b -> {
            if (cfg() != null) {
                cfg().invertY = !cfg().invertY;
                b.setMessage(Component.literal("Inverter Y: " + onOff(cfg().invertY)));
                save();
            }
        }).bounds(left + 210, by, 120, 20).build());
        addRenderableWidget(Button.builder(Component.literal("Concluído"), b -> onClose())
                .bounds(left + 346, by, 110, 20).build());

        refresh();
    }

    private PadConfig cfg() { return ctl == null ? null : ctl.config(); }
    private boolean debug() { return cfg() != null && cfg().debugLog; }
    private String padLabel() {
        int j = cfg() == null ? -1 : cfg().preferredJoystick;
        return "Controle: " + (j < 0 ? "auto" : String.valueOf(j + 1));
    }
    private boolean unfocused() { return cfg() != null && cfg().pollUnfocused; }
    private boolean invertY() { return cfg() != null && cfg().invertY; }
    private static String onOff(boolean b) { return b ? "SIM" : "NÃO"; }

    private void save() {
        if (ctl != null) ctl.applyConfig();
    }

    // ------------------------------------------------------------------ lista de ações

    private List<String> allActions() {
        Set<String> names = new LinkedHashSet<>();
        for (KeyMapping km : mc.options.keyMappings) names.add(km.getName());
        if (cfg() != null) names.addAll(cfg().bindings.keySet());
        names.add("@hotbar_prev");
        names.add("@hotbar_next");
        names.add("@pause");
        List<String> list = new ArrayList<>(names);
        list.sort(Comparator.comparingInt(this::priority).thenComparing(n -> n));
        return list;
    }

    private int priority(String n) {
        if (n.contains("dragonminez")) return 0;
        if (n.contains("dmz")) return 1;
        if (n.startsWith("@")) return 2;
        KeyMapping km = ctl == null ? null : ctl.keys().find(n);
        if (km != null && km.getCategory().startsWith("key.categories.")) return 2;
        return 3;
    }

    private String label(String n) {
        switch (n) {
            case "@hotbar_prev": return "Hotbar: slot anterior";
            case "@hotbar_next": return "Hotbar: próximo slot";
            case "@pause": return "Pausar o jogo";
            default: return Component.translatable(n).getString();
        }
    }

    private void refresh() {
        String f = filter.toLowerCase(Locale.ROOT);
        filtered = new ArrayList<>();
        for (String n : allActions()) {
            if (f.isEmpty() || n.toLowerCase(Locale.ROOT).contains(f) || label(n).toLowerCase(Locale.ROOT).contains(f)) {
                filtered.add(n);
            }
        }
        int pages = Math.max(1, (filtered.size() + rows - 1) / rows);
        page = Math.max(0, Math.min(page, pages - 1));
        for (int i = 0; i < rows; i++) {
            int idx = page * rows + i;
            boolean has = idx < filtered.size();
            rowAction[i] = has ? filtered.get(idx) : null;
            bindBtn[i].visible = has;
            modeBtn[i].visible = has;
            clearBtn[i].visible = has;
            if (!has) continue;
            String a = rowAction[i];
            List<String> specs = specs(a);
            boolean isCap = a.equals(capturing);
            bindBtn[i].setMessage(Component.literal(isCap ? "> Aperte no controle <" : (specs.isEmpty() ? "—" : describeButtons(specs))));
            modeBtn[i].active = !specs.isEmpty() && !isCap;
            modeBtn[i].setMessage(Component.literal(specs.isEmpty() ? "" : MODE_LABELS[modeIndex(specs.get(0))]));
            clearBtn[i].active = !specs.isEmpty();
        }
    }

    private List<String> specs(String action) {
        if (cfg() == null) return new ArrayList<>();
        List<String> l = cfg().bindings.get(action);
        return l == null ? new ArrayList<>() : l;
    }

    private static String buttonsOf(String spec) {
        int c = spec.lastIndexOf(':');
        return c >= 0 ? spec.substring(0, c) : spec;
    }

    private static String modeOf(String spec) {
        int c = spec.lastIndexOf(':');
        return c >= 0 ? spec.substring(c + 1).trim().toUpperCase(Locale.ROOT) : "HOLD";
    }

    private static int modeIndex(String spec) {
        String m = modeOf(spec);
        for (int i = 0; i < MODES.length; i++) if (MODES[i].equals(m)) return i;
        return 0;
    }

    private static String describeButtons(List<String> specs) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < specs.size(); i++) {
            if (i > 0) sb.append(" | ");
            sb.append(buttonsOf(specs.get(i)).replace("+", " + "));
        }
        return sb.toString();
    }

    // ------------------------------------------------------------------ edição

    private void startCapture(String action) {
        if (action == null) return;
        capturing = action;
        captured.clear();
        captureMask.clear();
        if (ctl != null) captureMask.addAll(ctl.pad().pressed);
        PadController.capturing = true;
        message = "Aperte e solte o botão (ou combo) no controle. ESC cancela.";
        refresh();
    }

    private void endCapture() {
        capturing = null;
        captured.clear();
        PadController.capturing = false;
    }

    private void finishCapture() {
        String action = capturing;
        List<PadButton> list = new ArrayList<>(captured);
        list.sort(Comparator.comparingInt(Enum::ordinal));
        StringBuilder sb = new StringBuilder();
        for (PadButton b : list) {
            if (sb.length() > 0) sb.append('+');
            sb.append(b.name());
        }
        List<String> old = specs(action);
        String mode = old.isEmpty() ? "HOLD" : modeOf(old.get(0));
        String spec = sb + ":" + mode;
        List<String> now = new ArrayList<>();
        now.add(spec);
        cfg().bindings.put(action, now);
        endCapture();
        message = conflictMessage(action, sb.toString(), mode);
        save();
        refresh();
    }

    private String conflictMessage(String action, String buttons, String mode) {
        List<String> others = new ArrayList<>();
        for (var e : cfg().bindings.entrySet()) {
            if (e.getKey().equals(action)) continue;
            for (String s : e.getValue()) {
                if (buttonsOf(s).equalsIgnoreCase(buttons)) others.add(label(e.getKey()) + " (" + MODE_LABELS[modeIndex(s)] + ")");
            }
        }
        if (others.isEmpty()) return "Salvo: " + buttons.replace("+", " + ");
        return "Aviso: " + buttons.replace("+", " + ") + " também é usado em: " + String.join(", ", others);
    }

    private void cycleMode(String action) {
        if (action == null || cfg() == null) return;
        List<String> l = new ArrayList<>(specs(action));
        if (l.isEmpty()) return;
        String s = l.get(0);
        int next = (modeIndex(s) + 1) % MODES.length;
        l.set(0, buttonsOf(s) + ":" + MODES[next]);
        cfg().bindings.put(action, l);
        save();
        refresh();
    }

    private void clearBinding(String action) {
        if (action == null || cfg() == null) return;
        cfg().bindings.remove(action);
        message = "Removido: " + label(action);
        save();
        refresh();
    }

    private void restoreDefaults() {
        if (cfg() == null) return;
        if (!confirmRestore) {
            confirmRestore = true;
            restoreBtn.setMessage(Component.literal("Clique p/ confirmar"));
            return;
        }
        confirmRestore = false;
        restoreBtn.setMessage(Component.literal("Restaurar padrão"));
        cfg().bindings = PadConfig.defaultBindings();
        message = "Layout padrão restaurado.";
        save();
        refresh();
    }

    // ------------------------------------------------------------------ eventos

    @Override
    public boolean keyPressed(int key, int scan, int mods) {
        if (capturing != null) {
            if (key == GLFW.GLFW_KEY_ESCAPE) {
                endCapture();
                message = "Captura cancelada.";
                refresh();
            }
            return true;
        }
        return super.keyPressed(key, scan, mods);
    }

    @Override
    public void onClose() {
        endCapture();
        mc.setScreen(parent);
    }

    @Override
    public void removed() {
        PadController.capturing = false;
        super.removed();
    }

    // ------------------------------------------------------------------ desenho

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partial) {
        // captura do botão do controle
        if (capturing != null && ctl != null) {
            EnumSet<PadButton> raw = ctl.pad().pressed;
            captureMask.retainAll(raw);
            EnumSet<PadButton> p = EnumSet.copyOf(raw);
            p.removeAll(captureMask);
            captured.addAll(p);
            if (p.isEmpty() && !captured.isEmpty()) {
                finishCapture();
            }
        }

        this.renderBackground(g);
        super.render(g, mouseX, mouseY, partial);

        int left = this.width / 2 - 230;
        g.drawCenteredString(this.font, this.title, this.width / 2, 10, 0xFFFFFF);

        // status do controle
        String status;
        if (ctl == null || !ctl.pad().connected) {
            status = "Nenhum controle detectado";
        } else {
            status = "Controle: " + ctl.pad().name + "   Botões: " + (ctl.pad().pressed.isEmpty() ? "-" : ctl.pad().pressed.toString());
        }
        g.drawCenteredString(this.font, status, this.width / 2, 22, 0xFFAAAAAA);

        int pages = Math.max(1, (filtered.size() + rows - 1) / rows);
        g.drawCenteredString(this.font, (page + 1) + "/" + pages, left + 392, 38, 0xFFFFFF);

        for (int i = 0; i < rows; i++) {
            String a = rowAction[i];
            if (a == null) continue;
            int y = 60 + i * 22 + 6;
            KeyMapping km = ctl == null ? null : ctl.keys().find(a);
            boolean special = a.startsWith("@");
            int color = (km == null && !special) ? 0xFFFF5555 : (hasDuplicate(a) ? 0xFFFFAA00 : 0xFFFFFFFF);
            String name = this.font.plainSubstrByWidth(label(a), 130);
            g.drawString(this.font, name, left, y, color, false);
            String info;
            if (special) info = "";
            else if (km == null) info = "(não existe)";
            else info = "[" + (km.isUnbound() ? "sem tecla" : km.getTranslatedKeyMessage().getString()) + "]";
            g.drawString(this.font, this.font.plainSubstrByWidth(info, 70), left + 133, y, 0xFF888888, false);
        }

        if (!message.isEmpty()) {
            g.drawCenteredString(this.font, this.font.plainSubstrByWidth(message, this.width - 20), this.width / 2, this.height - 40, 0xFFFFDD55);
        }
    }

    /** Laranja = outra ação usa os mesmos botões com o mesmo modo (as duas disparam juntas). */
    private boolean hasDuplicate(String action) {
        if (cfg() == null) return false;
        for (String s : specs(action)) {
            for (var e : cfg().bindings.entrySet()) {
                if (e.getKey().equals(action)) continue;
                for (String o : e.getValue()) {
                    if (buttonsOf(o).equalsIgnoreCase(buttonsOf(s)) && modeOf(o).equals(modeOf(s))) return true;
                }
            }
        }
        return false;
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
