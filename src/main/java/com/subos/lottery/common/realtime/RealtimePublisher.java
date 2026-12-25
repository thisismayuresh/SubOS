package com.subos.lottery.common.realtime;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataAccessException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Component;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.subos.lottery.config.AppProperties;

@Component
public class RealtimePublisher {

    private static final Logger log = LoggerFactory.getLogger(RealtimePublisher.class);

    private final StringRedisTemplate redisTemplate;
    private final SimpMessagingTemplate messagingTemplate;
    private final ObjectMapper objectMapper;
    private final AppProperties appProperties;

    public RealtimePublisher(
            StringRedisTemplate redisTemplate,
            SimpMessagingTemplate messagingTemplate,
            ObjectMapper objectMapper,
            AppProperties appProperties
    ) {
        this.redisTemplate = redisTemplate;
        this.messagingTemplate = messagingTemplate;
        this.objectMapper = objectMapper;
        this.appProperties = appProperties;
    }

    public void publish(String destination, Object payload) {
        RealtimeMessage message = new RealtimeMessage(destination, objectMapper.valueToTree(payload));
        String serialized;
        try {
            serialized = objectMapper.writeValueAsString(message);
        } catch (JsonProcessingException exception) {
            log.error("Unable to serialize realtime message for destination {}", destination, exception);
            return;
        }

        try {
            redisTemplate.convertAndSend(appProperties.betting().redisChannel(), serialized);
        } catch (DataAccessException redisException) {
            log.warn(
                    "Redis unavailable while publishing realtime update for '{}'; broadcasting locally on this instance ({}).",
                    destination,
                    redisException.getMessage()
            );
            publishLocally(message);
        }
    }

    private void publishLocally(RealtimeMessage message) {
        try {
            messagingTemplate.convertAndSend(message.destination(), message.payload());
        } catch (RuntimeException exception) {
            log.error(
                    "Local realtime broadcast failed for '{}'. Clients should refetch from the REST API.",
                    message.destination(),
                    exception
            );
        }
    }
}
