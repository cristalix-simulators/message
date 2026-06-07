package dev.matswuuu.message.deserializer;

import dev.matswuuu.message.exception.MessageDeserializationException;
import io.netty.buffer.ByteBuf;

public interface MessageDeserializer {

    boolean canDeserialize(Class<?> type);

    <T> T deserialize(ByteBuf buffer, Class<T> type) throws MessageDeserializationException;

}
