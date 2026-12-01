# BetLedger (Fabric, Minecraft 1.21.11, client-side)

Original mod. Tracks `X paid you $N` / `You paid X $N` chat lines (DonutSMP format).

Features: sessions, overview, line + candle graph, year calendar heatmap, per-player stats,
rakeback per player (0.5-50%), HUD bar (amount/percent), cold-streak alert (2-20),
confirmation screen for big /pay, accent colour + opacity. Nothing is on by default.

Keys (Options > Controls > BetLedger): open GUI (default Z), toggle tracking, toggle HUD.
Data: config/betledger.json, config/betledger-data.json.

## Build
1. Open https://fabricmc.net/develop , pick 1.21.11, copy the yarn / loader / Fabric API
   versions into gradle.properties (the ones in there are best guesses).
2. Add the Gradle wrapper: `gradle wrapper` (or copy it from the Fabric example mod).
3. `./gradlew build`  ->  build/libs/betledger-1.0.0.jar

Not compiled/tested by the author of this scaffold; 1.21.9+ changed input/keybinding/HUD APIs,
so expect to fix a signature or two.
