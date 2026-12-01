package dev.betledger;

import net.minecraft.client.gui.Click;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.text.Text;

import java.time.*;
import java.util.*;

/** Main window: sidebar navigation on the left, content on the right. All drawing is manual. */
public class LedgerScreen extends Screen {
    enum Tab { OVERVIEW("Overview"), GRAPH("Graph"), CALENDAR("Calendar"), SESSIONS("Sessions"),
        PLAYERS("Players"), RAKEBACK("Rakeback"), SETTINGS("Settings");
        final String label; Tab(String l) { label = l; } }

    private record Hit(int x, int y, int w, int h, Runnable run) {}

    private static final int[] ACCENTS = {0x3DDCC4, 0x7AA2FF, 0xFFB454, 0xFF6B9A, 0xA78BFA, 0x8BE04A};
    private static final long[] THRESHOLDS = {100_000L, 500_000L, 1_000_000L, 5_000_000L, 10_000_000L, 50_000_000L, 100_000_000L, 1_000_000_000L};
    private static final String[] RANGES = {"Session", "Today", "7 days", "30 days", "All"};

    private static Tab tab = Tab.OVERVIEW;
    private static int graphRange = 0;
    private static boolean candles = false;
    private static int year = LocalDate.now().getYear();
    private static int selectedSession = -1;
    private static int playerSort = 0; // 0 recent 1 best 2 worst 3 volume
    private static boolean resetArmed = false;

    private final List<Hit> hits = new ArrayList<>();
    private int scroll = 0;
    private int px, py, pw, ph, cx, cy, cw, ch;
    private int mouseX, mouseY;
    private String hoverNote = "";

    public LedgerScreen() { super(Text.literal("BetLedger")); }

    private int ac() { return 0xFF000000 | Config.get().accent; }
    private static final int GREEN = 0xFF4ADE80, RED = 0xFFF87171, MUTED = 0xFF8892A0, TEXT = 0xFFE6EAF0;
    private static int netColor(long v) { return v > 0 ? GREEN : v < 0 ? RED : MUTED; }

    // ---------- helpers ----------
    private void rect(DrawContext c, int x, int y, int w, int h, int col) { c.fill(x, y, x + w, y + h, col); }
    private void text(DrawContext c, String s, int x, int y, int col) { c.drawText(textRenderer, s, x, y, col, false); }
    private void textR(DrawContext c, String s, int xRight, int y, int col) { text(c, s, xRight - textRenderer.getWidth(s), y, col); }
    private void textC(DrawContext c, String s, int xc, int y, int col) { text(c, s, xc - textRenderer.getWidth(s) / 2, y, col); }

    private void btn(DrawContext c, int x, int y, int w, int h, String label, boolean active, Runnable r) {
        boolean hov = mouseX >= x && mouseX < x + w && mouseY >= y && mouseY < y + h;
        int bg = active ? ac() : (hov ? 0xFF303644 : 0xFF222733);
        rect(c, x, y, w, h, bg);
        textC(c, label, x + w / 2, y + (h - 8) / 2, active ? 0xFF0E1116 : TEXT);
        hits.add(new Hit(x, y, w, h, r));
    }

    private void toggle(DrawContext c, int xRight, int y, boolean on, Runnable r) {
        int w = 26, h = 12, x = xRight - w;
        rect(c, x, y, w, h, on ? ac() : 0xFF303644);
        rect(c, on ? x + w - 11 : x + 1, y + 1, 10, 10, 0xFFFFFFFF);
        hits.add(new Hit(x, y, w, h, r));
    }

    private void card(DrawContext c, int x, int y, int w, int h) { rect(c, x, y, w, h, 0xFF181C24); }
    private void label(DrawContext c, String s, int x, int y) { text(c, s.toUpperCase(Locale.ROOT), x, y, MUTED); }

