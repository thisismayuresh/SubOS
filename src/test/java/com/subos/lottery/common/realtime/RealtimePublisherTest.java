package com.subos.lottery.common.realtime;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

import java.math.BigDecimal;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.data.redis.RedisConnectionFailureException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.messaging.simp.SimpMessagingTemplate;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.subos.lottery.config.AppProperties;

class RealtimePublisherTest {

    @Test
    void fallsBackToLocalBroadcastWhenRedisPublishFails() {
        StringRedisTemplate unavailableRedis = new StringRedisTemplate() {
            @Override
            public Long convertAndSend(String channel, Object message) {
                throw new RedisConnectionFailureException("Redis is down");
            }
        };
        SimpMessagingTemplate messagingTemplate = mock(SimpMessagingTemplate.class);
        AppProperties properties = new AppProperties(
                null,
                null,
                null,
                new AppProperties.Betting(
                        BigDecimal.ONE,
                        BigDecimal.TEN,
                        BigDecimal.valueOf(100),
                        5,
                        new BigDecimal("1.01"),
                        new BigDecimal("1000"),
                        200,
                        "test-betting-channel"
                ),
                null,
                null
        );
        RealtimePublisher publisher = new RealtimePublisher(
                unavailableRedis,
                messagingTemplate,
                new ObjectMapper(),
                properties
        );

        publisher.publish("/topic/betting/events", Map.of("eventId", "event-1"));

        ArgumentCaptor<Object> payloadCaptor = ArgumentCaptor.forClass(Object.class);
        verify(messagingTemplate).convertAndSend(eq("/topic/betting/events"), payloadCaptor.capture());
        JsonNode payload = (JsonNode) payloadCaptor.getValue();
        assertEquals("event-1", payload.get("eventId").asText());
    }
}
