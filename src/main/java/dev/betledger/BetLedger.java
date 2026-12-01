package dev.betledger;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.fabricmc.fabric.api.client.message.v1.ClientSendMessageEvents;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.util.InputUtil;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import org.lwjgl.glfw.GLFW;

public class BetLedger implements ClientModInitializer {
    public static KeyBinding openKey, trackKey, hudKey;
    /** Set while we re-send a command the user already confirmed, so it isn't intercepted twice. */
    static boolean bypass = false;

    @Override
    public void onInitializeClient() {
        Config.load();
        Store.load();

        KeyBinding.Category cat = KeyBinding.Category.create(Identifier.of("betledger", "main"));
        openKey = KeyBindingHelper.registerKeyBinding(new KeyBinding("key.betledger.open", InputUtil.Type.KEYSYM, GLFW.GLFW_KEY_Z, cat));
        trackKey = KeyBindingHelper.registerKeyBinding(new KeyBinding("key.betledger.tracking", InputUtil.Type.KEYSYM, GLFW.GLFW_KEY_UNKNOWN, cat));
        hudKey = KeyBindingHelper.registerKeyBinding(new KeyBinding("key.betledger.hud", InputUtil.Type.KEYSYM, GLFW.GLFW_KEY_UNKNOWN, cat));

        ClientTickEvents.END_CLIENT_TICK.register(mc -> {
            while (openKey.wasPressed()) { if (mc.currentScreen == null) mc.setScreen(new LedgerScreen()); }
            while (trackKey.wasPressed()) {
                Config.get().tracking = !Config.get().tracking; Config.save();
                toast(mc, "Tracking " + (Config.get().tracking ? "on" : "off"));
            }
            while (hudKey.wasPressed()) {
                Config.get().hud = !Config.get().hud; Config.save();
                toast(mc, "HUD " + (Config.get().hud ? "on" : "off"));
            }
        });

        ClientReceiveMessageEvents.GAME.register((msg, overlay) -> { if (!overlay) ChatTracker.onMessage(msg.getString()); });
        ClientReceiveMessageEvents.CHAT.register((msg, signed, sender, params, ts) -> ChatTracker.onMessage(msg.getString()));

        ClientSendMessageEvents.ALLOW_COMMAND.register(cmd -> {
            if (bypass) return true;
            return !ChatTracker.interceptPay(cmd);
        });

        HudElementRegistry.attachElementAfter(VanillaHudElements.MISC_OVERLAYS,
                Identifier.of("betledger", "hud"), (ctx, tick) -> Hud.render(ctx));
    }

    static void toast(MinecraftClient mc, String s) {
        if (mc.player != null) mc.player.sendMessage(Text.literal("[BetLedger] " + s), true);
    }

    /** Sends a command the user confirmed. */
    static void sendConfirmed(String cmd) {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc.player == null) return;
        bypass = true;
        try { mc.player.networkHandler.sendChatCommand(cmd); }
        finally { bypass = false; }
    }
}
