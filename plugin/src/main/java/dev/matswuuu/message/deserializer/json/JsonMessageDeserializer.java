package dev.matswuuu.message.deserializer.json;

import dev.matswuuu.message.deserializer.MessageDeserializer;
import io.netty.buffer.ByteBuf;
import tools.jackson.databind.ObjectMapper;

public class JsonMessageDeserializer implements MessageDeserializer {

    private final ObjectMapper objectMapper;

    public JsonMessageDeserializer(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    @Override
    public boolean canDeserialize(Class<?> type) {
        return true;
    }

    @Override
    public <T> T deserialize(ByteBuf buffer, Class<T> type) {
        int length = buffer.readableBytes();
        byte[] bytes = new byte[length];
        buffer.readBytes(bytes);
        return objectMapper.readValue(bytes, type);
    }

}
