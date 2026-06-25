package com.skyblocklite.command.commands;

import com.skyblocklite.command.Command;
import net.minecraft.client.MinecraftClient;
import net.minecraft.text.Text;

public class SayCmd extends Command {

    public SayCmd() {
        super("say", "Say the specified message.", "<message>");
    }

    @Override
    public void execute(String[] args) {
        if (args.length < 1) {
            syntaxError();
            return;
        }

        StringBuilder message = new StringBuilder();
        for (int i = 0; i < args.length; i++) {
            if (i > 0) message.append(" ");
            message.append(args[i]);
        }

        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc.player != null && mc.getNetworkHandler() != null) {
            try {
                mc.getNetworkHandler().sendChatMessage(message.toString());
            } catch (Throwable t) {
                mc.player.sendMessage(Text.literal("\u00a7cFailed to send message."), false);
            }
        }
    }
}
