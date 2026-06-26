package com.skyblocklite.module.implement.failsafe;

import com.skyblocklite.SkyblockLiteClient;
import com.skyblocklite.failsafe.FailsafeManager;
import com.skyblocklite.module.Category;
import com.skyblocklite.module.Module;
import com.skyblocklite.module.settings.BooleanSetting;
import com.skyblocklite.module.settings.DoubleSetting;
import com.skyblocklite.module.settings.IntegerSetting;
import com.skyblocklite.module.settings.SettingGroup;
import com.skyblocklite.module.settings.StringListSetting;
import com.skyblocklite.reaction.ReactionStore;
import com.skyblocklite.util.ChatUtils;

import java.util.List;

/**
 * Module that exposes all Failsafe system configuration in the ClickGUI.
 * Toggling this module ON/OFF is the master switch for the failsafe system.
 */
public class FailsafeModule extends Module {

    private final IntegerSetting reactionDelayMs = new IntegerSetting(
            "Reaction Delay (ms)", "Delay before reacting after failsafe commits", 1000, 0, 10000);
    private final IntegerSetting graceDelayMs = new IntegerSetting(
            "Grace Delay (ms)", "Detection grace window before committing a failsafe", 500, 0, 5000);
    private final IntegerSetting detectionWindow = new IntegerSetting(
            "Detection Window (ms)", "Re-evaluation window inside the detector", 500, 0, 5000);
    private final DoubleSetting rotationSensitivity = new DoubleSetting(
            "Rotation Sensitivity (deg)", "Yaw/pitch delta threshold", 5.0, 0.5, 90.0, 0.5);
    private final DoubleSetting positionThreshold = new DoubleSetting(
            "Position Threshold (blocks)", "Position delta threshold", 1.0, 0.1, 50.0, 0.1);
    private final IntegerSetting inventoryFullThreshold = new IntegerSetting(
            "Inv Full Threshold", "Slots filled to trigger inventory-full failsafe", 34, 1, 36);
    private final StringListSetting selectedReaction = new StringListSetting(
            "Reaction", "Which recording to play on trigger", "");
    private final BooleanSetting disconnectAfter = new BooleanSetting(
            "Disconnect After", "Disconnect from the server after the reaction finishes", false);
    private final BooleanSetting testTrigger = new BooleanSetting(
            "Test Trigger", "Click to simulate a failsafe trigger", false);
    private final BooleanSetting enablePositionRotation = new BooleanSetting(
            "Position/Rotation Check", "Enable detection of forced position/rotation changes", true);
    private final BooleanSetting enableInventoryFull = new BooleanSetting(
            "Inventory Full", "Enable detection of a nearly-full inventory", true);
    private final BooleanSetting enableDisconnect = new BooleanSetting(
            "Disconnect", "Enable auto-reconnect after disconnect", true);
    private final IntegerSetting reconnectDelayMs = new IntegerSetting(
            "Reconnect Delay (ms)", "Delay before attempting reconnect", 5000, 500, 60000);
    private final IntegerSetting reconnectTimeoutMs = new IntegerSetting(
            "Reconnect Timeout (ms)", "Give up on a reconnect attempt after this long", 10000, 1000, 60000);
    private final IntegerSetting maxReconnectAttempts = new IntegerSetting(
            "Max Reconnect Attempts", "Controlled-crash after this many failed reconnects", 5, 1, 50);

    private final SettingGroup general = register("General",
            reactionDelayMs, graceDelayMs, detectionWindow, rotationSensitivity, positionThreshold, inventoryFullThreshold);
    private final SettingGroup reaction = register("Reaction",
            selectedReaction, disconnectAfter, testTrigger);
    private final SettingGroup toggles = register("Failsafes",
            enablePositionRotation, enableInventoryFull, enableDisconnect);
    private final SettingGroup disconnect = register("Disconnect",
            reconnectDelayMs, reconnectTimeoutMs, maxReconnectAttempts);

    public FailsafeModule() {
        super("Failsafe", "Detects staff checks and plays a recorded reaction.", Category.FAILSAFE);
        refreshReactionList();
    }

    @Override
    public void onEnable() {
        ChatUtils.sendSuccess("Failsafe system enabled.");
    }

    @Override
    public void onDisable() {
        FailsafeManager.getInstance().stopAll();
        ChatUtils.sendSuccess("Failsafe system disabled.");
    }

    @Override
    public void onTick() {
        // Test trigger button: when user toggles it on, fire a test and reset it.
        if (testTrigger.getValue()) {
            testTrigger.setValue(false);
            if (!FailsafeManager.getInstance().hasTriggeredFailsafe()) {
                ChatUtils.sendSuccess("Test failsafe triggered.");
                FailsafeManager.getInstance().requestTestTrigger();
            }
        }
    }

    public void refreshReactionList() {
        List<String> names = ReactionStore.listNames();
        selectedReaction.setModes(names);
    }

    public int getReactionDelayMs() { return reactionDelayMs.getValue(); }
    public int getGraceDelayMs() { return graceDelayMs.getValue(); }
    public int getDetectionWindow() { return detectionWindow.getValue(); }
    public float getRotationSensitivity() { return rotationSensitivity.getValue().floatValue(); }
    public double getPositionThreshold() { return positionThreshold.getValue(); }
    public String getSelectedReaction() { return selectedReaction.getValue(); }
    public boolean shouldDisconnectAfter() { return disconnectAfter.getValue(); }
    public int getInventoryFullThreshold() { return inventoryFullThreshold.getValue(); }
    public boolean isPositionRotationEnabled() { return enablePositionRotation.getValue(); }
    public boolean isInventoryFullEnabled() { return enableInventoryFull.getValue(); }
    public boolean isDisconnectEnabled() { return enableDisconnect.getValue(); }
    public int getReconnectDelayMs() { return reconnectDelayMs.getValue(); }
    public int getReconnectTimeoutMs() { return reconnectTimeoutMs.getValue(); }
    public int getMaxReconnectAttempts() { return maxReconnectAttempts.getValue(); }
}