    // ---------- frame ----------
    @Override
    public void render(DrawContext ctx, int mx, int my, float delta) {
        super.render(ctx, mx, my, delta);
        mouseX = mx; mouseY = my; hits.clear(); hoverNote = "";

        pw = Math.min(width - 16, 540); ph = Math.min(height - 16, 290);
        px = (width - pw) / 2; py = (height - ph) / 2;
        int a = (int) (Config.get().opacity * 255) & 0xFF;
        rect(ctx, px, py, pw, ph, (a << 24) | 0x0F1218);
        int sbw = 84;
        rect(ctx, px, py, sbw, ph, (a << 24) | 0x0A0C10);
        rect(ctx, px + sbw, py, 1, ph, 0x33FFFFFF);

        text(ctx, "Bet", px + 10, py + 10, TEXT);
        text(ctx, "Ledger", px + 10 + textRenderer.getWidth("Bet"), py + 10, ac());

        int ty = py + 30;
        for (Tab t : Tab.values()) {
            boolean sel = t == tab;
            boolean hov = mx >= px && mx < px + sbw && my >= ty && my < ty + 18;
            if (sel) { rect(ctx, px, ty, 2, 18, ac()); rect(ctx, px + 2, ty, sbw - 2, 18, 0x22FFFFFF); }
            else if (hov) rect(ctx, px + 2, ty, sbw - 2, 18, 0x11FFFFFF);
            text(ctx, t.label, px + 12, ty + 5, sel ? ac() : TEXT);
            final Tab tt = t;
            hits.add(new Hit(px, ty, sbw, 18, () -> { tab = tt; scroll = 0; resetArmed = false; }));
            ty += 20;
        }

        // tracking switch at the bottom of the sidebar
        boolean on = Config.get().tracking;
        text(ctx, on ? "Tracking" : "Paused", px + 10, py + ph - 20, on ? GREEN : MUTED);
        toggle(ctx, px + sbw - 8, py + ph - 22, on, () -> { Config.get().tracking = !Config.get().tracking; Config.save(); });

        cx = px + sbw + 12; cy = py + 12; cw = pw - sbw - 24; ch = ph - 24;

        switch (tab) {
            case OVERVIEW -> drawOverview(ctx);
            case GRAPH -> drawGraph(ctx);
            case CALENDAR -> drawCalendar(ctx);
            case SESSIONS -> drawSessions(ctx);
            case PLAYERS -> drawPlayers(ctx);
            case RAKEBACK -> drawRakeback(ctx);
            case SETTINGS -> drawSettings(ctx);
        }
        if (!hoverNote.isEmpty()) text(ctx, hoverNote, cx, py + ph - 12, MUTED);
    }

    @Override
    public boolean mouseClicked(Click click, boolean doubled) {
        if (click.button() == 0) {
            double mx = click.x(), my = click.y();
            for (int i = hits.size() - 1; i >= 0; i--) {
                Hit h = hits.get(i);
                if (mx >= h.x && mx < h.x + h.w && my >= h.y && my < h.y + h.h) { h.run.run(); return true; }
            }
        }
        return super.mouseClicked(click, doubled);
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double hAmt, double vAmt) {
        scroll = Math.max(0, scroll - (int) Math.signum(vAmt));
        return true;
    }

    @Override public boolean shouldPause() { return false; }

    // ---------- Overview ----------
    private void drawOverview(DrawContext c) {
        Store.Session s = Store.active();
        List<Store.Payment> src = s != null ? s.payments : List.of();
        long net = Store.net(src);
        card(c, cx, cy, cw, 70);
        label(c, s != null ? "Current session" : "No session", cx + 10, cy + 8);
        text(c, Money.signed(net), cx + 10, cy + 24, netColor(net));
        text(c, s != null ? "Started " + fmtTime(s.start) : "Start a session to track a run on its own.", cx + 10, cy + 40, MUTED);
        long today = Store.net(Store.since(LocalDate.now().atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()));
        textR(c, "Today " + Money.signed(today), cx + cw - 10, cy + 8, netColor(today));
        btn(c, cx + cw - 100, cy + 42, 90, 18, s != null ? "End session" : "Start session", s == null, () -> {
            if (Store.active() != null) Store.endSession(); else Store.startSession(); });

        int w3 = (cw - 12) / 3, y2 = cy + 78;
        long all = Store.net(Store.all());
        stat(c, cx, y2, w3, "In (session)", Money.fmt(Store.in(src)), GREEN);
        stat(c, cx + w3 + 6, y2, w3, "Out (session)", Money.fmt(Store.out(src)), RED);
        stat(c, cx + 2 * (w3 + 6), y2, w3, "All time", Money.signed(all), netColor(all));

        int ly = y2 + 46;
        card(c, cx, ly, cw, ch - (ly - cy));
        label(c, "Last bets", cx + 10, ly + 8);
        List<Store.Bet> bets = Store.bets(Store.all());
        int rows = (ch - (ly - cy) - 26) / 11;
        if (bets.isEmpty()) text(c, "Bets show up here as they land.", cx + 10, ly + 24, MUTED);
        for (int i = 0; i < Math.min(rows, bets.size()); i++) {
            Store.Bet b = bets.get(bets.size() - 1 - i);
            int ry = ly + 22 + i * 11;
            text(c, b.player, cx + 10, ry, TEXT);
            text(c, "stake " + Money.fmt(b.stake), cx + 110, ry, MUTED);
            textR(c, Money.signed(b.net()), cx + cw - 10, ry, netColor(b.net()));
        }
    }

