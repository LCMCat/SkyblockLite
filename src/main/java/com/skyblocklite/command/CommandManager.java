package com.skyblocklite.command;

import com.skyblocklite.command.commands.BindCmd;
import com.skyblocklite.command.commands.FailsafeCmd;
import com.skyblocklite.command.commands.HudCmd;
import com.skyblocklite.command.commands.NamePCmd;
import com.skyblocklite.command.commands.RecordCmd;
import com.skyblocklite.command.commands.RouteCmd;
import com.skyblocklite.command.commands.SayCmd;
import com.skyblocklite.command.commands.ToggleCmd;
import com.skyblocklite.util.ChatUtils;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

public class CommandManager {

    public static final String PREFIX = ".";

    private final List<Command> commands = new ArrayList<>();

    public CommandManager() {
        register(new BindCmd());
        register(new ToggleCmd());
        register(new NamePCmd());
        register(new SayCmd());
        register(new HudCmd());
        register(new RecordCmd());
        register(new FailsafeCmd());
        register(new RouteCmd());
        commands.sort(Comparator.comparing(Command::getName));
    }

    public void register(Command command) {
        commands.add(command);
    }

    public List<Command> getCommands() {
        return commands;
    }

    public Command getCommand(String name) {
        for (Command c : commands) {
            if (c.getName().equalsIgnoreCase(name)) return c;
        }
        return null;
    }

    public boolean handle(String message) {
        if (message == null || !message.startsWith(PREFIX)) return false;

        String body = message.substring(PREFIX.length()).trim();
        if (body.isEmpty()) {
            ChatUtils.sendError("Unknown command. Type " + PREFIX + "help for help.");
            return true;
        }

        String[] parts = body.split("( )+");
        String name = parts[0];
        String[] args;
        if (parts.length > 1) {
            args = new String[parts.length - 1];
            System.arraycopy(parts, 1, args, 0, args.length);
        } else {
            args = new String[0];
        }

        Command cmd = getCommand(name);
        if (cmd == null) {
            ChatUtils.sendError("Unknown command. Type " + PREFIX + "help for help.");
            return true;
        }

        try {
            cmd.execute(args);
        } catch (Exception e) {
            ChatUtils.sendError("Error executing command: " + e.getMessage());
        }
        return true;
    }
}
