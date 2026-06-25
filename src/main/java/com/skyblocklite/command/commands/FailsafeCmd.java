package com.skyblocklite.command.commands;

import com.skyblocklite.command.Command;
import com.skyblocklite.failsafe.FailsafeManager;
import com.skyblocklite.util.ChatUtils;

public class FailsafeCmd extends Command {

    public FailsafeCmd() {
        super("failsafe", "Failsafe system control.", "test", "reset");
    }

    @Override
    public void execute(String[] args) {
        if (args.length < 1) {
            syntaxError();
            return;
        }
        String sub = args[0].toLowerCase();
        switch (sub) {
            case "test" -> {
                if (FailsafeManager.getInstance().hasTriggeredFailsafe()) {
                    ChatUtils.sendError("A failsafe is already triggered.");
                    return;
                }
                ChatUtils.sendSuccess("Test failsafe triggered.");
                FailsafeManager.getInstance().requestTestTrigger();
            }
            case "reset" -> {
                FailsafeManager.getInstance().stopAll();
                ChatUtils.sendSuccess("Failsafe state reset.");
            }
            default -> syntaxError();
        }
    }
}
