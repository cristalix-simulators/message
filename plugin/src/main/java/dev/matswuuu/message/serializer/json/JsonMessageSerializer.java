package dev.matswuuu.message.serializer.json;

import dev.matswuuu.message.serializer.MessageSerializer;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.ObjectWriter;

public class JsonMessageSerializer implements MessageSerializer {

    private final ObjectMapper objectMapper;

    public JsonMessageSerializer(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    @Override
    public boolean canSerialize(Object object) {
        return true;
    }

    @Override
    public ByteBuf serialize(Object object) {
        ObjectWriter writer = objectMapper.writerFor(object.getClass());
        byte[] bytes = writer.writeValueAsBytes(object);
        return Unpooled.buffer().writeBytes(bytes);
    }

}
