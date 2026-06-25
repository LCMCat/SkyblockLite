package com.skyblocklite.command.commands;

import com.skyblocklite.SkyblockLiteClient;
import com.skyblocklite.command.Command;
import com.skyblocklite.module.Module;
import com.skyblocklite.util.ChatUtils;

public class ToggleCmd extends Command {

    public ToggleCmd() {
        super("t", "Toggle specified module.", "<module>");
    }

    @Override
    public void execute(String[] args) {
        if (args.length < 1) {
            syntaxError();
            return;
        }

        Module mod = SkyblockLiteClient.getInstance().getModuleManager().getModule(args[0]).orElse(null);
        if (mod == null) {
            ChatUtils.sendError("Invalid module (" + args[0] + ")");
            return;
        }
        mod.toggle();
        ChatUtils.sendSuccess(mod.getName() + " is now " + (mod.isEnabled() ? "\u00a7aON" : "\u00a7cOFF"));
    }
}