    private void stat(DrawContext c, int x, int y, int w, String name, String val, int col) {
        card(c, x, y, w, 40);
        label(c, name, x + 8, y + 7);
        text(c, val, x + 8, y + 22, col);
    }

    // ---------- Graph ----------
    private List<Store.Payment> rangePayments() {
        long now = System.currentTimeMillis();
        ZoneId z = ZoneId.systemDefault();
        return switch (graphRange) {
            case 0 -> { Store.Session s = Store.active(); if (s == null && !Store.sessions().isEmpty()) s = Store.sessions().get(Store.sessions().size() - 1);
                yield s == null ? List.of() : s.payments; }
            case 1 -> Store.since(LocalDate.now().atStartOfDay(z).toInstant().toEpochMilli());
            case 2 -> Store.since(now - 7L * 86_400_000L);
            case 3 -> Store.since(now - 30L * 86_400_000L);
            default -> Store.all();
        };
    }

    private void drawGraph(DrawContext c) {
        int x = cx;
        for (int i = 0; i < RANGES.length; i++) {
            final int idx = i;
            int w = textRenderer.getWidth(RANGES[i]) + 12;
            btn(c, x, cy, w, 16, RANGES[i], graphRange == i, () -> graphRange = idx);
            x += w + 3;
        }
        btn(c, cx + cw - 100, cy, 48, 16, "Line", !candles, () -> candles = false);
        btn(c, cx + cw - 50, cy, 50, 16, "Candles", candles, () -> candles = true);

        List<Store.Payment> pays = rangePayments();
        List<Store.Bet> bets = Store.bets(pays);
        long net = Store.net(pays);
        text(c, Money.signed(net), cx, cy + 24, netColor(net));

        int gx = cx, gy = cy + 40, gw = cw, gh = ch - 40 - 52;
        card(c, gx, gy, gw, gh);
        long[] cum = new long[bets.size() + 1];
        long hi = 0, lo = 0, dd = 0, peak = 0, best = 0, worst = 0; int wins = 0;
        for (int i = 0; i < bets.size(); i++) {
            long n = bets.get(i).net();
            cum[i + 1] = cum[i] + n;
            hi = Math.max(hi, cum[i + 1]); lo = Math.min(lo, cum[i + 1]);
            peak = Math.max(peak, cum[i + 1]); dd = Math.max(dd, peak - cum[i + 1]);
            best = Math.max(best, n); worst = Math.min(worst, n); if (n > 0) wins++;
        }
        if (bets.size() < 2) {
            textC(c, "Not enough bets in this range yet.", gx + gw / 2, gy + gh / 2 - 4, MUTED);
        } else if (!candles) drawLine(c, cum, gx + 6, gy + 6, gw - 12, gh - 12, lo, hi);
        else drawCandles(c, cum, gx + 6, gy + 6, gw - 12, gh - 12, lo, hi);

        int sy = gy + gh + 8, sw = cw / 6;
        String[][] st = {{"High", Money.fmt(hi)}, {"Low", Money.fmt(lo)}, {"Drawdown", Money.fmt(dd)},
                {"Best", Money.fmt(best)}, {"Worst", Money.fmt(worst)},
                {"Win rate", bets.isEmpty() ? "0%" : Math.round(wins * 100.0 / bets.size()) + "%"}};
        for (int i = 0; i < 6; i++) { label(c, st[i][0], cx + i * sw, sy); text(c, st[i][1], cx + i * sw, sy + 14, TEXT); }
    }

