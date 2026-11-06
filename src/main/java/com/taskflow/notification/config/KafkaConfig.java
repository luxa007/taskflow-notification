package com.taskflow.notification.config;

import com.taskflow.notification.consumer.TaskEventConsumer;
import org.apache.kafka.clients.admin.NewTopic;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.config.TopicBuilder;
import org.springframework.kafka.listener.DefaultErrorHandler;
import org.springframework.util.backoff.FixedBackOff;

@Configuration
public class KafkaConfig {

    /** One partition for the MVP, as in docs/events.md. Created at startup if it does not exist yet. */
    @Bean
    public NewTopic taskEventsTopic() {
        return TopicBuilder.name(TaskEventConsumer.TOPIC).partitions(1).replicas(1).build();
    }

    /**
     * A message that fails (for example the database is down) is retried every 2 seconds, 10 times.
     * After that it is logged and skipped. A dead-letter topic is the next step if this ever matters.
     */
    @Bean
    public DefaultErrorHandler kafkaErrorHandler() {
        return new DefaultErrorHandler(new FixedBackOff(2000L, 10L));
    }
}
