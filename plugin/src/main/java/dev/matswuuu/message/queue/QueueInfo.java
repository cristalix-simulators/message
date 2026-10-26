package dev.matswuuu.message.queue;

import java.util.Set;

public record QueueInfo(String namespace,
                        Set<String> mods,
                        Action action) {

    public MessageQueue createQueue() {
        return new MessageQueue(namespace, mods, action);
    }

    public enum Action {
        PASS,
        WAIT
    }

}
