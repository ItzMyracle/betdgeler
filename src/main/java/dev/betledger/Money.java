package dev.betledger;

public final class Money {
    private Money() {}

    /** Parses "1,500", "2.5k", "10M", "1b". Returns -1 on failure. */
    public static long parse(String raw) {
        String s = raw.replace(",", "").replace("$", "").trim().toUpperCase();
        if (s.isEmpty()) return -1;
        long mult = 1;
        char c = s.charAt(s.length() - 1);
        switch (c) {
            case 'K': mult = 1_000L; break;
            case 'M': mult = 1_000_000L; break;
            case 'B': mult = 1_000_000_000L; break;
            case 'T': mult = 1_000_000_000_000L; break;
            default: break;
        }
        if (mult != 1) s = s.substring(0, s.length() - 1);
        try { return Math.round(Double.parseDouble(s) * mult); }
        catch (NumberFormatException e) { return -1; }
    }

    public static String fmt(long v) {
        long a = Math.abs(v);
        String sign = v < 0 ? "-" : "";
        if (a >= 1_000_000_000_000L) return sign + trim(a / 1e12) + "T";
        if (a >= 1_000_000_000L) return sign + trim(a / 1e9) + "B";
        if (a >= 1_000_000L) return sign + trim(a / 1e6) + "M";
        if (a >= 1_000L) return sign + trim(a / 1e3) + "K";
        return sign + a;
    }

    public static String signed(long v) { return (v > 0 ? "+" : "") + fmt(v); }

    private static String trim(double d) {
        String s = String.format(java.util.Locale.ROOT, "%.2f", d);
        if (s.contains(".")) s = s.replaceAll("0+$", "").replaceAll("\\.$", "");
        return s;
    }
}
