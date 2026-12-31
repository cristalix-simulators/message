package dev.matswuuu.message;

import dev.matswuuu.message.deserializer.MessageDeserializer;
import dev.matswuuu.message.exception.MessageDeserializationException;
import dev.matswuuu.message.serializer.MessageSerializer;
import io.netty.buffer.ByteBuf;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.jspecify.annotations.NonNull;

import java.util.function.BiConsumer;

public interface MessageService {

    void setDefaultSerializer(@NotNull Class<? extends MessageSerializer> serializerClass);

    void setDefaultDeserializer(@NotNull Class<? extends MessageDeserializer> deserializerClass);

    void send(@NotNull Player player,
              @NotNull String channel,
              @Nullable Object value);

    void send(@NotNull Player player,
              @NotNull String channel,
              @Nullable Object value,
              @NotNull Class<? extends MessageSerializer> targetSerializer);

    void send(@NotNull Iterable<? extends Player> players,
              @NotNull String channel,
              @Nullable Object value);

    void send(@NotNull Iterable<? extends Player> players,
              @NotNull String channel,
              @Nullable Object value,
              @NotNull Class<? extends MessageSerializer> targetSerializer);

    void batch(@NotNull Player player,
               @NotNull Runnable callback);

    @Nullable
    <T> T parseMessage(@NotNull ByteBuf buffer,
                       @NotNull Class<T> type) throws MessageDeserializationException;

    @Nullable
    <T> T parseMessage(@NotNull ByteBuf buffer,
                       @NotNull Class<? extends MessageDeserializer> targetSerializer,
                       @NotNull Class<T> type) throws MessageDeserializationException;

    <T> void registerListener(PayloadListener<T> listener);

    <T> void unregisterListener(PayloadListener<T> listener);

    void unregisterAllListeners();

    default <T> void registerListener(String channel,
                                     Class<T> payloadType,
                                      BiConsumer<Player, T> consumer) {
        registerListener(new PayloadListener<T>() {

            @Override
            public @NotNull String getChannel() {
                return channel;
            }

            @Override
            public @NotNull Class<T> getPayloadType() {
                return payloadType;
            }

            @Override
            public void onMessage(@NotNull Player player, @NonNull T payload) {
                consumer.accept(player, payload);
            }

        });
    }

}
