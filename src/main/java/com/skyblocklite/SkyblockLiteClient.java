package com.skyblocklite;

import com.skyblocklite.command.CommandManager;
import com.skyblocklite.config.ConfigManager;
import com.skyblocklite.failsafe.FailsafeManager;
import com.skyblocklite.gui.clickgui.ClickGUIScreen;
import com.skyblocklite.hud.HudManager;
import com.skyblocklite.module.Module;
import com.skyblocklite.module.ModuleManager;
import com.skyblocklite.module.implement.failsafe.FailsafeModule;
import com.skyblocklite.module.implement.macro.BeachBallBotModule;
import com.skyblocklite.reaction.ReactionPlayer;
import com.skyblocklite.reaction.ReactionRecorder;
import com.skyblocklite.remote.RemoteConfig;
import com.skyblocklite.remote.RemoteControlManager;
import com.skyblocklite.remote.RemoteEventBus;
import com.skyblocklite.route.RoutePlayer;
import com.skyblocklite.route.RouteRenderer;
import com.google.gson.JsonObject;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.fabricmc.fabric.api.client.message.v1.ClientSendMessageEvents;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.util.InputUtil;
import org.lwjgl.glfw.GLFW;

import java.util.HashSet;
import java.util.Optional;
import java.util.Set;

public class SkyblockLiteClient implements ClientModInitializer {

    public static final KeyBinding.Category KEY_CATEGORY = KeyBinding.Category.MISC;

    private static SkyblockLiteClient INSTANCE;

    private ModuleManager moduleManager;
    private HudManager hudManager;
    private ClickGUIScreen clickGui;
    private CommandManager commandManager;
    private KeyBinding openGuiKey;
    private boolean firstTick = true;

    private final Set<Integer> pressedKeys = new HashSet<>();

