# Message

Small client mod + Bukkit plugin messaging library for Cristalix/DiamondPaper `1.12` custom payload channels.

The project publishes two artifacts:

- `dev.matswuuu.message:mod:1.0.0-SNAPSHOT` for the client mod side.
- `dev.matswuuu.message:plugin:1.0.0-SNAPSHOT` for the server plugin side.

Default payload format is JSON:

- Mod side uses Gson.
- Plugin side uses Jackson 3.
- `org.bukkit.inventory.ItemStack` is supported from plugin to mod through `ItemStackJsonSerializer` when you register it in the plugin `ObjectMapper`.

## Gradle Setup

Use the Cristalix repository and add the artifact that matches the side you are building.

```kotlin
repositories {
    mavenCentral()
    maven("https://repo.c7x.dev/repository/maven-public")
}
```

For a client mod:

```kotlin
dependencies {
    implementation("dev.matswuuu.message:mod:1.0.0-SNAPSHOT")
}
```

For a Bukkit plugin:

```kotlin
dependencies {
    implementation("dev.matswuuu.message:plugin:1.0.0-SNAPSHOT")
}
```

If the library is not provided by your runtime, package it with your mod/plugin artifact.

## Channels And Payloads

Use the same channel names and DTO classes on both sides. Keep DTOs compatible with Java 8 if the client mod also uses them.

```java
public class ProfileRequest {
    public String playerName;

    public ProfileRequest() {
    }

    public ProfileRequest(String playerName) {
        this.playerName = playerName;
    }
}

public class ProfileResponse {
    public String displayName;
    public int level;

    public ProfileResponse() {
    }

    public ProfileResponse(String displayName, int level) {
        this.displayName = displayName;
        this.level = level;
    }
}
```

Recommended channel style:

```java
public final class Channels {
    public static final String PROFILE_REQUEST = "example:profile_request";
    public static final String PROFILE_RESPONSE = "example:profile_response";

    private Channels() {
    }
}
```

## Mod Usage

Access the singleton service with `MessageService.get()`.

### Send JSON To Plugin

```java
MessageService.get().sendJson(
        Channels.PROFILE_REQUEST,
        new ProfileRequest("matswuuu")
);
```

### Listen For Plugin Messages

```java
MessageService.registerListener(
        ProfileResponse.class,
        Channels.PROFILE_RESPONSE,
        response -> {
            System.out.println("Display name: " + response.displayName);
            System.out.println("Level: " + response.level);
        }
);
```

### Send And Await Response

`sendAndAwait` sends one request and completes when a payload arrives on the response channel. The default timeout is `5` seconds.

```java
MessageService.get()
        .sendAndAwait(
                Channels.PROFILE_REQUEST,
                new ProfileRequest("matswuuu"),
                Channels.PROFILE_RESPONSE,
                ProfileResponse.class
        )
        .thenAccept(response -> System.out.println(response.displayName))
        .exceptionally(throwable -> {
            throwable.printStackTrace();
            return null;
        });
```

You can pass a custom timeout:

```java
MessageService.get().sendAndAwait(
        Channels.PROFILE_REQUEST,
        new ProfileRequest("matswuuu"),
        Channels.PROFILE_RESPONSE,
        ProfileResponse.class,
        10,
        TimeUnit.SECONDS
);
```

### Receive `ItemStack` From Plugin

The mod side already registers a Gson deserializer for `dev.xdark.clientapi.item.ItemStack`. If the plugin sends a Bukkit `ItemStack` through JSON using `ItemStackJsonSerializer`, the mod can receive it as a client API `ItemStack` field.

```java
public class RewardPayload {
    public dev.xdark.clientapi.item.ItemStack item;

    public RewardPayload() {
    }
}

MessageService.registerListener(
        RewardPayload.class,
        "example:reward",
        reward -> {
            dev.xdark.clientapi.item.ItemStack item = reward.item;
        }
);
```

### Raw Mod Events

If you need to pass an already prepared buffer inside the mod, use `sendToMod`:

