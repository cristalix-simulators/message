package dev.matswuuu.message.queue;

import com.google.common.collect.HashMultimap;
import com.google.common.collect.Multimap;
import dev.matswuuu.message.event.ModLoadedEvent;
import dev.xdark.feder.NetUtil;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import io.netty.channel.ChannelDuplexHandler;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.ChannelPipeline;
import io.netty.channel.ChannelPromise;
import lombok.Getter;
import net.minecraft.server.v1_12_R1.MinecraftServer;
import net.minecraft.server.v1_12_R1.PacketPlayOutCustomPayload;
import net.minecraft.server.v1_12_R1.PlayerConnection;
import org.bukkit.Bukkit;
import org.bukkit.craftbukkit.v1_12_R1.entity.CraftPlayer;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.plugin.Plugin;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

public class DeferredMessageHandler implements Listener {

    @Getter
    private final Set<QueueInfo> queueInfos = new HashSet<>();
    private final Multimap<UUID, MessageQueue> playerQueues = HashMultimap.create();

    public DeferredMessageHandler(Plugin plugin, String loadChannel) {
        Bukkit.getMessenger().registerIncomingPluginChannel(plugin, loadChannel, (_, player, data) -> {
            NetUtil.readUtf8(Unpooled.wrappedBuffer(data));
            ByteBuf buffer = Unpooled.wrappedBuffer(data);
            String modName = NetUtil.readUtf8(buffer);
            onModLoaded(player, modName);
            new ModLoadedEvent(player, modName).callEvent();
        });
    }

    public void addQueueInfo(QueueInfo queueInfo) {
        queueInfos.add(queueInfo);
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onPlayerJoin(PlayerJoinEvent event) {
        Player player = event.getPlayer();
        UUID playerId = player.getUniqueId();

        for (QueueInfo queueInfo : queueInfos) {
            MessageQueue queue = queueInfo.createQueue();
            playerQueues.put(playerId, queue);
        }

        Handler handler = new Handler(playerId);
        PlayerConnection connection = ((CraftPlayer) player).getHandle().playerConnection;
        ChannelPipeline pipeline = connection.networkManager.channel.pipeline();
        pipeline.addBefore("packet_handler", playerId + "_" + UUID.randomUUID(), handler);
    }

    @EventHandler
    public void onPlayerQuit(PlayerQuitEvent event) {
        Player player = event.getPlayer();
        UUID playerId = player.getUniqueId();
        playerQueues.removeAll(playerId);
    }

    private void onModLoaded(Player player, String modName) {
        UUID playerId = player.getUniqueId();
        playerQueues.get(playerId).stream()
                .filter(queue -> queue.addLoadedMod(modName))
                .findFirst()
                .ifPresent(queue -> {
                    if (!queue.areModsLoaded()) return;

                    List<PacketPlayOutCustomPayload> waitingPackets = queue.pollWaitingPackets();
                    PlayerConnection connection = ((CraftPlayer) player).getHandle().playerConnection;
                    for (PacketPlayOutCustomPayload packet : waitingPackets) {
                        connection.sendPacket(packet);
                    }
                });
    }

    private class Handler extends ChannelDuplexHandler {

        private final UUID playerId;

        private Handler(UUID playerId) {
            this.playerId = playerId;
        }

        @Override
        public void write(ChannelHandlerContext ctx, Object msg, ChannelPromise promise) throws Exception {
            if (!(msg instanceof PacketPlayOutCustomPayload payload)) {
                super.write(ctx, msg, promise);
                return;
            }

            String channel = payload.a;
            MessageQueue queue = playerQueues.get(playerId).stream()
                    .filter(v -> v.supportsChannel(channel))
                    .findFirst()
                    .orElse(null);
            if (queue == null || queue.areModsLoaded()) {
                super.write(ctx, msg, promise);
                return;
            }

            switch (queue.getAction()) {
                case PASS -> {
                }
                case WAIT -> {
                    queue.addWaitingPacket(payload);
                    if (queue.isPacketLimitReached()) {
                        MinecraftServer.SERVER.postToMainThread(() ->
                                Bukkit.getPlayer(playerId).kickPlayer("Too many waiting packets"));
                    }
                }
            }
        }

    }

}
