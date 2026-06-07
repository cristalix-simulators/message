package dev.matswuuu.message.queue;

import java.util.Set;

public class QueueInfo {

    private final String namespace;
    private final Set<String> mods;
    private final Action action;

    public QueueInfo(String namespace, Set<String> mods, Action action) {
        this.namespace = namespace;
        this.mods = mods;
        this.action = action;
    }

    public MessageQueue createQueue() {
        return new MessageQueue(namespace, mods, action);
    }

    public enum Action {
        PASS,
        WAIT
    }

}
