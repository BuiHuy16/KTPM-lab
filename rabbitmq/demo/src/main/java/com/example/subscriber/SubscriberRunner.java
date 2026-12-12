package com.example.subscriber;

import com.example.config.RabbitMQConfig;
import com.example.model.RegistrationEvent;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.rabbitmq.client.Channel;
import com.rabbitmq.client.Connection;
import java.util.function.Consumer;

final class SubscriberRunner {
    private static final ObjectMapper JSON = new ObjectMapper();

    private SubscriberRunner() {}

    static void run(String name, String separateQueue, String[] args, Consumer<RegistrationEvent> handler) throws Exception {
        String mode = RabbitMQConfig.parseMode(args);
        if (("before".equals(mode) || "after".equals(mode) || "g5-before".equals(mode)
                || "g5-after".equals(mode)) && !"TUITION".equals(name)) {
            throw new IllegalArgumentException("Reliability and idempotency modes are only for TuitionSubscriber");
        }
        String queue = RabbitMQConfig.queueFor(mode, separateQueue);
        String exchange = RabbitMQConfig.exchangeFor(mode);
        Connection connection = RabbitMQConfig.connect();
        Channel channel = connection.createChannel();
        try {
            RabbitMQConfig.declareQueue(channel, queue, exchange,
                    !"before".equals(mode), "before".equals(mode), "before".equals(mode));
            channel.basicQos(1);
            channel.basicConsume(queue, false, (tag, delivery) -> {
                long deliveryTag = delivery.getEnvelope().getDeliveryTag();
                try {
                    RegistrationEvent event = JSON.readValue(delivery.getBody(), RegistrationEvent.class);
                    System.out.println("[RECEIVED] mode=" + mode + " queue=" + queue + " subscriber=" + name + " eventId=" + event.eventId());
                    handler.accept(event);
                    channel.basicAck(deliveryTag, false);
                    System.out.println("[ACK] queue=" + queue + " subscriber=" + name + " eventId=" + event.eventId());
                } catch (Exception e) {
                    System.err.println("[ERROR] queue=" + queue + " subscriber=" + name + " " + e.getMessage());
                    channel.basicNack(deliveryTag, false, false);
                }
            }, tag -> System.out.println("[" + name + "] Consumer cancelled"));
            System.out.println("[" + name + "] mode=" + mode + " Waiting queue=" + queue + " exchange=" + exchange + ". Ctrl+C to stop.");
        } catch (Exception e) {
            channel.close();
            connection.close();
            throw e;
        }
    }
}
