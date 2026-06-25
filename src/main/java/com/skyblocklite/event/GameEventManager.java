package com.skyblocklite.event;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

public final class GameEventManager {

    public interface GameEventListener {
        void onEvent(Object event);
    }

    private static final List<GameEventListener> listeners = new ArrayList<>();

    public static void register(GameEventListener listener) {
        listeners.add(listener);
    }

    public static void register(Consumer<Object> consumer) {
        listeners.add(consumer::accept);
    }

    public static void unregister(GameEventListener listener) {
        listeners.remove(listener);
    }

    public static void post(Object event) {
        for (GameEventListener l : listeners) {
            try {
                l.onEvent(event);
            } catch (Throwable ignored) {
            }
        }
    }
}