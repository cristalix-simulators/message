package dev.matswuuu.message;

import dev.matswuuu.message.deserializer.MessageDeserializer;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.lang.reflect.ParameterizedType;
import java.lang.reflect.Type;

public interface PayloadListener<T>  {

    @NotNull
    @SuppressWarnings("unchecked")
    default Class<T> getPayloadType() {
        Type superType = getClass().getGenericInterfaces()[0];
        if (superType instanceof ParameterizedType parameterized) {
            return (Class<T>) parameterized.getActualTypeArguments()[0];
        }

        throw new IllegalStateException("Can not determine type of payload type");
    }

    @Nullable
    default Class<? extends MessageDeserializer> getDeserializerClass() {
        return null;
    }

    @NotNull
    String getChannel();

    void onMessage(@NotNull Player player, @NotNull T payload);

}
