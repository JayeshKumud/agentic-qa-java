package com.agenticqa.mq;

import com.agenticqa.config.Settings;
import org.apache.activemq.ActiveMQSslConnectionFactory;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import javax.jms.BytesMessage;
import javax.jms.Connection;
import javax.jms.JMSException;
import javax.jms.Message;
import javax.jms.MessageConsumer;
import javax.jms.MessageProducer;
import javax.jms.Queue;
import javax.jms.QueueBrowser;
import javax.jms.Session;
import javax.jms.TextMessage;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Enumeration;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Predicate;

/**
 * ActiveMQ helper: browse, read (consume) and send queue messages.
 *
 * <p><b>Browse</b> methods look at messages and leave them on the queue. <b>Read</b> methods consume them: a read
 * message is gone from the queue. Selectors are JMS message selectors, for example
 * {@code "JMSCorrelationID = 'abc'"} or {@code "orderId = '42'"} (a message property).
 *
 * <pre>{@code
 * try (MqUtil mq = MqUtil.fromSettings()) {
 *     List<MqMessage> all = mq.browseAll(mq.outQueue());          // look, keep on queue
 *     List<MqMessage> read = mq.readAll(mq.outQueue());           // consume everything
 *     String id = mq.send("IN.QUEUE", "{\"orderId\":42}", Map.of("orderId", "42"));
 *     MqMessage reply = mq.readOne(mq.outQueue(), "JMSCorrelationID = '" + id + "'", 10_000).orElseThrow();
 *     MqMessage match = mq.waitForMessage(mq.outQueue(), m -> m.contains("42"), 10_000).orElseThrow();
 * }
 * }</pre>
 *
 * One instance holds one connection; each call opens and closes its own session. Close the instance when done.
 */
public class MqUtil implements AutoCloseable {

    private static final Logger log = LoggerFactory.getLogger(MqUtil.class);
    private static final long POLL_MS = 500;

    private final Connection connection;
    private final String outQueue;
    private final long receiveTimeoutMs;

    /**
     * Connects to the broker.
     *
     * @param url      broker URL, e.g. tcp://host:61616 or https://host:8443
     * @param username user name
     * @param password password
     * @param outQueue default out queue name (may be null)
     */
    public MqUtil(String url, String username, String password, String outQueue) {
        this(url, username, password, outQueue, 2000);
    }

    /** Same as {@link #MqUtil(String, String, String, String)} with the wait per read in milliseconds. */
    public MqUtil(String url, String username, String password, String outQueue, long receiveTimeoutMs) {
        this(url, username, password, outQueue, receiveTimeoutMs, null, null);
    }

    /**
     * Connects to the broker; for ssl:// and https:// URLs the server certificate is checked against the trust store.
     *
     * <p>The URL may carry the login: {@code https://user:password@host:8443}. Then that user name and password are
     * used (instead of the username/password arguments), the broker is called without them in the URL, and only the
     * URL without them is logged. Percent-escapes in the user name and password are decoded ({@code %40} = {@code @}).
     *
     * @param url                broker URL: tcp://host:61616, ssl://host:61617, http://host:8080 or https://host:8443
     * @param trustStore         trust store file (.jks or .p12) holding the broker's certificate or its CA; null = the
     *                           JVM's default trust store
     * @param trustStorePassword trust store password (may be null)
     */
    public MqUtil(String url, String username, String password, String outQueue, long receiveTimeoutMs,
                  String trustStore, String trustStorePassword) {
        this.outQueue = outQueue;
        this.receiveTimeoutMs = receiveTimeoutMs;
        BrokerUrl broker = BrokerUrl.parse(url);
        String safeUrl = broker.url();
        try {
            ActiveMQSslConnectionFactory factory = new ActiveMQSslConnectionFactory(safeUrl);
            factory.setUserName(broker.username() != null ? broker.username() : username);
            factory.setPassword(broker.username() != null ? broker.password() : password);
            factory.setTrustAllPackages(true);
            if (trustStore != null && !trustStore.isBlank()) {
                factory.setTrustStore(trustStore);
                factory.setTrustStorePassword(trustStorePassword);
            }
            this.connection = factory.createConnection();
            this.connection.start();
            log.info("Connected to ActiveMQ {}", safeUrl);
        } catch (Exception e) {
            throw new IllegalStateException("Cannot connect to ActiveMQ " + safeUrl + ": "
                    + broker.mask(e.getMessage()), e);
        }
    }

    /**
     * A broker URL split into the URL without the login and the user name and password it carried (null if none).
     */
    record BrokerUrl(String url, String username, String password) {

