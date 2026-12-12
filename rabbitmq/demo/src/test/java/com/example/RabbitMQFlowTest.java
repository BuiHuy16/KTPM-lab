package com.example;

import com.example.config.RabbitMQConfig;
import com.example.model.RegistrationEvent;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.rabbitmq.client.Channel;
import com.rabbitmq.client.Connection;
import com.rabbitmq.client.GetResponse;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import java.util.UUID;
import static org.junit.jupiter.api.Assertions.*;

class RabbitMQFlowTest {
    @Test
    @EnabledIfEnvironmentVariable(named = "RUN_RABBITMQ_IT", matches = "true")
    void fanoutDeliversJsonToThreeQueuesWithManualAck() throws Exception {
        ObjectMapper json = new ObjectMapper();
        RegistrationEvent event = new RegistrationEvent(UUID.randomUUID().toString(), "SV_TEST", "INT_TEST", 3);
        try (Connection connection = RabbitMQConfig.connect(); Channel channel = connection.createChannel()) {
            RabbitMQConfig.declareExchange(channel);
            String[] queues = new String[3];
            for (int i = 0; i < queues.length; i++) {
                queues[i] = channel.queueDeclare("", false, true, true, null).getQueue();
                channel.queueBind(queues[i], RabbitMQConfig.EXCHANGE, "");
            }
            channel.basicPublish(RabbitMQConfig.EXCHANGE, "", null, json.writeValueAsBytes(event));
            for (String queue : queues) {
                GetResponse message = null;
                for (int attempt = 0; attempt < 20 && message == null; attempt++) {
                    message = channel.basicGet(queue, false);
                    if (message == null) Thread.sleep(100);
                }
                assertNotNull(message, "No event in " + queue);
                assertEquals(event, json.readValue(message.getBody(), RegistrationEvent.class));
                channel.basicAck(message.getEnvelope().getDeliveryTag(), false);
                System.out.println("[AMQP TEST] ACK queue=" + queue + " eventId=" + event.eventId());
            }
        }
    }
}
