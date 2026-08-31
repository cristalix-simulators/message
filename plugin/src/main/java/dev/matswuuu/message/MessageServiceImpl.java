package dev.matswuuu.message;

import dev.matswuuu.message.deserializer.MessageDeserializer;
import dev.matswuuu.message.deserializer.json.JsonMessageDeserializer;
import dev.matswuuu.message.exception.MessageDeserializationException;
import dev.matswuuu.message.exception.MessageSerializationException;
import dev.matswuuu.message.serializer.MessageSerializer;
import dev.matswuuu.message.serializer.json.JsonMessageSerializer;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import lombok.Setter;
import lombok.extern.slf4j.Slf4j;
import net.minecraft.server.v1_12_R1.*;
import org.bukkit.Bukkit;
import org.bukkit.craftbukkit.v1_12_R1.entity.CraftPlayer;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;
import org.bukkit.plugin.messaging.PluginMessageListener;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import tools.jackson.databind.ObjectMapper;

import java.nio.charset.StandardCharsets;
import java.util.*;

@Slf4j
public class MessageServiceImpl implements MessageService {

    private static final int CUSTOM_PAYLOAD_LIMIT = 1_048_576;
    private static final int BATCH_HEADER_SIZE = Integer.BYTES;
    private static final int BATCH_ENTRY_FIXED_SIZE = Integer.BYTES + Integer.BYTES;

    private final Plugin plugin;
    private final Set<MessageSerializer> serializers;
    private final Set<MessageDeserializer> deserializers;
    private final Map<PayloadListener<?>, PluginMessageListener> registeredListeners = new IdentityHashMap<>();
    private final ThreadLocal<Batch> activeBatch = new ThreadLocal<>();
    private MessageSerializer defaultSerializer;
    private MessageDeserializer defaultDeserializer;
    @Setter
    private String batchChannel = "mtsw:batch";

    public MessageServiceImpl(Plugin plugin,
                              Set<MessageSerializer> serializers,
                              Set<MessageDeserializer> deserializers,
                              Set<PayloadListener<?>> listeners) {
        this.plugin = plugin;
        this.serializers = serializers;
        this.deserializers = deserializers;

        setDefaultSerializer(JsonMessageSerializer.class);
        setDefaultDeserializer(JsonMessageDeserializer.class);

        for (PayloadListener<?> listener : listeners) {
            registerListener(listener);
        }
    }

    public MessageServiceImpl(Plugin plugin, ObjectMapper objectMapper) {
        this(
                plugin,
                Set.of(new JsonMessageSerializer(objectMapper)),
                Set.of(new JsonMessageDeserializer(objectMapper)),
                Collections.emptySet()
        );
    }

    private byte[] serialize(Object value, MessageSerializer serializer) {
        try {
            ByteBuf rawBuffer = serializer.serialize(value);
            byte[] bytes = new byte[rawBuffer.readableBytes()];
            rawBuffer.getBytes(rawBuffer.readerIndex(), bytes);
            return bytes;
        } catch (MessageSerializationException e) {
            log.error("Failed to serialize message for object {}", value, e);
            throw new RuntimeException(e);
        }
    }

    private MessageSerializer getSerializer(Object value) {
        if (defaultSerializer != null) return defaultSerializer;
        for (MessageSerializer serializer : serializers) {
            if (serializer.canSerialize(value)) return serializer;
        }
        throw new RuntimeException("No serializer found for %s".formatted(value.getClass()));
    }

    private MessageDeserializer getDeserializer(Class<?> type) {
        if (defaultDeserializer != null) return defaultDeserializer;
        for (MessageDeserializer deserializer : deserializers) {
            if (deserializer.canDeserialize(type)) return deserializer;
        }
        throw new RuntimeException("No deserializer found for %s".formatted(type));
    }

    private MessageSerializer getTargetSerializer(Class<? extends MessageSerializer> targetSerializer) {
        for (MessageSerializer serializer : serializers) {
            if (serializer.getClass() == targetSerializer) return serializer;
        }
        throw new RuntimeException("Serializer %s not found".formatted(targetSerializer));
    }

    private MessageDeserializer getTargetDeserializer(Class<? extends MessageDeserializer> targetDeserializer) {
        for (MessageDeserializer deserializer : deserializers) {
            if (deserializer.getClass() == targetDeserializer) return deserializer;
        }
        throw new RuntimeException("Deserializer %s not found".formatted(targetDeserializer));
    }

    private PacketDataSerializer serializePacket(Object value, MessageSerializer serializer) {
        if (value == null) {
            return new PacketDataSerializer(Unpooled.EMPTY_BUFFER);
        }

        byte[] bytes = serialize(value, serializer);
        return new PacketDataSerializer(Unpooled.wrappedBuffer(bytes));
    }

