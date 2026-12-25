package com.subos.lottery.config;

import java.nio.charset.StandardCharsets;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.redis.connection.Message;
import org.springframework.data.redis.connection.MessageListener;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Component;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.subos.lottery.common.realtime.RealtimeMessage;

@Component
public class RealtimeMessageListener implements MessageListener {

    private static final Logger log = LoggerFactory.getLogger(RealtimeMessageListener.class);

    private final ObjectMapper objectMapper;
    private final SimpMessagingTemplate messagingTemplate;

    public RealtimeMessageListener(ObjectMapper objectMapper, SimpMessagingTemplate messagingTemplate) {
        this.objectMapper = objectMapper;
        this.messagingTemplate = messagingTemplate;
    }

    @Override
    public void onMessage(Message message, byte[] pattern) {
        String body = new String(message.getBody(), StandardCharsets.UTF_8);
        try {
            RealtimeMessage realtimeMessage = objectMapper.readValue(body, RealtimeMessage.class);
            messagingTemplate.convertAndSend(realtimeMessage.destination(), realtimeMessage.payload());
        } catch (Exception exception) {
            log.error("Failed to broadcast realtime message: {}", body, exception);
        }
    }
}
