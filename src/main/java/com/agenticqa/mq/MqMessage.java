package com.agenticqa.mq;

import java.util.Map;

/**
 * One queue message copied out of JMS (ids, type, timestamp, text body, properties), readable after the session closes.
 */
public record MqMessage(String messageId, String correlationId, String type, long timestamp, String text,
                        Map<String, Object> properties) {

    /** Value of a message property, or null. */
    public Object property(String name) {
        return properties.get(name);
    }

    /** Tells whether the body contains the given text. */
    public boolean contains(String part) {
        return text != null && text.contains(part);
    }
}
