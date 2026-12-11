package com.supplytrace.config;

import java.time.Duration;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import org.apache.kafka.clients.admin.AdminClient;
import org.apache.kafka.clients.admin.AdminClientConfig;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.health.contributor.Health;
import org.springframework.boot.health.contributor.HealthIndicator;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
@ConditionalOnProperty(name="app.kafka.health-enabled",havingValue="true")
public class KafkaHealthConfiguration {
    @Bean(destroyMethod="close") AdminClient platformKafkaAdminClient(@Value("${spring.kafka.bootstrap-servers}") String bootstrap) {
        return AdminClient.create(Map.of(AdminClientConfig.BOOTSTRAP_SERVERS_CONFIG,bootstrap,
            AdminClientConfig.REQUEST_TIMEOUT_MS_CONFIG,2000,AdminClientConfig.DEFAULT_API_TIMEOUT_MS_CONFIG,2000));
    }
    @Bean HealthIndicator kafkaHealthIndicator(AdminClient client) {
        return () -> {try{var nodes=client.describeCluster().nodes().get(2,TimeUnit.SECONDS);
            return nodes.isEmpty()?Health.down().build():Health.up().build();}
            catch(Exception ex){if(ex instanceof InterruptedException)Thread.currentThread().interrupt();return Health.down().build();}};
    }
}
