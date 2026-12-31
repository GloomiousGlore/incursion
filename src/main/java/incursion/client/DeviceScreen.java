package incursion.client;

import incursion.core.Rules;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;

public class DeviceScreen extends Screen {
    private final List<Integer> picked = new ArrayList<>();
    private int crisis = -1;

    public DeviceScreen() {
        super(Component.literal("Incursion Gauntlet"));
        var s = IncursionClient.status;
        if (s != null && s.a() >= 0) picked.add(s.a());
        if (s != null && s.b() >= 0) picked.add(s.b());
    }

    @Override
    protected void init() {
        var all = Rules.Ability.values();
        int w = Math.min(130, (width - 16) / 3), left = width / 2 - w * 3 / 2, top = 28;
        for (int i = 0; i < all.length; i++) {
            int index = i;
            String label = (picked.contains(i) ? "> " : "") + all[i].label;
            addRenderableWidget(Button.builder(Component.literal(label), b -> {
                if (!picked.remove((Integer) index)) {
                    if (picked.size() == 2) picked.remove(0);
                    picked.add(index);
                }
                rebuildWidgets();
            }).bounds(left + (i % 3) * w, top + (i / 3) * 18, w - 2, 17).build());
        }
        int y = top + 6 * 18 + 34, bw = w * 3 / 4;
        addRenderableWidget(Button.builder(Component.literal("Equip"), b -> {
            if (!picked.isEmpty()) { IncursionClient.send(0, picked.get(0), picked.size() > 1 ? picked.get(1) : -1); onClose(); }
        }).bounds(left, y, bw - 2, 20).build());
        addRenderableWidget(Button.builder(Component.literal(crisis < 0 ? "Crisis: Random" : Rules.Crisis.values()[crisis].label), b -> {
            crisis = crisis == Rules.Crisis.values().length - 1 ? -1 : crisis + 1;
            rebuildWidgets();
        }).bounds(left + bw, y, bw - 2, 20).build());
        boolean control = IncursionClient.status == null || IncursionClient.status.controller();
        Button start = Button.builder(Component.literal("Start"), b -> {
            if (!picked.isEmpty()) IncursionClient.send(0, picked.get(0), picked.size() > 1 ? picked.get(1) : -1);
            IncursionClient.send(1, crisis, 0); onClose();
        }).bounds(left + bw * 2, y, bw - 2, 20).build();
        Button stop = Button.builder(Component.literal("Stop"), b -> { IncursionClient.send(2, 0, 0); onClose(); })
            .bounds(left + bw * 3, y, bw - 2, 20).build();
        start.active = stop.active = control;
        addRenderableWidget(start);
        addRenderableWidget(stop);
        addRenderableWidget(Button.builder(Component.literal("Replay last"), b -> { IncursionClient.send(3, 0, 0); onClose(); })
            .bounds(width / 2 - 50, y + 23, 100, 20).build()).active = control;
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float delta) {
        super.render(g, mouseX, mouseY, delta);
        g.drawCenteredString(font, "Choose one power, or two to combine", width / 2, 12, 0xFFFFFF);
        var all = Rules.Ability.values();
        int y = 28 + 6 * 18 + 3;
        for (int i = 0; i < picked.size(); i++) {
            var a = all[picked.get(i)];
            g.drawCenteredString(font, a.label + " [" + a.domain.name().toLowerCase() + "]: " + a.help, width / 2, y + i * 10, a.color);
        }
        if (picked.size() == 2) {
            var relation = Rules.relation(all[picked.get(0)], all[picked.get(1)]);
            String note = switch (relation) {
                case RESONANCE -> "RESONANCE: more damage, high overload risk";
                case CONFLICT -> "CONFLICT: covers two node types, weaker and harder to aim";
                default -> "BALANCE: covers two node types";
            };
            g.drawCenteredString(font, note, width / 2, y + 21, 0xAAAAAA);
        }
    }

    @Override public boolean isPauseScreen() { return false; }
}
