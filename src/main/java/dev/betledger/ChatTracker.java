package dev.betledger;

import net.minecraft.client.MinecraftClient;
import net.minecraft.text.Text;

import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class ChatTracker {
    private static final String AMT = "\\$?([\\d.,]+\\s?[kKmMbBtT]?)";
    private static final Pattern IN = Pattern.compile("^(?:\\[[^\\]]*\\]\\s*)?(\\w{1,16}) paid you " + AMT);
    private static final Pattern OUT = Pattern.compile("^You paid (\\w{1,16}) " + AMT);
    private static final Pattern PAY_CMD = Pattern.compile("^pay\\s+(\\w{1,16})\\s+(\\S+)", Pattern.CASE_INSENSITIVE);
    private static int lastAlerted = 0;

    private ChatTracker() {}

    public static void onMessage(String raw) {
        if (!Config.get().tracking) return;
        String s = raw.trim();
        Matcher m = IN.matcher(s);
        boolean incoming = true;
        if (!m.find()) { m = OUT.matcher(s); incoming = false; if (!m.find()) return; }
        long amount = Money.parse(m.group(2));
        if (amount <= 0) return;
        Store.record(m.group(1), amount, incoming);
        checkStreak();
    }

    private static void checkStreak() {
        Config c = Config.get();
        if (!c.streakAlert) return;
        List<Store.Payment> src = Store.active() != null ? Store.active().payments : Store.all();
        int streak = Store.lossStreak(Store.bets(src));
        if (streak >= c.streakN && streak != lastAlerted) {
            lastAlerted = streak;
            MinecraftClient mc = MinecraftClient.getInstance();
            if (mc.player != null) mc.player.sendMessage(Text.literal("[BetLedger] Cold streak: " + streak + " losses in a row"), false);
        } else if (streak < c.streakN) lastAlerted = 0;
    }

    /** @return true if the command was held back for confirmation. */
    public static boolean interceptPay(String cmd) {
        Config c = Config.get();
        if (!c.confirmPay) return false;
        Matcher m = PAY_CMD.matcher(cmd.trim());
        if (!m.find()) return false;
        long amt = Money.parse(m.group(2));
        if (amt < 0 || amt <= c.confirmAbove) return false;
        MinecraftClient mc = MinecraftClient.getInstance();
        mc.execute(() -> mc.setScreen(new ConfirmScreen(cmd.trim(), m.group(1), amt)));
        return true;
    }
}