        /** Splits {@code scheme://user:password@host...}; a URL without {@code user@} comes back unchanged. */
        static BrokerUrl parse(String url) {
            int start = url.indexOf("://");
            if (start < 0) {
                return new BrokerUrl(url, null, null);
            }
            start += 3;
            // the login ends at the last '@' before the query, so a password may hold '@', ':' or '/'
            int query = url.indexOf('?', start);
            int at = url.lastIndexOf('@', (query < 0 ? url.length() : query) - 1);
            if (at < start) {
                return new BrokerUrl(url, null, null);
            }
            String login = url.substring(start, at);
            int colon = login.indexOf(':');
            String user = decode(colon < 0 ? login : login.substring(0, colon));
            String pass = colon < 0 ? null : decode(login.substring(colon + 1));
            return new BrokerUrl(url.substring(0, start) + url.substring(at + 1), user, pass);
        }

        /** The text with the password (raw and decoded) replaced by ****, for error messages. */
        String mask(String text) {
            if (text == null || password == null || password.isEmpty()) {
                return text;
            }
            return text.replace(password, "****");
        }

        private static String decode(String s) {
            // URLDecoder turns '+' into a space; a '+' in a URL login is a plain '+'
            return java.net.URLDecoder.decode(s.replace("+", "%2B"), StandardCharsets.UTF_8);
        }
    }

    /**
     * Connects with mq.url, mq.username, mq.password, mq.outQueue, mq.receiveTimeoutMs, mq.trustStore and
     * mq.trustStorePassword from the settings.
     */
    public static MqUtil fromSettings() {
        return new MqUtil(Settings.require("mq.url"), Settings.get("mq.username"), Settings.get("mq.password"),
                Settings.get("mq.outQueue"), Settings.getInt("mq.receiveTimeoutMs", 2000),
                Settings.get("mq.trustStore"), Settings.get("mq.trustStorePassword"));
    }

    /** The default out queue (mq.outQueue). */
    public String outQueue() {
        if (outQueue == null || outQueue.isBlank()) {
            throw new IllegalStateException("No out queue name given (mq.outQueue)");
        }
        return outQueue;
    }

    // ------------------------------------------------------------------ browse (messages stay on the queue)

    /** All messages now on the queue, oldest first; nothing is removed. */
    public List<MqMessage> browseAll(String queue) {
        return browse(queue, null);
    }

    /** Messages on the queue that match the JMS selector; nothing is removed. */
    public List<MqMessage> browse(String queue, String selector) {
        try (Session session = connection.createSession(false, Session.AUTO_ACKNOWLEDGE)) {
            Queue q = session.createQueue(queue);
            List<MqMessage> messages = new ArrayList<>();
            try (QueueBrowser browser = selector == null ? session.createBrowser(q) : session.createBrowser(q, selector)) {
                Enumeration<?> e = browser.getEnumeration();
                while (e.hasMoreElements()) {
                    messages.add(toMqMessage((Message) e.nextElement()));
                }
            }
            log.info("Browsed {} message(s) on {}{}", messages.size(), queue, selector == null ? "" : " [" + selector + "]");
            return messages;
        } catch (JMSException e) {
            throw new IllegalStateException("Cannot browse " + queue + ": " + e.getMessage(), e);
        }
    }

    /** Number of messages now on the queue. */
    public int count(String queue) {
        return browseAll(queue).size();
    }

    /**
     * Browses the queue until a message matches, without removing it.
     *
     * @return the first matching message, or empty after the timeout
     */
    public Optional<MqMessage> waitForMessage(String queue, Predicate<MqMessage> match, long timeoutMs) {
        long end = System.currentTimeMillis() + timeoutMs;
        do {
            Optional<MqMessage> found = browseAll(queue).stream().filter(match).findFirst();
            if (found.isPresent()) {
                return found;
            }
            sleep(POLL_MS);
        } while (System.currentTimeMillis() < end);
        log.warn("No matching message on {} within {} ms", queue, timeoutMs);
        return Optional.empty();
    }

    // ------------------------------------------------------------------ read (consumer: messages are removed)

    /** Reads (removes) every message on the queue until none arrives within the receive timeout. */
    public List<MqMessage> readAll(String queue) {
        return read(queue, null, Integer.MAX_VALUE);
    }

    /** Reads (removes) every message that matches the JMS selector; other messages stay on the queue. */
    public List<MqMessage> readAll(String queue, String selector) {
        return read(queue, selector, Integer.MAX_VALUE);
    }

