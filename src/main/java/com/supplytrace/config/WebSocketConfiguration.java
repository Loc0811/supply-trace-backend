package com.supplytrace.config;

import com.supplytrace.modules.realtime.infrastructure.*;
import jakarta.annotation.*;
import java.util.*;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Configuration;
import org.springframework.messaging.*;
import org.springframework.messaging.simp.config.*;
import org.springframework.messaging.simp.stomp.*;
import org.springframework.messaging.support.MessageBuilder;
import org.springframework.scheduling.concurrent.ThreadPoolTaskScheduler;
import org.springframework.web.socket.*;
import org.springframework.web.socket.config.annotation.*;
import org.springframework.web.socket.handler.WebSocketHandlerDecorator;
import org.springframework.web.socket.messaging.StompSubProtocolErrorHandler;

@Configuration
@EnableWebSocketMessageBroker
@RequiredArgsConstructor
public class WebSocketConfiguration implements WebSocketMessageBrokerConfigurer {
  private final tools.jackson.databind.json.JsonMapper json;
  private final StompAuthChannelInterceptor inbound;
  private final StompOutboundChannelInterceptor outbound;
  private final WebSocketSessionRegistry registry;
  private final ThreadPoolTaskScheduler heartbeats = new ThreadPoolTaskScheduler();

  @Value("${app.websocket.allowed-origins}")
  private String[] origins;

  @PostConstruct
  void start() {
    heartbeats.setPoolSize(1);
    heartbeats.setThreadNamePrefix("stomp-heartbeat-");
    heartbeats.setDaemon(true);
    heartbeats.initialize();
  }

  @PreDestroy
  void stop() {
    heartbeats.shutdown();
  }

  @Override
  public void registerStompEndpoints(StompEndpointRegistry endpoints) {
    endpoints.addEndpoint("/ws").setAllowedOrigins(origins);
    endpoints
        .addEndpoint("/ws/sockjs")
        .setAllowedOrigins(origins)
        .withSockJS()
        .setSessionCookieNeeded(false);
    if (endpoints instanceof WebMvcStompEndpointRegistry mvc)
      mvc.setErrorHandler(
          new StompSubProtocolErrorHandler() {
            @Override
            public Message<byte[]> handleClientMessageProcessingError(
                Message<byte[]> message, Throwable error) {
              var h = StompHeaderAccessor.create(StompCommand.ERROR);
              h.setMessage("STOMP authentication or destination access was denied.");
              return MessageBuilder.createMessage(new byte[0], h.getMessageHeaders());
            }
          });
  }

  @Override
  public void configureMessageBroker(MessageBrokerRegistry broker) {
    broker
        .enableSimpleBroker("/topic", "/queue")
        .setHeartbeatValue(new long[] {10000, 10000})
        .setTaskScheduler(heartbeats);
    broker.setUserDestinationPrefix("/user");
    broker.setApplicationDestinationPrefixes("/app");
  }

  @Override
  public boolean configureMessageConverters(
      java.util.List<org.springframework.messaging.converter.MessageConverter> converters) {
    converters.add(new org.springframework.messaging.converter.JacksonJsonMessageConverter(json));
    return false;
  }

  @Override
  public void configureClientInboundChannel(ChannelRegistration registration) {
    registration.interceptors(inbound);
  }

  @Override
  public void configureClientOutboundChannel(ChannelRegistration registration) {
    registration.interceptors(outbound);
  }

  @Override
  public void configureWebSocketTransport(WebSocketTransportRegistration transport) {
    transport
        .setTimeToFirstMessage(10000)
        .setMessageSizeLimit(65536)
        .setSendBufferSizeLimit(524288)
        .setSendTimeLimit(10000)
        .addDecoratorFactory(
            handler ->
                new WebSocketHandlerDecorator(handler) {
                  @Override
                  public void afterConnectionEstablished(WebSocketSession session)
                      throws Exception {
                    registry.transport(session);
                    super.afterConnectionEstablished(session);
                  }

                  @Override
                  public void afterConnectionClosed(WebSocketSession session, CloseStatus status)
                      throws Exception {
                    registry.remove(session.getId());
                    super.afterConnectionClosed(session, status);
                  }
                });
  }
}
