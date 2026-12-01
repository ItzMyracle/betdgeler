package dev.betledger;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;

public final class Hud {
    private Hud() {}

    public static void render(DrawContext ctx) {
        Config c = Config.get();
        MinecraftClient mc = MinecraftClient.getInstance();
        if (!c.hud || mc.options.hudHidden || mc.player == null) return;
        Store.Session s = Store.active();
        String text;
        int color;
        if (s == null) { text = "No session"; color = 0xFF9AA4B2; }
        else {
            long net = s.net();
            long out = Store.out(s.payments);
            text = c.hudPercent
                    ? (out == 0 ? "0%" : String.format(java.util.Locale.ROOT, "%+.1f%%", net * 100.0 / out))
                    : Money.signed(net);
            color = net >= 0 ? 0xFF4ADE80 : 0xFFF87171;
        }
        String label = "Session " + text;
        int w = mc.textRenderer.getWidth(label) + 14;
        int x = (ctx.getScaledWindowWidth() - w) / 2;
        ctx.fill(x, 4, x + w, 18, 0xAA101318);
        ctx.fill(x, 17, x + w, 18, color);
        ctx.drawText(mc.textRenderer, label, x + 7, 7, color, false);
    }
}
