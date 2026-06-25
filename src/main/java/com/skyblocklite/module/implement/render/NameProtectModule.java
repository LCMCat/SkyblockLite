package com.skyblocklite.module.implement.render;

import com.skyblocklite.module.Category;
import com.skyblocklite.module.Module;
import com.skyblocklite.module.settings.BooleanSetting;
import com.skyblocklite.module.settings.SettingGroup;
import com.skyblocklite.module.settings.StringSetting;
import net.minecraft.client.network.PlayerListEntry;

import java.util.HashMap;
import java.util.Map;

public class NameProtectModule extends Module {

    private static String replacementName = "You";
    private static final Map<String, String> PLAYER_IGN = new HashMap<>();

    private final BooleanSetting others = new BooleanSetting("Others", "Also hide other players' names", false);
    private final StringSetting name = new StringSetting("Name", "Replacement name for yourself", "You");
    private final SettingGroup general = register("General", others, name);

    public NameProtectModule() {
        super("NameProtect", "Hides names for clean recordings.", Category.RENDER);
    }

    @Override
    public void onEnable() {
        replacementName = name.getValue();
    }

    @Override
    public void onTick() {
        if (!replacementName.equals(name.getValue())) {
            replacementName = name.getValue();
        }
    }

    public static String getReplacementName() {
        return replacementName;
    }

    public static void setReplacementName(String value) {
        replacementName = value;
    }

    public static void putPlayerIgn(String original, String replacement) {
        PLAYER_IGN.put(original, replacement);
    }

    public static Map<String, String> getPlayerIgn() {
        return PLAYER_IGN;
    }

    public static boolean isOthersEnabled() {
        NameProtectModule mod = (NameProtectModule) com.skyblocklite.SkyblockLiteClient.getInstance()
                .getModuleManager().getModule("NameProtect").orElse(null);
        return mod != null && mod.isEnabled() && mod.others.getValue();
    }

    public static boolean isActive() {
        return com.skyblocklite.SkyblockLiteClient.getInstance()
                .getModuleManager().getModule("NameProtect")
                .map(m -> m.isEnabled()).orElse(false);
    }

    public static String protect(String input) {
        if (input == null || input.isEmpty()) return input;
        if (!isActive()) return input;

        MinecraftClientLike.ensureMc();
        if (MinecraftClientLike.player() == null || MinecraftClientLike.world() == null) return input;

        String result = input;

        String myName = MinecraftClientLike.playerName();
        if (myName != null && !myName.isEmpty()) {
            result = result.replace(myName, replacementName)
                    .replace(myName.toLowerCase(), replacementName)
                    .replace(myName.toUpperCase(), replacementName);
        }

        for (Map.Entry<String, String> e : PLAYER_IGN.entrySet()) {
            result = result.replace(e.getKey(), e.getValue());
        }

        if (isOthersEnabled()) {
            for (PlayerListEntry entry : MinecraftClientLike.playerList()) {
                if (entry == null || entry.getProfile() == null) continue;
                String pname = entry.getProfile().name();
                if (pname == null) continue;
                if (!pname.equals(myName) && !PLAYER_IGN.containsKey(pname)) {
                    result = result.replace(pname, "\u00a7r\u00a7k" + pname + "\u00a7r");
                }
            }
        }

        return result;
    }
}