    private boolean sendPacket(Player player, Packet<?>... packets) {
        EntityPlayer entityPlayer = ((CraftPlayer) player).getHandle();
        PlayerConnection connection = entityPlayer.playerConnection;
        if (connection == null || connection.isDisconnected()) return false;

        for (Packet<?> packet : packets) {
            connection.sendPacket(packet);
        }

        return true;
    }

    private boolean sendSerialized(Player player,
                                   String channel,
                                   PacketDataSerializer packetDataSerializer) {
        Batch batch = activeBatch.get();
        if (batch != null
                && batch.playerId().equals(player.getUniqueId())
                && !channel.equals(batchChannel)) {
            batch.payloads().add(new BatchedPayload(channel, packetDataSerializer.copy()));
            return true;
        }

        PacketPlayOutCustomPayload packet = new PacketPlayOutCustomPayload(channel, packetDataSerializer);
        return sendPacket(player, packet);
    }

    private void send(Iterable<? extends Player> players,
                      String channel,
                      PacketDataSerializer packetDataSerializer) {
        for (Player player : players) {
            PacketDataSerializer copy = new PacketDataSerializer(packetDataSerializer.copy());
            sendSerialized(player, channel, copy);
        }
    }

    private void writeString(ByteBuf buffer, String value) {
        byte[] bytes = value.getBytes(StandardCharsets.UTF_8);
        buffer.writeInt(bytes.length);
        buffer.writeBytes(bytes);
    }

    private int getBatchEntrySize(BatchedPayload payload) {
        int channelSize = payload.channel().getBytes(StandardCharsets.UTF_8).length;
        return BATCH_ENTRY_FIXED_SIZE + channelSize + payload.data().readableBytes();
    }

    private PacketDataSerializer serializeBatch(List<BatchedPayload> payloads) {
        ByteBuf buffer = Unpooled.buffer();
        buffer.writeInt(payloads.size());

        for (BatchedPayload payload : payloads) {
            ByteBuf data = payload.data();
            writeString(buffer, payload.channel());
            buffer.writeInt(data.readableBytes());
            buffer.writeBytes(data, data.readerIndex(), data.readableBytes());
        }

        return new PacketDataSerializer(buffer);
    }

    private void sendBatch(Player player, List<BatchedPayload> payloads) {
        if (!payloads.isEmpty()) {
            sendSerialized(player, batchChannel, serializeBatch(payloads));
        }
    }

    private void sendSingleBatchedPayload(Player player, BatchedPayload payload) {
        sendSerialized(player, payload.channel(), new PacketDataSerializer(payload.data().copy()));
    }

    private void flushBatch(Player player, List<BatchedPayload> payloads) {
        if (payloads.isEmpty()) {
            return;
        }

        if (payloads.size() == 1) {
            sendSingleBatchedPayload(player, payloads.getFirst());
            return;
        }

        List<BatchedPayload> batchPayloads = new ArrayList<>();
        int batchSize = BATCH_HEADER_SIZE;
        for (BatchedPayload payload : payloads) {
            int entrySize = getBatchEntrySize(payload);
            if (BATCH_HEADER_SIZE + entrySize > CUSTOM_PAYLOAD_LIMIT) {
                sendBatch(player, batchPayloads);
                batchPayloads.clear();
                batchSize = BATCH_HEADER_SIZE;
                sendSingleBatchedPayload(player, payload);
                continue;
            }

            if (!batchPayloads.isEmpty() && batchSize + entrySize > CUSTOM_PAYLOAD_LIMIT) {
                sendBatch(player, batchPayloads);
                batchPayloads.clear();
                batchSize = BATCH_HEADER_SIZE;
            }

            batchPayloads.add(payload);
            batchSize += entrySize;
        }

        sendBatch(player, batchPayloads);
    }

    @Override
    public void setDefaultSerializer(@NotNull Class<? extends MessageSerializer> serializerClass) {
        this.defaultSerializer = getTargetSerializer(serializerClass);
    }

    @Override
    public void setDefaultDeserializer(@NotNull Class<? extends MessageDeserializer> deserializerClass) {
        this.defaultDeserializer = getTargetDeserializer(deserializerClass);
    }

    @Override
    public void send(@NotNull Player player,
                     @NotNull String channel,
                     @Nullable Object value) {
        MessageSerializer serializer = getSerializer(value);
        PacketDataSerializer packetDataSerializer = serializePacket(value, serializer);
        sendSerialized(player, channel, packetDataSerializer);
    }