```java
ByteBuf buffer = Unpooled.buffer();
// write data into buffer
MessageService.get().sendToMod("example:internal", buffer);
```

## Plugin Usage

Create one `MessageServiceImpl` during plugin startup and reuse it. The constructor requires:

- Your Bukkit `Plugin` instance.
- Available `MessageSerializer` instances.
- Available `MessageDeserializer` instances.
- Initial `PayloadListener` instances.

### Basic Service Setup

```java
public final class ExamplePlugin extends JavaPlugin {
    private MessageService messageService;

    @Override
    public void onEnable() {
        ObjectMapper objectMapper = createObjectMapper();

        Set<MessageSerializer> serializers = new HashSet<>();
        serializers.add(new JsonMessageSerializer(objectMapper));

        Set<MessageDeserializer> deserializers = new HashSet<>();
        deserializers.add(new JsonMessageDeserializer(objectMapper));

        messageService = new MessageServiceImpl(
                this,
                serializers,
                deserializers,
                Collections.emptySet()
        );

        registerMessages();
    }

    private ObjectMapper createObjectMapper() {
        return new ObjectMapper();
    }

    private void registerMessages() {
        messageService.registerListener(
                Channels.PROFILE_REQUEST,
                ProfileRequest.class,
                (player, request) -> {
                    ProfileResponse response = new ProfileResponse(player.getName(), 42);
                    messageService.send(player, Channels.PROFILE_RESPONSE, response);
                }
        );
    }
}
```

`registerListener` automatically registers the incoming Bukkit plugin channel for that listener.

### Send Message To One Player

```java
messageService.send(
        player,
        Channels.PROFILE_RESPONSE,
        new ProfileResponse(player.getName(), 42)
);
```

### Send Message To Multiple Players

```java
messageService.send(
        Bukkit.getOnlinePlayers(),
        "example:broadcast",
        new BroadcastPayload("Server restart in 5 minutes")
);
```

### Listen With A Dedicated Listener Class

```java
public final class ProfileRequestListener implements PayloadListener<ProfileRequest> {
    private final MessageService messageService;

    public ProfileRequestListener(MessageService messageService) {
        this.messageService = messageService;
    }

    @Override
    public String getChannel() {
        return Channels.PROFILE_REQUEST;
    }

    @Override
    public void onMessage(Player player, ProfileRequest payload) {
        messageService.send(
                player,
                Channels.PROFILE_RESPONSE,
                new ProfileResponse(player.getName(), 42)
        );
    }
}
```

Register it:

```java
messageService.registerListener(new ProfileRequestListener(messageService));
```

For anonymous or lambda listeners, prefer the overload that accepts `channel`, `payloadType`, and `BiConsumer`. The generic `PayloadListener#getPayloadType()` default method only works when it can read the concrete generic type from the listener class.

### Batch Several Messages

`batch` collects messages for one player and sends them through the batch channel. The mod side unpacks `mtsw:batch` automatically.

```java
messageService.batch(player, () -> {
    messageService.send(player, "example:first", new FirstPayload());
    messageService.send(player, "example:second", new SecondPayload());
    messageService.send(player, "example:third", new ThirdPayload());
});
```

If only one message is sent inside the batch, it is sent as a normal single payload. Large batches are split to stay under the custom payload size limit.

If you change the batch channel on one side, change it on both sides:

```java
messageService.setBatchChannel("example:batch");
MessageService.get().setBatchChannel("example:batch");
```

### Send `ItemStack` To Mod

Register `ItemStackJsonSerializer` in the plugin Jackson `ObjectMapper` before creating `JsonMessageSerializer`.

```java
private ObjectMapper createObjectMapper() {
    SimpleModule module = new SimpleModule();
    module.addSerializer(ItemStack.class, new ItemStackJsonSerializer());

    ObjectMapper objectMapper = new ObjectMapper();
    objectMapper.registerModule(module);
    return objectMapper;
}
```

Imports:

```java
import dev.matswuuu.message.serializer.json.ItemStackJsonSerializer;
import org.bukkit.inventory.ItemStack;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.module.SimpleModule;
```

