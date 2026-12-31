package incursion.client;

import incursion.Incursion;
import incursion.Payloads;
import incursion.core.Rules;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.EntityRendererRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;

public class IncursionClient implements ClientModInitializer {
    static Payloads.Status status;

    @Override
    public void onInitializeClient() {
        EntityRendererRegistry.register(Incursion.SHARD, ShardRenderer::new);
        EntityRendererRegistry.register(Incursion.NODE, NodeRenderer::new);
        ClientPlayNetworking.registerGlobalReceiver(Payloads.Status.TYPE, (s, ctx) -> {
            status = s;
            if (s.open() && ctx.client().screen == null) ctx.client().setScreen(new DeviceScreen());
        });
        ClientPlayConnectionEvents.DISCONNECT.register((h, c) -> status = null);
        HudRenderCallback.EVENT.register((g, delta) -> hud(g));
    }

    private static void hud(GuiGraphics g) {
        Payloads.Status s = status;
        Minecraft mc = Minecraft.getInstance();
        if (s == null || !s.active() || mc.options.hideGui) return;
        int mid = g.guiWidth() / 2;
        var crisis = Rules.Crisis.values()[s.crisis()];
        Rules.Outcome outcome = Rules.Outcome.values()[s.outcome()];
        if (outcome != Rules.Outcome.NONE) {
            String title = switch (outcome) { case SUCCESS -> "WORLDS SEPARATED"; case PARTIAL -> "STABILIZED... BARELY"; default -> "THE WORLDS COLLIDED"; };
            g.drawCenteredString(mc.font, title, mid, g.guiHeight() / 4, outcome == Rules.Outcome.SUCCESS ? 0x55FF88 : outcome == Rules.Outcome.PARTIAL ? 0xFFCC44 : 0xFF4444);
            g.drawCenteredString(mc.font, s.sealed() + " of " + s.total() + " nodes sealed", mid, g.guiHeight() / 4 + 12, 0xFFFFFF);
            return;
        }
        g.drawCenteredString(mc.font, Rules.Stage.values()[s.stage()] + "  -  " + crisis.label, mid, 6, s.stage() >= 3 ? 0xFF5555 : 0xFFFFFF);
        g.drawCenteredString(mc.font, "Sealed " + s.sealed() + "/" + s.total() + "   " + s.seconds() / 60 + ":" + String.format("%02d", s.seconds() % 60), mid, 17, 0xDDDDDD);
        g.fill(mid - 50, 29, mid + 50, 32, 0xAA000000);
        g.fill(mid - 50, 29, mid - 50 + s.overload(), 32, s.overload() > 70 ? 0xFFFF3333 : 0xFF33AAFF);
        if (s.a() >= 0) {
            var all = Rules.Ability.values();
            String name = all[s.a()].label + (s.b() < 0 ? "" : " + " + all[s.b()].label);
            g.drawCenteredString(mc.font, name + (s.cooldown() > 0 ? "  ..." : "  READY"), mid, g.guiHeight() - 62, all[s.a()].color);
        } else g.drawCenteredString(mc.font, "Sneak + use the Gauntlet to choose powers", mid, g.guiHeight() - 62, 0xFFFF55);
    }

    static void send(int type, int a, int b) { ClientPlayNetworking.send(new Payloads.Action(type, a, b)); }
}
