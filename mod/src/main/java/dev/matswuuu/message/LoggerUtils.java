package dev.matswuuu.message;

import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import com.mojang.authlib.properties.PropertyMap;
import dev.xdark.clientapi.chat.Chat;
import dev.xdark.clientapi.entity.EntityPlayerSP;
import dev.xdark.clientapi.event.chat.ChatSend;
import dev.xdark.clientapi.network.NetworkPlayerInfo;
import gg.cristalix.enginex.Enginex;
import lombok.experimental.UtilityClass;

import java.util.*;

@UtilityClass
public class LoggerUtils {

    private final Collection<String> DEV = Arrays.asList("DEVELOPER", "ADMIN");
    public boolean VERBOSE_DEBUG;
    private boolean DISABLED;

    static {
        Enginex.registerEvent(ChatSend.class, event -> {
            if (event.getMessage().equals("/disable-debug")) {
                DISABLED = !DISABLED;
                Enginex.sendChatMessage("§7Debug state: " + (DISABLED ? "§cDISABLED" : "§aENABLED"));
                event.setCancelled(true);
            }
        });
    }

    private boolean isDev() {
        EntityPlayerSP player = Enginex.getPlayer();
        if (player == null) return false;
        UUID playerId = player.getUniqueID();

        NetworkPlayerInfo playerInfo = Enginex.getClientConnection().getPlayerInfo(playerId);
        if (playerInfo == null) return false;

        PropertyMap properties = playerInfo.getGameProfile().getProperties();
        String group = properties.get("group.staff").iterator().next().getValue();
        return DEV.contains(group);
    }

    public Object prettify(Object json) {
        if (!(json instanceof String)) return json;

        try {
            String string = (String) json;
            JsonElement jsonElement = JsonParser.parseString(string);
            return JsonUtils.PRETTY_GSON.toJson(jsonElement);
        } catch (Exception e) {
            return json;
        }
    }

    private void print(String format, Object... args) {
        if (DISABLED) return;
        List<Object> listArgs = new ArrayList<>(Arrays.asList(args));

        if (!listArgs.isEmpty()) {
            int lastIndex = listArgs.size() - 1;
            Object lastArg = listArgs.get(lastIndex);
            if (lastArg instanceof Throwable) {
                Throwable throwable = (Throwable) lastArg;
                throwable.printStackTrace();
                listArgs.remove(lastIndex);
            }
        }

        listArgs.replaceAll(LoggerUtils::prettify);
        Enginex.log(String.format(format, listArgs.toArray()));
    }

    public void debug(String format, Object... args) {
        if (!isDev() && !VERBOSE_DEBUG) return;
        print(format, args);
    }

    public void error(String format, Object... args) {
        print("[ERROR] " + format, args);
    }

}