Payload example:

```java
public class RewardPayload {
    public ItemStack item;

    public RewardPayload() {
    }

    public RewardPayload(ItemStack item) {
        this.item = item;
    }
}
```

Send it:

```java
ItemStack reward = new ItemStack(Material.DIAMOND);
messageService.send(player, "example:reward", new RewardPayload(reward));
```

The serializer writes the Bukkit item as Minecraft `PacketDataSerializer` bytes encoded as a JSON binary value. The mod `JsonUtils` decodes that value into `dev.xdark.clientapi.item.ItemStack`.

## Deferred Messages Until Mod Load

`DeferredMessageHandler` can delay outgoing plugin messages until the client reports that required mods are loaded.

Create and register the handler:

```java
DeferredMessageHandler deferredMessages = new DeferredMessageHandler(
        this,
        "example:mod_loaded"
);

deferredMessages.addQueueInfo(new QueueInfo(
        "example:",
        Collections.singleton("example-mod"),
        QueueInfo.Action.WAIT
));

Bukkit.getPluginManager().registerEvents(deferredMessages, this);
```

Behavior:

- `namespace` matches outgoing channels with `channel.startsWith(namespace)`.
- `mods` is the set of mod names that must be reported as loaded.
- `WAIT` queues matching packets until all required mods are loaded.
- `PASS` does not queue matching packets; with the current implementation those packets are not forwarded while the required mods are still unloaded.
- Queues are created on player join and removed on quit.
- If too many packets are queued for one player, the player is kicked.

When a mod reports loaded on the configured load channel, the handler calls `ModLoadedEvent` and flushes queued packets for that player.

## Custom Serializers

Plugin side serializers implement `MessageSerializer`:

```java
public final class RawBufferSerializer implements MessageSerializer {
    @Override
    public boolean canSerialize(Object object) {
        return object instanceof ByteBuf;
    }

    @Override
    public ByteBuf serialize(Object object) {
        return ((ByteBuf) object).copy();
    }
}
```

Plugin side deserializers implement `MessageDeserializer`:

```java
public final class RawBufferDeserializer implements MessageDeserializer {
    @Override
    public boolean canDeserialize(Class<?> type) {
        return type == ByteBuf.class;
    }

    @Override
    public <T> T deserialize(ByteBuf buffer, Class<T> type) {
        return type.cast(buffer.copy());
    }
}
```

Register them in the sets passed to `MessageServiceImpl`. To force a specific serializer or deserializer for one call/listener:

```java
messageService.send(player, "example:raw", buffer, RawBufferSerializer.class);
```

```java
public final class RawListener implements PayloadListener<ByteBuf> {
    @Override
    public Class<ByteBuf> getPayloadType() {
        return ByteBuf.class;
    }

    @Override
    public Class<? extends MessageDeserializer> getDeserializerClass() {
        return RawBufferDeserializer.class;
    }

    @Override
    public String getChannel() {
        return "example:raw";
    }

    @Override
    public void onMessage(Player player, ByteBuf payload) {
        // handle payload
    }
}
```

By default `MessageServiceImpl` uses `JsonMessageSerializer` and `JsonMessageDeserializer`. You can change defaults after construction:

```java
messageService.setDefaultSerializer(JsonMessageSerializer.class);
messageService.setDefaultDeserializer(JsonMessageDeserializer.class);
```

## Practical Notes

- Keep channel constants shared between mod and plugin.
- Keep shared DTOs simple: public no-args constructor plus public fields works with both Gson and Jackson.
- The mod artifact targets Java 8; shared DTOs used by the mod should not require newer Java features.
- Register mod listeners before expecting plugin responses.
- Plugin incoming channels are registered when you call `messageService.registerListener`.
- The default batch channel is `mtsw:batch` on both sides.
- `ItemStackJsonSerializer` is only a plugin-side serializer for Bukkit `ItemStack`; the matching mod-side deserialization is already configured in `JsonUtils`.
