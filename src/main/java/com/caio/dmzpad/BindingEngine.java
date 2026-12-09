package com.caio.dmzpad;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Transforma o conjunto de botões apertados em estados de "ação" (down/up).
 * Combos maiores têm prioridade (LB+X vence X) e cancelam as ações menores que usam os mesmos botões.
 */
final class BindingEngine {
    enum Mode { HOLD, PRESS, TAP, LONG, DOUBLE }

    interface Sink {
        void set(String action, boolean down);
    }

    private static final class Binding {
        final String action;
        final Mode mode;
        boolean hold;
        int pulse;
        long lastPress;

        Binding(String action, Mode mode) {
            this.action = action;
            this.mode = mode;
        }
    }

    private static final class Group {
        final EnumSet<PadButton> set;
        final List<Binding> list = new ArrayList<>();
        boolean active;
        boolean cancelled;
        long since;

        Group(EnumSet<PadButton> set) {
            this.set = set;
        }
    }

    private final List<Group> groups = new ArrayList<>();
    private final Map<String, List<Binding>> byAction = new LinkedHashMap<>();
    private final Map<String, Boolean> state = new LinkedHashMap<>();

    void load(Map<String, List<String>> cfg) {
        groups.clear();
        byAction.clear();
        state.clear();
        Map<EnumSet<PadButton>, Group> bySet = new LinkedHashMap<>();
        for (Map.Entry<String, List<String>> e : cfg.entrySet()) {
            for (String spec : e.getValue()) {
                String s = spec.trim();
                if (s.isEmpty()) continue;
                int colon = s.lastIndexOf(':');
                String btnPart = colon >= 0 ? s.substring(0, colon) : s;
                String modePart = colon >= 0 ? s.substring(colon + 1) : "HOLD";
                Mode mode;
                try {
                    mode = Mode.valueOf(modePart.trim().toUpperCase());
                } catch (IllegalArgumentException ex) {
                    DmzPadMod.LOGGER.warn("[dmzpad] Modo inválido '{}' em {} -> '{}'", modePart, e.getKey(), spec);
                    continue;
                }
                EnumSet<PadButton> set = EnumSet.noneOf(PadButton.class);
                boolean ok = true;
                for (String part : btnPart.split("\\+")) {
                    PadButton b = PadButton.parse(part);
                    if (b == null) {
                        DmzPadMod.LOGGER.warn("[dmzpad] Botão inválido '{}' em {} -> '{}'", part, e.getKey(), spec);
                        ok = false;
                        break;
                    }
                    set.add(b);
                }
                if (!ok || set.isEmpty()) continue;
                Group g = bySet.computeIfAbsent(set, Group::new);
                Binding b = new Binding(e.getKey(), mode);
                g.list.add(b);
                byAction.computeIfAbsent(e.getKey(), k -> new ArrayList<>()).add(b);
                state.put(e.getKey(), false);
            }
        }
        groups.addAll(bySet.values());
        groups.sort(Comparator.comparingInt((Group g) -> g.set.size()).reversed());
    }

    java.util.Set<String> actions() {
        return byAction.keySet();
    }

    void tick(EnumSet<PadButton> pressed, boolean allowNew, long now, PadConfig cfg, Sink sink) {
        EnumSet<PadButton> claimed = EnumSet.noneOf(PadButton.class);

        for (Group g : groups) {
            boolean physical = pressed.containsAll(g.set);
            if (!physical) g.cancelled = false;
            boolean free = Collections.disjoint(g.set, claimed);
            if (physical && !free) g.cancelled = true; // perdeu para um combo maior
            boolean enabled = physical && free && !g.cancelled && (allowNew || g.active);
            if (enabled) claimed.addAll(g.set);

            if (enabled && !g.active) {
                g.active = true;
                g.since = now;
                onPress(g, now, cfg);
            } else if (!enabled && g.active) {
                g.active = false;
                onRelease(g, now, physical, cfg);
            }

            if (g.active) {
                for (Binding b : g.list) {
                    if (b.mode == Mode.LONG) b.hold = now - g.since >= cfg.longMs;
                }
            }
        }

        for (Map.Entry<String, List<Binding>> e : byAction.entrySet()) {
            boolean down = false;
            for (Binding b : e.getValue()) {
                if (b.hold || b.pulse > 0) down = true;
            }
            boolean was = state.get(e.getKey());
            if (down != was) {
                state.put(e.getKey(), down);
                sink.set(e.getKey(), down);
            }
        }
        for (List<Binding> list : byAction.values()) {
            for (Binding b : list) {
                if (b.pulse > 0) b.pulse--;
            }
        }
    }

    private void onPress(Group g, long now, PadConfig cfg) {
        for (Binding b : g.list) {
            switch (b.mode) {
                case HOLD:
                    b.hold = true;
                    break;
                case PRESS:
                    b.pulse = 2;
                    break;
                case DOUBLE:
                    if (b.lastPress != 0 && now - b.lastPress <= cfg.doubleMs) {
                        b.pulse = 2;
                        b.lastPress = 0;
                    } else {
                        b.lastPress = now;
                    }
                    break;
                default:
                    break;
            }
        }
    }

    private void onRelease(Group g, long now, boolean cancelled, PadConfig cfg) {
        for (Binding b : g.list) {
            switch (b.mode) {
                case HOLD:
                case LONG:
                    b.hold = false;
                    break;
                case TAP:
                    if (!cancelled && now - g.since < cfg.tapMs) b.pulse = 2;
                    break;
                default:
                    break;
            }
        }
    }

    void releaseAll(Sink sink) {
        for (Group g : groups) {
            g.active = false;
            g.cancelled = false;
            for (Binding b : g.list) {
                b.hold = false;
                b.pulse = 0;
            }
        }
        for (Map.Entry<String, Boolean> e : state.entrySet()) {
            if (e.getValue()) {
                e.setValue(false);
                sink.set(e.getKey(), false);
            }
        }
    }
}