    private void drawLine(DrawContext c, long[] v, int x, int y, int w, int h, long lo, long hi) {
        long span = Math.max(1, hi - lo);
        int zeroY = y + (int) ((hi - 0) * (h - 1) / span);
        rect(c, x, zeroY, w, 1, 0x33FFFFFF);
        int prevY = -1;
        for (int px2 = 0; px2 < w; px2++) {
            double t = px2 * (v.length - 1.0) / Math.max(1, w - 1);
            int i = (int) Math.floor(t); int j = Math.min(v.length - 1, i + 1);
            double val = v[i] + (v[j] - v[i]) * (t - i);
            int yy = y + (int) ((hi - val) * (h - 1) / span);
            int from = prevY < 0 ? yy : Math.min(prevY, yy), to = prevY < 0 ? yy : Math.max(prevY, yy);
            c.fill(x + px2, from, x + px2 + 1, to + 2, val >= 0 ? GREEN : RED);
            prevY = yy;
        }
    }

    private void drawCandles(DrawContext c, long[] v, int x, int y, int w, int h, long lo, long hi) {
        long span = Math.max(1, hi - lo);
        int n = v.length - 1;
        int bucket = Math.max(1, (int) Math.ceil(n / 40.0));
        int count = (n + bucket - 1) / bucket;
        int slot = Math.max(3, w / Math.max(1, count));
        for (int k = 0; k < count; k++) {
            int s = k * bucket, e = Math.min(n, s + bucket);
            long o = v[s], cl = v[e], h2 = o, l2 = o;
            for (int i = s; i <= e; i++) { h2 = Math.max(h2, v[i]); l2 = Math.min(l2, v[i]); }
            int xx = x + k * slot + 1;
            int col = cl >= o ? GREEN : RED;
            int yh = y + (int) ((hi - h2) * (h - 1) / span), yl = y + (int) ((hi - l2) * (h - 1) / span);
            int yo = y + (int) ((hi - o) * (h - 1) / span), yc = y + (int) ((hi - cl) * (h - 1) / span);
            rect(c, xx + (slot - 2) / 2, yh, 1, Math.max(1, yl - yh), col);
            rect(c, xx, Math.min(yo, yc), Math.max(1, slot - 2), Math.max(1, Math.abs(yc - yo)), col);
        }
    }

    // ---------- Calendar ----------
    private void drawCalendar(DrawContext c) {
        btn(c, cx, cy, 16, 16, "<", false, () -> year--);
        text(c, String.valueOf(year), cx + 24, cy + 4, TEXT);
        btn(c, cx + 56, cy, 16, 16, ">", false, () -> year++);

        Map<LocalDate, Long> perDay = new HashMap<>();
        ZoneId z = ZoneId.systemDefault();
        for (Store.Payment p : Store.all()) {
            LocalDate d = Instant.ofEpochMilli(p.time).atZone(z).toLocalDate();
            if (d.getYear() == year) perDay.merge(d, p.incoming ? p.amount : -p.amount, Long::sum);
        }
        long maxAbs = 1; for (long v : perDay.values()) maxAbs = Math.max(maxAbs, Math.abs(v));
        long total = 0; for (long v : perDay.values()) total += v;
        textR(c, perDay.size() + " days played | " + Money.signed(total), cx + cw, cy + 4, netColor(total));

        card(c, cx, cy + 24, cw, 86);
        LocalDate first = LocalDate.of(year, 1, 1);
        int offset = first.getDayOfWeek().getValue() - 1;
        int pitch = Math.max(5, Math.min(8, (cw - 12) / 54)), size = pitch - 1;
        int gx = cx + 8, gy = cy + 32;
        for (int d = 0; d < first.lengthOfYear(); d++) {
            LocalDate date = first.plusDays(d);
            int col = (d + offset) / 7, row = (d + offset) % 7;
            int x = gx + col * pitch, y = gy + row * pitch;
            Long v = perDay.get(date);
            int color = 0xFF222733;
            if (v != null && v != 0) {
                double t = Math.min(1.0, Math.abs(v) / (double) maxAbs);
                int base = v > 0 ? 0x4ADE80 : 0xF87171;
                int al = 90 + (int) (t * 165);
                color = (al << 24) | base;
            }
            rect(c, x, y, size, size, color);
            if (mouseX >= x && mouseX < x + pitch && mouseY >= y && mouseY < y + pitch)
                hoverNote = date + (v == null ? "  no bets" : "  " + Money.signed(v));
        }

        long[] months = new long[12];
        for (Map.Entry<LocalDate, Long> e : perDay.entrySet()) months[e.getKey().getMonthValue() - 1] += e.getValue();
        int my = cy + 120, mw = cw / 12;
        label(c, "By month", cx, my);
        String[] names = {"Jan","Feb","Mar","Apr","May","Jun","Jul","Aug","Sep","Oct","Nov","Dec"};
        for (int i = 0; i < 12; i++) {
            text(c, names[i], cx + i * mw, my + 14, i + 1 == LocalDate.now().getMonthValue() && year == LocalDate.now().getYear() ? ac() : MUTED);
            text(c, Money.fmt(months[i]), cx + i * mw, my + 26, months[i] == 0 ? MUTED : netColor(months[i]));
        }
    }