    @Override
    public void onInitializeClient() {
        INSTANCE = this;
        SkyblockLite.LOGGER.info("[SkyblockLite] Booting client framework...");

        this.moduleManager = new ModuleManager();
        this.moduleManager.registerDefaults();
        this.hudManager = new HudManager();
        this.hudManager.registerDefaults();
        this.commandManager = new CommandManager();

        this.clickGui = new ClickGUIScreen();

        new ConfigManager().init();

        // RouteRenderer.register() can be called early
        RouteRenderer.register();

        this.openGuiKey = KeyBindingHelper.registerKeyBinding(new KeyBinding(
                "key.skyblocklite.clickgui",
                InputUtil.Type.KEYSYM,
                GLFW.GLFW_KEY_RIGHT_SHIFT,
                KEY_CATEGORY
        ));

        // Intercept chat messages starting with the command prefix.
        ClientSendMessageEvents.ALLOW_CHAT.register((message) -> {
            // Hook the recorder first (so recorded chat passes through)
            ReactionRecorder.getInstance().onChatSend(message);
            if (message.startsWith(CommandManager.PREFIX)) {
                commandManager.handle(message);
                return false;
            }
            return true;
        });

        // Detect the "Welcome to Hypixel SkyBlock!" game message so AutoGalatea /
        // DisconnectFailsafe can confirm a Skyblock entry without relying solely on
        // the scoreboard (which may lag or be unavailable right after a world change).
        // Also detect Hypixel transfer failures ("You cannot connect to this server!")
        // and force a reconnect so DisconnectFailsafe can recover.
        ClientReceiveMessageEvents.GAME.register((message, overlay) -> {
            if (message == null) return;
            String text = message.getString();
            if (text == null) return;
            if (text.contains("Welcome to Hypixel SkyBlock!")) {
                FailsafeManager.getInstance().markSkyblockEntered();
            }
            // Hypixel emits one of these when a cross-server transfer fails and the
            // client is dumped into a lobby / limbo instead of the destination. Treat
            // it as a soft disconnect: force the connection closed so the real
            // onDisconnected() hook fires and DisconnectFailsafe takes over.
            String lower = text.toLowerCase();
            if (lower.contains("you cannot connect to this server")
                    || lower.contains("you cannot transfer to this server")
                    || lower.contains("please rejoin with")
                    || lower.contains("a network error has occurred")
                    || lower.contains("you were kicked while")) {
                FailsafeManager.getInstance().forceSoftDisconnect(text);
            }
            // Check for "evacuate" keyword (server restart warning)
            // Temporarily disable S08 failsafe for 2 minutes to avoid triggering on server transfers
            if (lower.contains("evacuate")) {
                FailsafeManager.getInstance().onEvacuateDetected();
            }

            if (overlay) {
                String cleaned = text.replaceAll("(?i)\u00a7[0-9a-fk-or]", "");
                getInstance().getModuleManager()
                        .getModule("BeachBallBot")
                        .filter(m -> m instanceof BeachBallBotModule)
                        .map(m -> (BeachBallBotModule) m)
                        .ifPresent(bot -> bot.onActionBar(cleaned));
            }

            // Forward game chat to remote clients when enabled (exclude actionbar).
            RemoteConfig rc = ConfigManager.getInstance().getRemoteConfig();
            if (rc != null && rc.pushGameChat && !overlay && RemoteControlManager.isRunning()
                    && RemoteControlManager.getInstance().hasClients()) {
                String cleaned = text.replaceAll("(?i)\u00a7[0-9a-fk-or]", "");
                if (!cleaned.isEmpty()) {
                    JsonObject data = new JsonObject();
                    data.addProperty("text", cleaned);
                    data.addProperty("overlay", overlay);
                    RemoteEventBus.getInstance().publish("chat", data);
                }
            }
        });

        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            // Load config on first tick after MinecraftClient is fully initialized
            if (firstTick) {
                firstTick = false;
                ConfigManager.getInstance().delayedLoad();
                // Start the remote control WebSocket server (if enabled in config).
                RemoteControlManager.init(ConfigManager.getInstance().getRemoteConfig());
            }

            while (openGuiKey.wasPressed()) {
                client.setScreen(clickGui);
            }

            // Module keybind polling with edge detection (only when no screen is open,
            // so typing in chat / GUI does not toggle modules).
            if (client.currentScreen == null && client.getWindow() != null) {
                long handle = client.getWindow().getHandle();
                Set<Integer> nowPressed = new HashSet<>();
                for (Module m : moduleManager.getModules()) {
                    int code = m.getKeyCode();
                    if (code <= 0) continue;
                    boolean isDown = GLFW.glfwGetKey(handle, code) == GLFW.GLFW_PRESS;
                    if (isDown) nowPressed.add(code);
                    if (isDown && !pressedKeys.contains(code)) {
                        m.toggle();
                    }
                }
                pressedKeys.clear();
                pressedKeys.addAll(nowPressed);
            } else {
                pressedKeys.clear();
            }

            // Allow HUD dragging while a screen (e.g. chat) is open in edit mode.
            hudManager.updateDragPoll();

            moduleManager.onTick();
            hudManager.tick();
            ConfigManager.getInstance().tick();

            // Failsafe + reaction tick
            ReactionRecorder.getInstance().onTick();
            ReactionPlayer.getInstance().onTick();
            FailsafeManager.getInstance().onTick();

            // Route playback tick (independent system)
            RoutePlayer.getInstance().onTick();

            // Drain remote control request queue (runs handlers on the client thread).
            if (RemoteControlManager.isRunning()) {
                RemoteControlManager.getInstance().tick();
            }
        });

        SkyblockLite.LOGGER.info("[SkyblockLite] Ready.");
    }

    public static SkyblockLiteClient getInstance() {
        return INSTANCE;
    }

    public ModuleManager getModuleManager() {
        return moduleManager;
    }

    public HudManager getHudManager() {
        return hudManager;
    }

    public ClickGUIScreen getClickGui() {
        return clickGui;
    }

    public CommandManager getCommandManager() {
        return commandManager;
    }

    /* ============== Failsafe accessors ============== */

    public Optional<FailsafeModule> getFailsafeModule() {
        return moduleManager.getModule("Failsafe")
                .filter(m -> m instanceof FailsafeModule)
                .map(m -> (FailsafeModule) m);
    }

    public boolean isFailsafeEnabled() {
        return getFailsafeModule().map(FailsafeModule::isEnabled).orElse(false);
    }

    public int getReactionDelayMs() {
        return getFailsafeModule().map(FailsafeModule::getReactionDelayMs).orElse(1000);
    }

    public int getFailsafeGraceDelay() {
        return getFailsafeModule().map(FailsafeModule::getGraceDelayMs).orElse(500);
    }

    public int getDetectionTimeWindow() {
        return getFailsafeModule().map(FailsafeModule::getDetectionWindow).orElse(500);
    }

    public float getRotationSensitivity() {
        return getFailsafeModule().map(FailsafeModule::getRotationSensitivity).orElse(5f);
    }

    public double getPositionThreshold() {
        return getFailsafeModule().map(FailsafeModule::getPositionThreshold).orElse(1.0);
    }

    public String getSelectedReaction() {
        return getFailsafeModule().map(FailsafeModule::getSelectedReaction).orElse("");
    }

    public boolean shouldDisconnectAfterFailsafe() {
        return getFailsafeModule().map(FailsafeModule::shouldDisconnectAfter).orElse(false);
    }

    public int getInventoryFullThreshold() {
        return getFailsafeModule().map(FailsafeModule::getInventoryFullThreshold).orElse(34);
    }

    public boolean isPositionRotationEnabled() {
        return getFailsafeModule().map(FailsafeModule::isPositionRotationEnabled).orElse(true);
    }

    public boolean isInventoryFullEnabled() {
        return getFailsafeModule().map(FailsafeModule::isInventoryFullEnabled).orElse(true);
    }

    public boolean isDisconnectEnabled() {
        return getFailsafeModule().map(FailsafeModule::isDisconnectEnabled).orElse(true);
    }

    public int getReconnectDelayMs() {
        return getFailsafeModule().map(FailsafeModule::getReconnectDelayMs).orElse(5000);
    }

    public int getReconnectTimeoutMs() {
        return getFailsafeModule().map(FailsafeModule::getReconnectTimeoutMs).orElse(10000);
    }

    public int getMaxReconnectAttempts() {
        return getFailsafeModule().map(FailsafeModule::getMaxReconnectAttempts).orElse(5);
    }

    public void refreshFailsafeReactionList() {
        getFailsafeModule().ifPresent(FailsafeModule::refreshReactionList);
    }
}
