package com.skyblocklite.command.commands;

import com.skyblocklite.SkyblockLiteClient;
import com.skyblocklite.command.Command;
import com.skyblocklite.module.Module;
import com.skyblocklite.module.implement.render.NameProtectModule;
import com.skyblocklite.util.ChatUtils;

public class NamePCmd extends Command {

    public NamePCmd() {
        super("rename", "Set display name used by NameProtect", "<name> | <player> <name>");
    }

    @Override
    public void execute(String[] args) {
        Module np = SkyblockLiteClient.getInstance().getModuleManager().getModule("NameProtect").orElse(null);

        if (args.length == 1) {
            NameProtectModule.setReplacementName(args[0]
                    .replace("&", "\u00a7")
                    .replace("\\_", "/*/<>/*/")
                    .replace("_", " ")
                    .replace("/*/<>/*/", "_"));

            if (np != null && np.isEnabled()) {
                ChatUtils.sendSuccess("Display name changed to \u00a76" + NameProtectModule.getReplacementName());
            } else {
                ChatUtils.sendError("You need to enable NameProtect to use the command");
            }
        } else if (args.length == 2) {
            if (np != null && np.isEnabled()) {
                String replacement = args[1]
                        .replace("\\_", "/*/<>/*/")
                        .replace("_", " ")
                        .replace("/*/<>/*/", "_");
                NameProtectModule.putPlayerIgn(args[0], replacement);
                ChatUtils.sendSuccess("Display name changed to \u00a76" + args[1]);
            } else {
                ChatUtils.sendError("You need to enable NameProtect to use the command");
            }
        } else {
            syntaxError();
        }
    }
}