    // ---------- Sessions ----------
    private void drawSessions(DrawContext c) {
        int lw = 140;
        card(c, cx, cy, lw, ch);
        text(c, "History", cx + 8, cy + 8, TEXT);
        btn(c, cx + lw - 44, cy + 4, 38, 14, Store.active() != null ? "End" : "New", false, () -> {
            if (Store.active() != null) Store.endSession(); else Store.startSession(); });
        List<Store.Session> ss = Store.sessions();
        int rows = (ch - 28) / 14;
        if (ss.isEmpty()) text(c, "No sessions yet.", cx + 8, cy + 30, MUTED);
        scroll = Math.min(scroll, Math.max(0, ss.size() - rows));
        for (int i = 0; i < Math.min(rows, ss.size() - scroll); i++) {
            int idx = ss.size() - 1 - scroll - i;
            Store.Session s = ss.get(idx);
            int ry = cy + 24 + i * 14;
            boolean sel = idx == selectedSession;
            if (sel) rect(c, cx + 2, ry - 2, lw - 4, 13, 0x33FFFFFF);
            text(c, fmtTime(s.start) + (s.active() ? "*" : ""), cx + 8, ry, TEXT);
            textR(c, Money.signed(s.net()), cx + lw - 8, ry, netColor(s.net()));
            hits.add(new Hit(cx, ry - 2, lw, 13, () -> selectedSession = idx));
        }
        int dx = cx + lw + 8, dw = cw - lw - 8;
        card(c, dx, cy, dw, ch);
        if (selectedSession < 0 || selectedSession >= ss.size()) { text(c, "Select a session.", dx + 10, cy + 10, MUTED); return; }
        Store.Session s = ss.get(selectedSession);
        long net = s.net();
        text(c, Money.signed(net), dx + 10, cy + 10, netColor(net));
        text(c, "In " + Money.fmt(Store.in(s.payments)) + "   Out " + Money.fmt(Store.out(s.payments)), dx + 10, cy + 24, MUTED);
        text(c, fmtTime(s.start) + " - " + (s.active() ? "running" : fmtTime(s.end)), dx + 10, cy + 36, MUTED);
        label(c, "Per player", dx + 10, cy + 54);
        Map<String, long[]> per = new LinkedHashMap<>();
        for (Store.Payment p : s.payments) per.computeIfAbsent(p.player, k -> new long[2])[p.incoming ? 0 : 1] += p.amount;
        int ry = cy + 68;
        for (Map.Entry<String, long[]> e : per.entrySet()) {
            if (ry > cy + ch - 12) break;
            text(c, e.getKey(), dx + 10, ry, TEXT);
            long n = e.getValue()[0] - e.getValue()[1];
            textR(c, Money.signed(n), dx + dw - 10, ry, netColor(n));
            ry += 11;
        }
    }

