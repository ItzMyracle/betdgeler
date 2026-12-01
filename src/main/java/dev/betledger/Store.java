package dev.betledger;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import net.fabricmc.loader.api.FabricLoader;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;

public final class Store {
    public static final class Payment {
        public long time; public String player; public long amount; public boolean incoming;
    }
    public static final class Session {
        public long start; public long end; public List<Payment> payments = new ArrayList<>();
        public boolean active() { return end == 0; }
        public long net() { return Store.net(payments); }
    }
    public static final class Bet {
        public long time; public String player; public long stake; public long payout;
        public long net() { return payout - stake; }
    }
    static final class Data {
        List<Payment> payments = new ArrayList<>();
        List<Session> sessions = new ArrayList<>();
    }

    private static Data data = new Data();
    private static final Gson GSON = new GsonBuilder().create();
    /** An outgoing pay is matched with the next incoming pay from the same player within this window. */
    public static final long WINDOW_MS = 120_000;

    private static Path path() { return FabricLoader.getInstance().getConfigDir().resolve("betledger-data.json"); }

    public static void load() {
        try {
            Path p = path();
            if (Files.exists(p)) {
                Data d = GSON.fromJson(Files.readString(p), Data.class);
                if (d != null) data = d;
            }
        } catch (Exception e) { System.err.println("[BetLedger] data load failed: " + e); }
    }

    public static void save() {
        try { Files.writeString(path(), GSON.toJson(data)); }
        catch (Exception e) { System.err.println("[BetLedger] data save failed: " + e); }
    }

    public static List<Payment> all() { return data.payments; }
    public static List<Session> sessions() { return data.sessions; }

    public static Session active() {
        for (Session s : data.sessions) if (s.active()) return s;
        return null;
    }

    public static void startSession() {
        if (active() != null) return;
        Session s = new Session(); s.start = System.currentTimeMillis();
        data.sessions.add(s); save();
    }

    public static void endSession() {
        Session s = active();
        if (s != null) { s.end = System.currentTimeMillis(); save(); }
    }

    public static void record(String player, long amount, boolean incoming) {
        Payment p = new Payment();
        p.time = System.currentTimeMillis(); p.player = player; p.amount = amount; p.incoming = incoming;
        data.payments.add(p);
        Session s = active();
        if (s != null) s.payments.add(p);
        save();
    }

    public static void resetAll() { data = new Data(); save(); }

    public static long net(List<Payment> list) {
        long n = 0;
        for (Payment p : list) n += p.incoming ? p.amount : -p.amount;
        return n;
    }
    public static long in(List<Payment> list) { long n = 0; for (Payment p : list) if (p.incoming) n += p.amount; return n; }
    public static long out(List<Payment> list) { long n = 0; for (Payment p : list) if (!p.incoming) n += p.amount; return n; }

    /** Groups raw payments into bets. Unanswered outgoing pays older than WINDOW_MS count as losses. */
    public static List<Bet> bets(List<Payment> list) {
        List<Bet> out = new ArrayList<>();
        Map<String, Bet> pending = new HashMap<>();
        long now = System.currentTimeMillis();
        for (Payment p : list) {
            Iterator<Map.Entry<String, Bet>> it = pending.entrySet().iterator();
            while (it.hasNext()) {
                Bet old = it.next().getValue();
                if (p.time - old.time > WINDOW_MS) { out.add(old); it.remove(); }
            }
            Bet b = pending.get(p.player);
            if (!p.incoming) {
                if (b == null) { b = new Bet(); b.time = p.time; b.player = p.player; pending.put(p.player, b); }
                b.stake += p.amount;
            } else if (b != null) {
                b.payout += p.amount; out.add(b); pending.remove(p.player);
            } else {
                Bet n = new Bet(); n.time = p.time; n.player = p.player; n.payout = p.amount; out.add(n);
            }
        }
        for (Bet b : pending.values()) if (now - b.time > WINDOW_MS) out.add(b);
        out.sort(Comparator.comparingLong(x -> x.time));
        return out;
    }

    public static int lossStreak(List<Bet> bets) {
        int n = 0;
        for (int i = bets.size() - 1; i >= 0; i--) { if (bets.get(i).net() < 0) n++; else break; }
        return n;
    }

    public static List<Payment> since(long fromMs) {
        List<Payment> r = new ArrayList<>();
        for (Payment p : data.payments) if (p.time >= fromMs) r.add(p);
        return r;
    }
}
