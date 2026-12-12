package com.example;

import com.example.config.RabbitMQConfig;
import com.example.model.RegistrationEvent;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.rabbitmq.client.AMQP;
import com.rabbitmq.client.Channel;
import com.rabbitmq.client.Connection;
import com.rabbitmq.client.GetResponse;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import java.io.IOException;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import static org.junit.jupiter.api.Assertions.*;

class ReliabilityTest {
    private static final ObjectMapper JSON = new ObjectMapper();

    @Test
    @EnabledIfEnvironmentVariable(named = "RUN_RABBITMQ_IT", matches = "true")
    void offlineTuitionBeforeLosesFiveAfterRetainsFive() throws Exception {
        String suffix = UUID.randomUUID().toString();
        String beforeExchange = "test.reliability.before." + suffix;
        String beforeQueue = "test.tuition.before." + suffix;
        String afterExchange = "test.reliability.after." + suffix;
        String afterQueue = "test.tuition.after." + suffix;
        try {
            // BEFORE: create an auto-delete queue with an active consumer, then stop it.
            try (Connection online = RabbitMQConfig.connect(); Channel channel = online.createChannel()) {
                RabbitMQConfig.declareQueue(channel, beforeQueue, beforeExchange, false, true, true);
                channel.basicConsume(beforeQueue, false, (tag, delivery) -> {}, tag -> {});
            }
            try (Connection publisher = RabbitMQConfig.connect(); Channel channel = publisher.createChannel()) {
                assertThrows(IOException.class, () -> {
                    Channel probe = publisher.createChannel();
                    probe.queueDeclarePassive(beforeQueue);
                });
                publishFive(channel, beforeExchange);
                RabbitMQConfig.declareQueue(channel, beforeQueue, beforeExchange, false, true, true);
                assertNull(channel.basicGet(beforeQueue, false));
                System.out.println("[BEFORE] offline=TUITION published=5 recovered=0 queue=" + beforeQueue);
            }

            // AFTER: the durable queue exists while no subscriber is connected.
            try (Connection setup = RabbitMQConfig.connect(); Channel channel = setup.createChannel()) {
                RabbitMQConfig.declareQueue(channel, afterQueue, afterExchange, true, false);
            }
            try (Connection publisher = RabbitMQConfig.connect(); Channel channel = publisher.createChannel()) {
                publishFive(channel, afterExchange);
            }
            Set<String> received = new HashSet<>();
            try (Connection subscriber = RabbitMQConfig.connect(); Channel channel = subscriber.createChannel()) {
                for (int i = 0; i < 5; i++) {
                    GetResponse message = channel.basicGet(afterQueue, false);
                    assertNotNull(message);
                    RegistrationEvent event = JSON.readValue(message.getBody(), RegistrationEvent.class);
                    assertTrue(received.add(event.eventId()));
                    assertEquals(2, message.getProps().getDeliveryMode());
                    channel.basicAck(message.getEnvelope().getDeliveryTag(), false);
                    System.out.println("[AFTER] ACK queue=" + afterQueue + " subscriber=TUITION eventId=" + event.eventId());
                }
                assertNull(channel.basicGet(afterQueue, false));
            }
            assertEquals(5, received.size());
        } finally {
            try (Connection cleanup = RabbitMQConfig.connect(); Channel channel = cleanup.createChannel()) {
                channel.queueDelete(beforeQueue);
                channel.queueDelete(afterQueue);
                channel.exchangeDelete(beforeExchange);
                channel.exchangeDelete(afterExchange);
            }
        }
    }

    private static void publishFive(Channel channel, String exchange) throws Exception {
        for (int i = 1; i <= 5; i++) {
            RegistrationEvent event = new RegistrationEvent(UUID.randomUUID().toString(), "SV_G3_" + i, "G3_COURSE", 3);
            AMQP.BasicProperties props = new AMQP.BasicProperties.Builder()
                    .contentType("application/json").deliveryMode(2).messageId(event.eventId()).build();
            channel.basicPublish(exchange, "", props, JSON.writeValueAsBytes(event));
        }
    }
}
