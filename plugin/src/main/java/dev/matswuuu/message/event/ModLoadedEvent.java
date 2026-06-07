package dev.matswuuu.message.event;

import lombok.Getter;
import org.bukkit.entity.Player;
import org.bukkit.event.HandlerList;
import org.bukkit.event.player.PlayerEvent;

@Getter
public class ModLoadedEvent extends PlayerEvent {

    private static final HandlerList handlers = new HandlerList();

    private final String modName;

    public ModLoadedEvent(Player who, String modName) {
        super(who);
        this.modName = modName;
    }

    public static HandlerList getHandlerList() {
        return handlers;
    }

    @Override
    public HandlerList getHandlers() {
        return handlers;
    }

}
