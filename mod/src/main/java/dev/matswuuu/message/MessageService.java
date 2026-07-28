package dev.matswuuu.message;

import com.google.common.collect.HashMultimap;
import com.google.common.collect.Multimap;
import dev.xdark.clientapi.event.network.PluginMessage;
import gg.cristalix.enginex.Enginex;
import gg.cristalix.enginex.timer.task.ScheduledTask;
import gg.cristalix.enginex.transfer.ModTransfer;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import lombok.Setter;
import lombok.SneakyThrows;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.function.Consumer;

@SuppressWarnings({"rawtypes", "unchecked"})
public class MessageService {

    private static final MessageService INSTANCE = new MessageService();
    private final Multimap<String, PayloadListener> listenerMap = HashMultimap.create();
    @Setter
    private String batchChannel = "mtsw:batch";

    private MessageService() {
        Enginex.registerEvent(PluginMessage.class, event -> {
            String channel = event.getChannel();
            ByteBuf buffer = event.getData().copy();
            if (batchChannel.equals(channel)) {
                invokeBatch(buffer);
                return;
            }

            invokeListeners(channel, buffer);
        });
    }

    public static MessageService get() {
        return INSTANCE;
    }

    @SneakyThrows
    private byte[] serialize(Object value) {
        if (value == null) return new byte[0];
        String json = JsonUtils.GSON.toJson(value);
        return json.getBytes(StandardCharsets.UTF_8);
    }

    @SneakyThrows
    private String parseMessage(ByteBuf buffer) {
        int length = buffer.readableBytes();
        byte[] bytes = new byte[length];
        buffer.readBytes(bytes);
        return new String(bytes, StandardCharsets.UTF_8);
    }

    private String readString(ByteBuf buffer) {
        int length = buffer.readInt();
        byte[] bytes = new byte[length];
        buffer.readBytes(bytes);
        return new String(bytes, StandardCharsets.UTF_8);
    }

    private void invokeBatch(ByteBuf buffer) {
        int messages = buffer.readInt();
        for (int i = 0; i < messages; i++) {
            String channel = readString(buffer);
            int payloadLength = buffer.readInt();
            ByteBuf payloadBuffer = buffer.readBytes(payloadLength);
            invokeListeners(channel, payloadBuffer);
        }
    }

    private void invokeListener(PayloadListener listener, ByteBuf buffer) {
        Class<?> type = listener.getPayloadType();

        if (type == ModTransfer.class) {
            try {
                ByteBuf copyData = buffer.retainedSlice();
                ModTransfer modTransfer = new ModTransfer(copyData);
                listener.onReceived(modTransfer);
            } catch (Exception e) {
                LoggerUtils.error("Error while invoking listener %s", listener.getClass(), e);
            }
        } else {
            String content = parseMessage(buffer);
            LoggerUtils.debug("Invoking listener '%s' with content '%s'", listener.getClass(), content);

            try {
                listener.onReceived(JsonUtils.GSON.fromJson(content, type));
            } catch (Exception e) {
                LoggerUtils.error("Error while invoking listener %s", listener.getClass(), e);
            }
        }
    }

    public void invokeListeners(String channel, ByteBuf buffer) {
        List<PayloadListener> listeners = new ArrayList<>(listenerMap.get(channel));
        if (!listeners.isEmpty()) {
            for (PayloadListener listener : listeners) {
                invokeListener(listener, buffer.copy());
            }
        }
    }

    public static <T> void registerListener(Class<T> payloadType,
                                            String channel,
                                            Consumer<T> consumer) {
        PayloadListener<T> listener = new PayloadListener<T>() {

            @Override
            public Class<T> getPayloadType() {
                return payloadType;
            }

            @Override
            public String getChannel() {
                return channel;
            }

            @Override
            public void onReceived(T payload) {
                consumer.accept(payload);
            }

        };
        get().registerListener(listener);
    }

    public void registerListener(PayloadListener<?> listener) {
        listenerMap.put(listener.getChannel(), listener);
    }

    public void unregisterListener(PayloadListener<?> listener) {
        listenerMap.remove(listener.getChannel(), listener);
    }

    public void sendJson(String channel, Object value) {
        LoggerUtils.debug("Sending to server (channel '%s') data '%s'",
                channel, JsonUtils.GSON.toJson(value));

        byte[] bytes = serialize(value);
        ByteBuf buffer = Unpooled.buffer(bytes.length);
        buffer.writeBytes(bytes);
        Enginex.getClientConnection().sendPayload(channel, buffer);
    }

    public <T> CompletableFuture<T> sendAndAwait(String channel,
                                                 Object value,
                                                 String responseChannel,
                                                 Class<T> responseType) {
        return sendAndAwait(
                channel,
                value,
                responseChannel,
                responseType,
                5,
                TimeUnit.SECONDS
        );
    }

    public <T> CompletableFuture<T> sendAndAwait(String channel,
                                                 Object value,
                                                 String responseChannel,
                                                 Class<T> responseType,
                                                 long time,
                                                 TimeUnit unit) {
        CompletableFuture<T> future = new CompletableFuture<>();

        PayloadListener<T> listener = new PayloadListener<T>() {

            @Override
            public Class<T> getPayloadType() {
                return responseType;
            }

            @Override
            public String getChannel() {
                return responseChannel;
            }

            @Override
            public void onReceived(T payload) {
                LoggerUtils.debug("Received response for channel '%s'", responseChannel);
                future.complete(payload);
            }

        };

        ScheduledTask timeoutTask = Enginex.getTimerManager().after(unit.toSeconds(time), task -> {
            future.completeExceptionally(new TimeoutException("Timed out waiting for response on channel: " + responseChannel));
        });
        future.whenComplete((response, throwable) -> {
            unregisterListener(listener);
            timeoutTask.cancel();

            if (throwable != null) {
                LoggerUtils.error("Error during invoking response for channel '%s'", responseChannel, throwable);
            }
        });

        registerListener(listener);
        sendJson(channel, value);
        LoggerUtils.debug("Awaiting response for channel '%s'", responseChannel);

        return future;
    }

    public void sendToMod(String channel, Object value) {
        byte[] bytes = serialize(value);
        ByteBuf buffer = Unpooled.buffer(bytes.length);
        buffer.writeBytes(bytes);
        Enginex.getClientConnection().sendPayload(channel, buffer);
    }

    public void sendToMod(String channel, ByteBuf buffer) {
        LoggerUtils.debug("Sending to mod (channel '%s') data '%s'", channel, buffer.toString());

        PluginMessage.BUS.fire(new PluginMessage() {
            public String getChannel() {
                return channel;
            }

            public ByteBuf getData() {
                return buffer;
            }
        });
    }

}
