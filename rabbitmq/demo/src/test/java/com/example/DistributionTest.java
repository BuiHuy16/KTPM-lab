package com.example;

import com.example.config.RabbitMQConfig;
import com.example.model.RegistrationEvent;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.rabbitmq.client.Channel;
import com.rabbitmq.client.Connection;
import com.rabbitmq.client.GetResponse;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import static org.junit.jupiter.api.Assertions.*;

class DistributionTest {
    @Test
    void simulatedDistribution() {
        String[] subscribers = {"EMAIL", "TUITION", "TIMETABLE"};
        String[] eventIds = {"fake-1", "fake-2", "fake-3", "fake-4", "fake-5", "fake-6"};
        Map<String, Set<String>> separate = new HashMap<>();
        Map<String, Set<String>> shared = new HashMap<>();
        for (String subscriber : subscribers) {
            separate.put(subscriber, new HashSet<>());
            shared.put(subscriber, new HashSet<>());
        }
        for (int i = 0; i < eventIds.length; i++) {
            for (String subscriber : subscribers) {
                separate.get(subscriber).add(eventIds[i]);
                System.out.println("[SIM separate] eventId=" + eventIds[i] + " queue=registration." + subscriber.toLowerCase() + " subscriber=" + subscriber);
            }
            String receiver = subscribers[i % subscribers.length];
            shared.get(receiver).add(eventIds[i]);
            System.out.println("[SIM shared] eventId=" + eventIds[i] + " queue=" + RabbitMQConfig.SHARED_QUEUE + " subscriber=" + receiver);
        }
        for (String subscriber : subscribers) assertEquals(eventIds.length, separate.get(subscriber).size());
        assertEquals(eventIds.length, shared.values().stream().mapToInt(Set::size).sum());
    }

    @Test
    @EnabledIfEnvironmentVariable(named = "RUN_RABBITMQ_IT", matches = "true")
    void realSharedQueueDeliversEachEventOnce() throws Exception {
        ObjectMapper json = new ObjectMapper();
        try (Connection connection = RabbitMQConfig.connect(); Channel setup = connection.createChannel();
             Channel email = connection.createChannel(); Channel tuition = connection.createChannel();
             Channel timetable = connection.createChannel()) {
            String queue = setup.queueDeclare("", false, true, true, null).getQueue();
            setup.exchangeDeclare(RabbitMQConfig.SHARED_EXCHANGE, "fanout", true);
            setup.queueBind(queue, RabbitMQConfig.SHARED_EXCHANGE, "");
            Set<String> sent = new HashSet<>();
            for (int i = 0; i < 6; i++) {
                RegistrationEvent event = new RegistrationEvent(UUID.randomUUID().toString(), "SV" + i, "COURSE" + i, 3);
                sent.add(event.eventId());
                setup.basicPublish(RabbitMQConfig.SHARED_EXCHANGE, "", null, json.writeValueAsBytes(event));
            }
            Channel[] consumers = {email, tuition, timetable};
            String[] names = {"EMAIL", "TUITION", "TIMETABLE"};
            Set<String> received = new HashSet<>();
            for (int round = 0; round < 30 && received.size() < sent.size(); round++) {
                for (int i = 0; i < consumers.length; i++) {
                    GetResponse message = consumers[i].basicGet(queue, false);
                    if (message == null) continue;
                    RegistrationEvent event = json.readValue(message.getBody(), RegistrationEvent.class);
                    assertTrue(received.add(event.eventId()), "duplicate eventId in shared queue");
                    consumers[i].basicAck(message.getEnvelope().getDeliveryTag(), false);
                    System.out.println("[AMQP shared] eventId=" + event.eventId() + " queue=" + queue + " subscriber=" + names[i]);
                }
                if (received.size() < sent.size()) Thread.sleep(100);
            }
            assertEquals(sent, received);
        }
    }
}
