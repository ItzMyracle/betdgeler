package dev.betledger;

import net.minecraft.client.gui.Click;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.text.Text;

public class ConfirmScreen extends Screen {
    private final String cmd, target;
    private final long amount;
    private final long openedAt = System.currentTimeMillis();
    private int bx, by;

    public ConfirmScreen(String cmd, String target, long amount) {
        super(Text.literal("Confirm payment"));
        this.cmd = cmd; this.target = target; this.amount = amount;
    }

    @Override
    public void render(DrawContext ctx, int mx, int my, float delta) {
        super.render(ctx, mx, my, delta);
        int w = 240, h = 96;
        int x = (width - w) / 2, y = (height - h) / 2;
        int ac = 0xFF000000 | Config.get().accent;
        ctx.fill(x, y, x + w, y + h, 0xF0121519);
        ctx.fill(x, y, x + w, y + 2, ac);
        ctx.drawText(textRenderer, "Confirm large payment", x + 12, y + 10, 0xFFFFFFFF, false);
        ctx.drawText(textRenderer, "Send " + Money.fmt(amount) + " to " + target + "?", x + 12, y + 28, ac, false);
        ctx.drawText(textRenderer, "/" + cmd, x + 12, y + 42, 0xFF8892A0, false);
        boolean ready = System.currentTimeMillis() - openedAt > 800;
        bx = x; by = y;
        button(ctx, x + 12, y + h - 28, 100, 18, ready ? "Send" : "...", ready ? 0xFF2F9E6A : 0xFF3A3F4A, mx, my);
        button(ctx, x + w - 112, y + h - 28, 100, 18, "Cancel", 0xFF8A3B3B, mx, my);
    }

    private void button(DrawContext ctx, int x, int y, int w, int h, String label, int col, int mx, int my) {
        boolean hov = mx >= x && mx < x + w && my >= y && my < y + h;
        ctx.fill(x, y, x + w, y + h, hov ? col | 0x00202020 : col);
        ctx.drawText(textRenderer, label, x + (w - textRenderer.getWidth(label)) / 2, y + 5, 0xFFFFFFFF, false);
    }

    @Override
    public boolean mouseClicked(Click click, boolean doubled) {
        if (click.button() == 0) {
            double mx = click.x(), my = click.y();
            int w = 240, h = 96;
            int y = by + h - 28;
            if (my >= y && my < y + 18) {
                if (mx >= bx + 12 && mx < bx + 112 && System.currentTimeMillis() - openedAt > 800) {
                    close(); BetLedger.sendConfirmed(cmd); return true;
                }
                if (mx >= bx + w - 112 && mx < bx + w - 12) { close(); return true; }
            }
        }
        return super.mouseClicked(click, doubled);
    }

    @Override public boolean shouldPause() { return false; }
}
