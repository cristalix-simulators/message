package dev.matswuuu.message.serializer;

import dev.matswuuu.message.exception.MessageSerializationException;
import io.netty.buffer.ByteBuf;

public interface MessageSerializer {

    boolean canSerialize(Object object);

    ByteBuf serialize(Object object) throws MessageSerializationException;

}
