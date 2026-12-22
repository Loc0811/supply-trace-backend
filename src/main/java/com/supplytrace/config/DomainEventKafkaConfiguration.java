package com.supplytrace.config;

import org.springframework.boot.kafka.autoconfigure.ConcurrentKafkaListenerContainerFactoryConfigurer;
import org.springframework.context.annotation.*;
import org.springframework.kafka.config.ConcurrentKafkaListenerContainerFactory;
import org.springframework.kafka.core.ConsumerFactory;
import org.springframework.kafka.listener.*;
import org.springframework.util.backoff.FixedBackOff;

@Configuration
public class DomainEventKafkaConfiguration {
  @Bean
  ConcurrentKafkaListenerContainerFactory<Object, Object> domainEventKafkaListenerContainerFactory(
      ConcurrentKafkaListenerContainerFactoryConfigurer configurer,
      ConsumerFactory<Object, Object> consumerFactory) {
    var factory = new ConcurrentKafkaListenerContainerFactory<Object, Object>();
    configurer.configure(factory, consumerFactory);
    factory.getContainerProperties().setAckMode(ContainerProperties.AckMode.MANUAL_IMMEDIATE);
    factory.setCommonErrorHandler(
        new DefaultErrorHandler(
            (record, ex) -> {
              throw new IllegalStateException(
                  "Domain event has not completed durably; retain for redelivery.");
            },
            new FixedBackOff(2000L, 2L)));
    return factory;
  }
}