    // ---------- Players ----------
    private void drawPlayers(DrawContext c) {
        Map<String, long[]> agg = new HashMap<>(); // wins, losses, volume, net, lastTime
        for (Store.Payment p : Store.all()) {
            long[] a = agg.computeIfAbsent(p.player, k -> new long[5]);
            a[2] += p.amount; a[3] += p.incoming ? p.amount : -p.amount; a[4] = Math.max(a[4], p.time);
        }
        for (Store.Bet b : Store.bets(Store.all())) {
            long[] a = agg.get(b.player); if (a == null) continue;
            if (b.net() > 0) a[0]++; else if (b.net() < 0) a[1]++;
        }
        List<Map.Entry<String, long[]>> list = new ArrayList<>(agg.entrySet());
        Comparator<Map.Entry<String, long[]>> cmp = switch (playerSort) {
            case 1 -> Comparator.comparingLong(e -> -e.getValue()[3]);
            case 2 -> Comparator.comparingLong(e -> e.getValue()[3]);
            case 3 -> Comparator.comparingLong(e -> -e.getValue()[2]);
            default -> Comparator.comparingLong(e -> -e.getValue()[4]);
        };
        list.sort(cmp);

        text(c, "All players " + list.size(), cx, cy + 4, TEXT);
        String[] sorts = {"Recent", "Best", "Worst", "Volume"};
        int x = cx + cw;
        for (int i = sorts.length - 1; i >= 0; i--) {
            int w = textRenderer.getWidth(sorts[i]) + 12; x -= w; final int idx = i;
            btn(c, x, cy, w, 16, sorts[i], playerSort == i, () -> playerSort = idx); x -= 3;
        }
        int hy = cy + 24;
        label(c, "#", cx, hy); label(c, "Player", cx + 20, hy);
        label(c, "Record", cx + cw - 190, hy); label(c, "Volume", cx + cw - 120, hy); label(c, "Net", cx + cw - 40, hy);
        int rows = (ch - 24 - 30) / 12;
        scroll = Math.min(scroll, Math.max(0, list.size() - rows));
        if (list.isEmpty()) textC(c, "No payments recorded yet.", cx + cw / 2, cy + ch / 2 - 10, MUTED);
        for (int i = 0; i < Math.min(rows, list.size() - scroll); i++) {
            Map.Entry<String, long[]> e = list.get(i + scroll); long[] a = e.getValue();
            int ry = hy + 14 + i * 12;
            text(c, String.valueOf(i + scroll + 1), cx, ry, MUTED);
            text(c, e.getKey(), cx + 20, ry, TEXT);
            text(c, a[0] + "W-" + a[1] + "L", cx + cw - 190, ry, MUTED);
            text(c, Money.fmt(a[2]), cx + cw - 120, ry, MUTED);
            textR(c, Money.signed(a[3]), cx + cw, ry, netColor(a[3]));
        }
        btn(c, cx + cw - 110, cy + ch - 18, 110, 16, resetArmed ? "Click again to wipe" : "Reset all time", resetArmed, () -> {
            if (resetArmed) { Store.resetAll(); resetArmed = false; selectedSession = -1; } else resetArmed = true; });
    }

    // ---------- Rakeback ----------
    private void drawRakeback(DrawContext c) {
        Config cfg = Config.get();
        text(c, "Rakeback", cx, cy + 4, TEXT);
        textR(c, "Rate " + trimPct(cfg.rakePct) + "%", cx + cw - 44, cy + 4, ac());
        btn(c, cx + cw - 40, cy, 18, 16, "-", false, () -> { cfg.rakePct = Math.max(0.5, cfg.rakePct - 0.5); Config.save(); });
        btn(c, cx + cw - 20, cy, 18, 16, "+", false, () -> { cfg.rakePct = Math.min(50, cfg.rakePct + 0.5); Config.save(); });

        Store.Session s = Store.active();
        if (s == null) { text(c, "Start a session to see rakeback.", cx, cy + 30, MUTED); return; }
        Map<String, Long> sent = new HashMap<>();
        for (Store.Payment p : s.payments) if (p.incoming) sent.merge(p.player, p.amount, Long::sum);
        List<Map.Entry<String, Long>> list = new ArrayList<>(sent.entrySet());
        list.sort((a, b) -> Long.compare(b.getValue(), a.getValue()));
        label(c, "Player", cx, cy + 26); label(c, "Sent you", cx + cw - 150, cy + 26); label(c, "You owe", cx + cw - 60, cy + 26);
        if (list.isEmpty()) text(c, "Nobody has paid you this session.", cx, cy + 44, MUTED);
        int rows = (ch - 50) / 12;
        for (int i = 0; i < Math.min(rows, list.size()); i++) {
            Map.Entry<String, Long> e = list.get(i);
            long owed = Math.round(e.getValue() * cfg.rakePct / 100.0);
            int ry = cy + 42 + i * 12;
            text(c, e.getKey(), cx, ry, TEXT);
            text(c, Money.fmt(e.getValue()), cx + cw - 150, ry, MUTED);
            textR(c, Money.fmt(owed), cx + cw, ry, ac());
            String cmd = "/pay " + e.getKey() + " " + owed;
            int bx = cx + cw - 190;
            hits.add(new Hit(cx, ry - 2, cw, 12, () -> { if (client != null) client.keyboard.setClipboard(cmd); }));
            if (mouseX >= cx && mouseX < cx + cw && mouseY >= ry - 2 && mouseY < ry + 10) hoverNote = "Click row to copy: " + cmd;
        }
    }

