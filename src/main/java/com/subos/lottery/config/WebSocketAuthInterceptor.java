package com.subos.lottery.config;

import org.springframework.messaging.Message;
import org.springframework.messaging.MessageChannel;
import org.springframework.messaging.MessagingException;
import org.springframework.messaging.simp.stomp.StompCommand;
import org.springframework.messaging.simp.stomp.StompHeaderAccessor;
import org.springframework.messaging.support.ChannelInterceptor;
import org.springframework.messaging.support.MessageHeaderAccessor;
import org.springframework.stereotype.Component;

import com.subos.lottery.auth.service.AuthTokenService;
import com.subos.lottery.common.security.ApiPrincipal;

@Component
public class WebSocketAuthInterceptor implements ChannelInterceptor {

    private final AuthTokenService authTokenService;
    private final AppProperties appProperties;

    public WebSocketAuthInterceptor(AuthTokenService authTokenService, AppProperties appProperties) {
        this.authTokenService = authTokenService;
        this.appProperties = appProperties;
    }

    @Override
    public Message<?> preSend(Message<?> message, MessageChannel channel) {
        StompHeaderAccessor accessor = MessageHeaderAccessor.getAccessor(message, StompHeaderAccessor.class);
        if (accessor == null || !StompCommand.CONNECT.equals(accessor.getCommand())) {
            return message;
        }

        String apiKey = accessor.getFirstNativeHeader(appProperties.security().apiKeyHeader());
        AuthTokenService.ResolvedToken token = authTokenService.resolve(apiKey)
                .orElseThrow(() -> new MessagingException("A valid API key is required to open the WebSocket."));

        accessor.setUser(new ApiPrincipal(token.projectId(), token.id()));
        return message;
    }
}
