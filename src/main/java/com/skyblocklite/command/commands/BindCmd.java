package com.skyblocklite.command.commands;

import com.skyblocklite.SkyblockLiteClient;
import com.skyblocklite.command.Command;
import com.skyblocklite.module.Module;
import com.skyblocklite.util.ChatUtils;
import com.skyblocklite.util.KeyUtil;

public class BindCmd extends Command {

    public BindCmd() {
        super("bind", "Bind a module to a key", "<module> <key> | clear");
    }

    @Override
    public void execute(String[] args) {
        if (args.length < 1) {
            syntaxError();
            return;
        }

        if (args[0].equalsIgnoreCase("clear")) {
            for (Module m : SkyblockLiteClient.getInstance().getModuleManager().getModules()) {
                m.setKeyCode(-1);
            }
            ChatUtils.sendSuccess("Cleared all binds.");
            return;
        }

        if (args.length < 2) {
            syntaxError();
            return;
        }

        Module mod = SkyblockLiteClient.getInstance().getModuleManager().getModule(args[0]).orElse(null);
        if (mod == null) {
            ChatUtils.sendError("Invalid module name (" + args[0] + ")");
            return;
        }

        int key = KeyUtil.getKeyCode(args[1]);
        if (key < 0) {
            ChatUtils.sendError("Invalid key (" + args[1] + ")");
            return;
        }

        mod.setKeyCode(key);
        ChatUtils.sendSuccess("\u00a76" + mod.getName() + "\u00a7r was bound to \u00a76" + KeyUtil.getKeyName(mod.getKeyCode()) + "\u00a7r Key.");
    }
}
