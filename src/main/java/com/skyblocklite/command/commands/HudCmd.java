package com.skyblocklite.command.commands;

import com.skyblocklite.SkyblockLiteClient;
import com.skyblocklite.command.Command;
import com.skyblocklite.util.ChatUtils;

public class HudCmd extends Command {

    public HudCmd() {
        super("hud", "Toggle HUD edit mode (UI editing).", "");
    }

    @Override
    public void execute(String[] args) {
        SkyblockLiteClient.getInstance().getHudManager().toggleEditMode();
        boolean on = SkyblockLiteClient.getInstance().getHudManager().isEditMode();
        ChatUtils.sendSuccess("HUD edit mode is now " + (on ? "\u00a7aON\u00a7r (drag HUD elements; chat can stay open)" : "\u00a7cOFF"));
    }
}