    /**
     * Reads (removes) one message that matches the JMS selector (null = any message).
     *
     * @return the message, or empty if none arrived within the timeout
     */
    public Optional<MqMessage> readOne(String queue, String selector, long timeoutMs) {
        try (Session session = connection.createSession(false, Session.AUTO_ACKNOWLEDGE);
             MessageConsumer consumer = consumer(session, queue, selector)) {
            Message message = consumer.receive(timeoutMs);
            log.info("Read {} message from {}{}", message == null ? "no" : "1", queue, selector == null ? "" : " [" + selector + "]");
            return message == null ? Optional.empty() : Optional.of(toMqMessage(message));
        } catch (JMSException e) {
            throw new IllegalStateException("Cannot read from " + queue + ": " + e.getMessage(), e);
        }
    }

    /** Reads (removes) the message with the given correlation id. */
    public Optional<MqMessage> readByCorrelationId(String queue, String correlationId, long timeoutMs) {
        return readOne(queue, "JMSCorrelationID = '" + correlationId.replace("'", "''") + "'", timeoutMs);
    }

    /** Reads (removes) the message with the given message id. */
    public Optional<MqMessage> readByMessageId(String queue, String messageId, long timeoutMs) {
        return readOne(queue, "JMSMessageID = '" + messageId.replace("'", "''") + "'", timeoutMs);
    }

    /** Removes every message on the queue; returns how many were removed. */
    public int purge(String queue) {
        return readAll(queue).size();
    }

    private List<MqMessage> read(String queue, String selector, int max) {
        try (Session session = connection.createSession(false, Session.AUTO_ACKNOWLEDGE);
             MessageConsumer consumer = consumer(session, queue, selector)) {
            List<MqMessage> messages = new ArrayList<>();
            Message message;
            while (messages.size() < max && (message = consumer.receive(receiveTimeoutMs)) != null) {
                messages.add(toMqMessage(message));
            }
            log.info("Read {} message(s) from {}{}", messages.size(), queue, selector == null ? "" : " [" + selector + "]");
            return messages;
        } catch (JMSException e) {
            throw new IllegalStateException("Cannot read from " + queue + ": " + e.getMessage(), e);
        }
    }

    private static MessageConsumer consumer(Session session, String queue, String selector) throws JMSException {
        Queue q = session.createQueue(queue);
        return selector == null ? session.createConsumer(q) : session.createConsumer(q, selector);
    }

    // ------------------------------------------------------------------ send (producer)

    /** Sends a text message; returns its JMSMessageID. */
    public String send(String queue, String text) {
        return send(queue, text, Map.of(), null);
    }

    /** Sends a text message with string/number/boolean properties; returns its JMSMessageID. */
    public String send(String queue, String text, Map<String, ?> properties) {
        return send(queue, text, properties, null);
    }

    /**
     * Sends a text message.
     *
     * @param properties    message properties (usable in selectors)
     * @param correlationId JMSCorrelationID, or null
     * @return the JMSMessageID
     */
    public String send(String queue, String text, Map<String, ?> properties, String correlationId) {
        try (Session session = connection.createSession(false, Session.AUTO_ACKNOWLEDGE);
             MessageProducer producer = session.createProducer(session.createQueue(queue))) {
            TextMessage message = session.createTextMessage(text);
            if (correlationId != null) {
                message.setJMSCorrelationID(correlationId);
            }
            for (Map.Entry<String, ?> p : properties.entrySet()) {
                message.setObjectProperty(p.getKey(), p.getValue());
            }
            producer.send(message);
            log.info("Sent message {} to {}", message.getJMSMessageID(), queue);
            return message.getJMSMessageID();
        } catch (JMSException e) {
            throw new IllegalStateException("Cannot send to " + queue + ": " + e.getMessage(), e);
        }
    }

    // ------------------------------------------------------------------ helpers

    private static MqMessage toMqMessage(Message message) throws JMSException {
        String text = null;
        if (message instanceof TextMessage t) {
            text = t.getText();
        } else if (message instanceof BytesMessage b) {
            byte[] bytes = new byte[(int) b.getBodyLength()];
            b.readBytes(bytes);
            b.reset();
            text = new String(bytes, StandardCharsets.UTF_8);
        }
        Map<String, Object> properties = new LinkedHashMap<>();
        Enumeration<?> names = message.getPropertyNames();
        while (names.hasMoreElements()) {
            String name = (String) names.nextElement();
            properties.put(name, message.getObjectProperty(name));
        }
        return new MqMessage(message.getJMSMessageID(), message.getJMSCorrelationID(), message.getJMSType(),
                message.getJMSTimestamp(), text, Collections.unmodifiableMap(properties));
    }

    private static void sleep(long ms) {
        try {
            Thread.sleep(ms);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    @Override
    public void close() {
        try {
            connection.close();
        } catch (JMSException e) {
            log.warn("Closing the ActiveMQ connection failed: {}", e.getMessage());
        }
    }
}
