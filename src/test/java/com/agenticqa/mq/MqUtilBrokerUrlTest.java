package com.agenticqa.mq;

import com.agenticqa.mq.MqUtil.BrokerUrl;
import org.testng.annotations.Test;

import static org.testng.Assert.assertEquals;
import static org.testng.Assert.assertNull;

public class MqUtilBrokerUrlTest {

    @Test
    public void takesTheLoginOutOfTheUrl() {
        BrokerUrl b = BrokerUrl.parse("https://svc-user:s3cret@dev-api.example.com:8443");
        assertEquals(b.url(), "https://dev-api.example.com:8443");
        assertEquals(b.username(), "svc-user");
        assertEquals(b.password(), "s3cret");
    }

    @Test
    public void keepsPathAndQueryAndAllowsSpecialCharactersInThePassword() {
        BrokerUrl b = BrokerUrl.parse("https://u:p@ss:w/rd+1@dev-api.example.com/broker?wireFormat.maxInactivityDuration=0");
        assertEquals(b.url(), "https://dev-api.example.com/broker?wireFormat.maxInactivityDuration=0");
        assertEquals(b.username(), "u");
        assertEquals(b.password(), "p@ss:w/rd+1");
    }

    @Test
    public void decodesPercentEscapes() {
        BrokerUrl b = BrokerUrl.parse("https://u%40corp:p%23w%25@host:8443");
        assertEquals(b.username(), "u@corp");
        assertEquals(b.password(), "p#w%");
        assertEquals(b.url(), "https://host:8443");
    }

    @Test
    public void leavesAUrlWithoutLoginUnchanged() {
        BrokerUrl b = BrokerUrl.parse("tcp://localhost:61616?jms.prefetchPolicy.all=1");
        assertEquals(b.url(), "tcp://localhost:61616?jms.prefetchPolicy.all=1");
        assertNull(b.username());
        assertNull(b.password());
    }

    @Test
    public void masksThePasswordInMessages() {
        BrokerUrl b = BrokerUrl.parse("https://u:s3cret@host");
        assertEquals(b.mask("login s3cret refused"), "login **** refused");
    }
}