    private static String trimPct(double d) { return d == Math.floor(d) ? String.valueOf((int) d) : String.valueOf(d); }

    // ---------- Settings ----------
    private void drawSettings(DrawContext c) {
        Config cfg = Config.get();
        int half = (cw - 10) / 2, rx = cx + half + 10;

        int y = cy;
        text(c, "Tracking", cx, y, TEXT); y += 16;
        row(c, cx, half, y, "Record payments", cfg.tracking, () -> cfg.tracking = !cfg.tracking); y += 16;
        row(c, cx, half, y, "Cold streak alert", cfg.streakAlert, () -> cfg.streakAlert = !cfg.streakAlert); y += 16;
        stepper(c, cx, half, y, "Alert after", cfg.streakN + " losses",
                () -> cfg.streakN = Math.max(2, cfg.streakN - 1), () -> cfg.streakN = Math.min(20, cfg.streakN + 1)); y += 24;

        text(c, "Safety", cx, y, TEXT); y += 16;
        row(c, cx, half, y, "Confirm big /pay", cfg.confirmPay, () -> cfg.confirmPay = !cfg.confirmPay); y += 16;
        stepper(c, cx, half, y, "When above", Money.fmt(cfg.confirmAbove),
                () -> cfg.confirmAbove = stepThreshold(cfg.confirmAbove, -1), () -> cfg.confirmAbove = stepThreshold(cfg.confirmAbove, 1));

        y = cy;
        text(c, "HUD", rx, y, TEXT); y += 16;
        row(c, rx, half, y, "Show HUD bar", cfg.hud, () -> cfg.hud = !cfg.hud); y += 16;
        row(c, rx, half, y, "Show as percent", cfg.hudPercent, () -> cfg.hudPercent = !cfg.hudPercent); y += 24;

        text(c, "Look", rx, y, TEXT); y += 16;
        text(c, "Accent", rx, y + 2, MUTED);
        for (int i = 0; i < ACCENTS.length; i++) {
            final int col = ACCENTS[i];
            int sx = rx + half - (ACCENTS.length - i) * 16;
            rect(c, sx - 1, y - 1, 14, 14, cfg.accent == col ? 0xFFFFFFFF : 0x00000000);
            rect(c, sx, y, 12, 12, 0xFF000000 | col);
            hits.add(new Hit(sx, y, 12, 12, () -> { cfg.accent = col; Config.save(); }));
        }
        y += 18;
        stepper(c, rx, half, y, "Opacity", Math.round(cfg.opacity * 100) + "%",
                () -> cfg.opacity = Math.max(0.3f, cfg.opacity - 0.05f), () -> cfg.opacity = Math.min(1f, cfg.opacity + 0.05f)); y += 24;

        text(c, "Keys", rx, y, TEXT); y += 14;
        text(c, "Rebind in Options > Controls > BetLedger", rx, y, MUTED);
    }

    private long stepThreshold(long cur, int dir) {
        int idx = 0;
        for (int i = 0; i < THRESHOLDS.length; i++) if (THRESHOLDS[i] <= cur) idx = i;
        idx = Math.max(0, Math.min(THRESHOLDS.length - 1, idx + dir));
        return THRESHOLDS[idx];
    }

    private void row(DrawContext c, int x, int w, int y, String name, boolean on, Runnable flip) {
        text(c, name, x, y + 2, MUTED);
        toggle(c, x + w, y, on, () -> { flip.run(); Config.save(); });
    }

    private void stepper(DrawContext c, int x, int w, int y, String name, String value, Runnable minus, Runnable plus) {
        text(c, name, x, y + 4, MUTED);
        btn(c, x + w - 90, y, 14, 14, "-", false, () -> { minus.run(); Config.save(); });
        textC(c, value, x + w - 45, y + 3, TEXT);
        btn(c, x + w - 14, y, 14, 14, "+", false, () -> { plus.run(); Config.save(); });
    }

    private static String fmtTime(long ms) {
        LocalDateTime t = LocalDateTime.ofInstant(Instant.ofEpochMilli(ms), ZoneId.systemDefault());
        return String.format("%02d.%02d %02d:%02d", t.getDayOfMonth(), t.getMonthValue(), t.getHour(), t.getMinute());
    }
}
