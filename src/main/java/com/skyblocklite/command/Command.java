package com.skyblocklite.command;

import com.skyblocklite.util.ChatUtils;

public abstract class Command {

    private final String name;
    private final String help;
    private final String[] syntax;

    public Command(String name, String help, String... syntax) {
        this.name = name;
        this.help = help;
        this.syntax = syntax;
    }

    public final String getName() { return name; }
    public final String getHelp() { return help; }
    public final String[] getSyntax() { return syntax; }

    protected void syntaxError() {
        ChatUtils.sendError("Invalid arguments." + getUsage());
    }

    protected String getUsage() {
        StringBuilder sb = new StringBuilder();
        for (String s : syntax) {
            sb.append("\n\u00a77.").append(name).append(" ").append(s);
        }
        return sb.toString();
    }

    public abstract void execute(String[] args);
}
