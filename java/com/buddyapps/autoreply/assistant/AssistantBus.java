package com.buddyapps.autoreply.assistant;

import java.util.ArrayList;
import java.util.List;

/**
 * Lightweight in-process event bus connecting AutoReplyService, the floating overlay,
 * MediaIntelligence and the dashboard. Listeners always run on the caller's thread;
 * UI/overlay listeners post to their own Handler where needed.
 */
public final class AssistantBus {
    public static final String EVENT_STATE = "state";
    public static final String EVENT_REACTION = "reaction";
    public static final String EVENT_LOG = "log";
    public static final String EVENT_OVERLAY = "overlay";
    public static final String EVENT_TRANSCRIPT = "transcript";

    public interface Listener {
        void onEvent(String type, String payload);
    }

    private static final List<Listener> LISTENERS = new ArrayList<Listener>();

    private AssistantBus() {
    }

    public static synchronized void register(Listener l) {
        if (l != null && !LISTENERS.contains(l)) LISTENERS.add(l);
    }

    public static synchronized void unregister(Listener l) {
        LISTENERS.remove(l);
    }

    public static void emit(String type, String payload) {
        List<Listener> snapshot;
        synchronized (AssistantBus.class) {
            snapshot = new ArrayList<Listener>(LISTENERS);
        }
        for (Listener l : snapshot) {
            try {
                l.onEvent(type, payload == null ? "" : payload);
            } catch (Throwable ignored) {
            }
        }
    }

    public static void state(String state) {
        emit(EVENT_STATE, state);
    }

    public static void reaction(String expression, String emoji, String detail) {
        try {
            org.json.JSONObject j = new org.json.JSONObject();
            j.put("expression", expression);
            j.put("emoji", emoji);
            j.put("detail", detail == null ? "" : detail);
            emit(EVENT_REACTION, j.toString());
        } catch (Throwable ignored) {
        }
    }

    public static void log(String line) {
        emit(EVENT_LOG, line);
    }
}
