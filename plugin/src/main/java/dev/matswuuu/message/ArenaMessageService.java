package dev.matswuuu.message;

import dev.matswuuu.message.deserializer.MessageDeserializer;
import dev.matswuuu.message.deserializer.json.JsonMessageDeserializer;
import dev.matswuuu.message.serializer.MessageSerializer;
import dev.matswuuu.message.serializer.json.JsonMessageSerializer;
import org.bukkit.plugin.Plugin;
import ru.cristalix.core.event.EventContext;
import ru.cristalix.core.multiarena.Arena;
import ru.cristalix.core.multiarena.event.ArenaTerminateEvent;
import tools.jackson.databind.ObjectMapper;

import java.util.Collections;
import java.util.Set;

public class ArenaMessageService extends MessageServiceImpl {

    private final Arena arena;
    private final EventContext eventContext;

    public ArenaMessageService(Arena arena,
                               Plugin plugin,
                               Set<MessageSerializer> serializers,
                               Set<MessageDeserializer> deserializers,
                               Set<PayloadListener<?>> listeners) {
        super(plugin, serializers, deserializers, listeners);
        this.arena = arena;
        this.eventContext = new EventContext(plugin);
        eventContext.subscribe(ArenaTerminateEvent.class, event -> {
            if (event.getArena() == arena) {
                eventContext.unregisterAll();
                unregisterAllListeners();
            }
        });
    }

    public ArenaMessageService(Arena arena, Plugin plugin, ObjectMapper objectMapper) {
        this(
                arena,
                plugin,
                Set.of(new JsonMessageSerializer(objectMapper)),
                Set.of(new JsonMessageDeserializer(objectMapper)),
                Collections.emptySet()
        );
    }

}
