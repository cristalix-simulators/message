package dev.matswuuu.message.queue;

import lombok.Data;
import net.minecraft.server.v1_12_R1.PacketPlayOutCustomPayload;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

@Data
public class MessageQueue {

    private static final int MAX_PACKETS = 1000;

    private final String namespace;
    private final Set<String> mods;
    private final QueueInfo.Action action;
    private final Set<String> loadedMods = new HashSet<>();
    private final List<PacketPlayOutCustomPayload> waitingPackets = new ArrayList<>();

    public MessageQueue(String namespace, Set<String> mods, QueueInfo.Action action) {
        this.namespace = namespace;
        this.mods = mods;
        this.action = action;
    }

    public boolean addLoadedMod(String modName) {
        if (mods.contains(modName)) {
            return loadedMods.add(modName);
        } else {
            return false;
        }
    }

    public boolean supportsChannel(String channel) {
        return channel.startsWith(namespace);
    }

    public boolean areModsLoaded() {
        return loadedMods.containsAll(mods);
    }

    public void addWaitingPacket(PacketPlayOutCustomPayload packet) {
        waitingPackets.add(packet);
    }

    public boolean isPacketLimitReached() {
        return waitingPackets.size() >= MAX_PACKETS;
    }

    public List<PacketPlayOutCustomPayload> pollWaitingPackets() {
        List<PacketPlayOutCustomPayload> packetsToReturn = List.copyOf(waitingPackets);
        waitingPackets.clear();
        return packetsToReturn;
    }

}
