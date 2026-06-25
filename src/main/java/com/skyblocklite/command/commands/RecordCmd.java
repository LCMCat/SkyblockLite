package com.skyblocklite.command.commands;

import com.skyblocklite.command.Command;
import com.skyblocklite.reaction.ReactionRecorder;
import com.skyblocklite.reaction.ReactionStore;
import com.skyblocklite.util.ChatUtils;

import java.util.List;

public class RecordCmd extends Command {

    public RecordCmd() {
        super("record", "Record a failsafe reaction.", "<name>", "stop", "list", "delete <name>", "play <name>");
    }

    @Override
    public void execute(String[] args) {
        if (args.length < 1) {
            syntaxError();
            return;
        }

        String sub = args[0].toLowerCase();

        if (sub.equals("stop")) {
            if (!ReactionRecorder.getInstance().isRecording()) {
                ChatUtils.sendError("Not currently recording.");
                return;
            }
            ReactionRecorder.getInstance().stop();
            return;
        }

        if (sub.equals("list")) {
            List<String> names = ReactionStore.listNames();
            if (names.isEmpty()) {
                ChatUtils.send("No recordings found in " + ReactionStore.getRecordingsDir());
            } else {
                ChatUtils.send("\u00a7aRecordings (" + names.size() + "):");
                for (String n : names) ChatUtils.send("  \u00a77- " + n);
            }
            return;
        }

        if (sub.equals("delete") && args.length >= 2) {
            String name = args[1];
            boolean ok = ReactionStore.delete(name);
            ChatUtils.send(ok ? ("\u00a7aDeleted recording: " + name) : ("\u00a7cNo such recording: " + name));
            com.skyblocklite.SkyblockLiteClient.getInstance().refreshFailsafeReactionList();
            return;
        }

        if (sub.equals("play") && args.length >= 2) {
            String name = args[1];
            if (!ReactionStore.getRecordingFile(name).toFile().exists()) {
                ChatUtils.sendError("No such recording: " + name);
                return;
            }
            ChatUtils.sendSuccess("Playing recording: " + name);
            com.skyblocklite.reaction.ReactionPlayer.getInstance().play(name, c ->
                    ChatUtils.send("\u00a7aPlayback finished."));
            return;
        }

        // Default: start recording with the given name
        if (ReactionRecorder.getInstance().isRecording()) {
            ChatUtils.sendError("Already recording. Type .record stop first.");
            return;
        }
        ReactionRecorder.getInstance().start(sub);
    }
}