    @Override
    public void send(@NotNull Player player,
                     @NotNull String channel,
                     @Nullable Object value,
                     @NotNull Class<? extends MessageSerializer> targetSerializer) {
        MessageSerializer serializer = getTargetSerializer(targetSerializer);
        PacketDataSerializer packetDataSerializer = serializePacket(value, serializer);
        sendSerialized(player, channel, packetDataSerializer);
    }

    @Override
    public void send(@NotNull Iterable<? extends Player> players,
                     @NotNull String channel,
                     @Nullable Object value,
                     @NotNull Class<? extends MessageSerializer> targetSerializer) {
        MessageSerializer serializer = getTargetSerializer(targetSerializer);
        PacketDataSerializer packetDataSerializer = serializePacket(value, serializer);
        send(players, channel, packetDataSerializer);
    }

    @Override
    public void send(@NotNull Iterable<? extends Player> players,
                     @NotNull String channel,
                     @Nullable Object value) {
        MessageSerializer serializer = getSerializer(value);
        PacketDataSerializer packetDataSerializer = serializePacket(value, serializer);
        send(players, channel, packetDataSerializer);
    }

    @Override
    public void batch(@NotNull Player player,
                      @NotNull Runnable callback) {
        if (activeBatch.get() != null) {
            callback.run();
            return;
        }

        Batch batch = new Batch(player.getUniqueId(), new ArrayList<>());
        activeBatch.set(batch);
        try {
            callback.run();
        } finally {
            activeBatch.remove();
        }

        flushBatch(player, batch.payloads());
    }

    @Override
    public <T> @Nullable T parseMessage(@NotNull ByteBuf buffer,
                                       @NotNull Class<T> type) throws MessageDeserializationException {
        if (type == Void.class) {
            return null;
        }
        try {
            MessageDeserializer deserializer = getDeserializer(type);
            return deserializer.deserialize(buffer, type);
        } catch (MessageDeserializationException e) {
            throw e;
        } catch (Exception e) {
            throw new MessageDeserializationException(e);
        }
    }

    @Override
    public <T> @Nullable T parseMessage(@NotNull ByteBuf buffer,
                                       @NotNull Class<? extends MessageDeserializer> deserializerClass,
                                       @NotNull Class<T> type) throws MessageDeserializationException {
        if (type == Void.class) {
            return null;
        }
        MessageDeserializer deserializer = getTargetDeserializer(deserializerClass);
        return deserializer.deserialize(buffer, type);
    }

    @Override
    public <T> void registerListener(PayloadListener<T> listener) {
        String channel = listener.getChannel();
        Class<T> type = listener.getPayloadType();
        Class<? extends MessageDeserializer> targetDeserializer = listener.getDeserializerClass();

        PluginMessageListener pluginMessageListener = (_, player, data) -> {
            T message;

            try {
                ByteBuf buffer = Unpooled.buffer(data.length).writeBytes(data);

                if (targetDeserializer != null) {
                    message = parseMessage(buffer, targetDeserializer, type);
                } else {
                    message = parseMessage(buffer, type);
                }
            } catch (MessageDeserializationException e) {
                log.error("Failed to deserialize message for player {}, channel {}", player.getUniqueId(), channel, e);
                return;
            }

            try {
                log.debug("Received a payload message for channel '{}' from player '{}' with data '{}'",
                        channel, player.getUniqueId(), Arrays.toString(data));
                listener.onMessage(player, message);
            } catch (Throwable e) {
                log.error("Unexpected exception occurred invoking message listener {}", listener.getClass(), e);
            }
        };

        if (registeredListeners.putIfAbsent(listener, pluginMessageListener) != null) {
            return;
        }

        Bukkit.getMessenger().registerIncomingPluginChannel(plugin, channel, pluginMessageListener);
    }

    @Override
    public <T> void unregisterListener(PayloadListener<T> listener) {
        PluginMessageListener pluginMessageListener = registeredListeners.remove(listener);
        if (pluginMessageListener == null) {
            return;
        }

        Bukkit.getMessenger().unregisterIncomingPluginChannel(plugin, listener.getChannel(), pluginMessageListener);
    }

    @Override
    public void unregisterAllListeners() {
        registeredListeners.forEach((listener, pluginMessageListener) ->
                Bukkit.getMessenger().unregisterIncomingPluginChannel(plugin, listener.getChannel(), pluginMessageListener)
        );
        registeredListeners.clear();
    }

    private record Batch(UUID playerId, List<BatchedPayload> payloads) {
    }

    private record BatchedPayload(String channel, ByteBuf data) {
    }

}
