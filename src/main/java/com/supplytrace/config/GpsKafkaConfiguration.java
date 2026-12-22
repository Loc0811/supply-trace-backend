package com.supplytrace.config;

import org.springframework.boot.kafka.autoconfigure.ConcurrentKafkaListenerContainerFactoryConfigurer;
import org.springframework.context.annotation.*;
import org.springframework.kafka.config.ConcurrentKafkaListenerContainerFactory;
import org.springframework.kafka.core.ConsumerFactory;
import org.springframework.kafka.listener.*;
import org.springframework.util.backoff.FixedBackOff;

@Configuration
public class GpsKafkaConfiguration {
  @Bean
  ConcurrentKafkaListenerContainerFactory<Object, Object> gpsKafkaListenerContainerFactory(
      ConcurrentKafkaListenerContainerFactoryConfigurer configurer,
      ConsumerFactory<Object, Object> consumerFactory) {
    var factory = new ConcurrentKafkaListenerContainerFactory<Object, Object>();
    configurer.configure(factory, consumerFactory);
    factory.getContainerProperties().setAckMode(ContainerProperties.AckMode.MANUAL_IMMEDIATE);
    factory.setCommonErrorHandler(
        new DefaultErrorHandler(
            (record, ex) -> {
              throw new IllegalStateException(
                  "GPS processing is not durably complete; retain for redelivery.");
            },
            new FixedBackOff(2000L, 2L)));
    return factory;
  }
}
