package com.example.publisher;

import com.example.config.RabbitMQConfig;
import com.example.model.RegistrationEvent;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.rabbitmq.client.AMQP;
import com.rabbitmq.client.Channel;
import com.rabbitmq.client.Connection;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Scanner;
import java.util.UUID;

public final class RegistrationPublisher {
    private static final ObjectMapper JSON = new ObjectMapper();

    public static void main(String[] args) throws Exception {
        String mode = RabbitMQConfig.parseMode(args);
        String exchange = RabbitMQConfig.exchangeFor(mode);
        Map<String, RegistrationEvent> history = new LinkedHashMap<>();
        try (Connection connection = RabbitMQConfig.connect();
             Channel channel = connection.createChannel();
             Scanner input = new Scanner(System.in, StandardCharsets.UTF_8)) {
            if ("shared".equals(mode)) {
                RabbitMQConfig.declareQueue(channel, RabbitMQConfig.SHARED_QUEUE, exchange);
            } else if ("before".equals(mode)) {
                // The auto-delete queue only exists while TuitionSubscriber is online.
                channel.exchangeDeclare(exchange, "fanout", true);
            } else if ("after".equals(mode)) {
                RabbitMQConfig.declareQueue(channel, RabbitMQConfig.AFTER_QUEUE, exchange);
            } else if ("g5-before".equals(mode) || "g5-after".equals(mode)) {
                RabbitMQConfig.declareQueue(channel, RabbitMQConfig.queueFor(mode, RabbitMQConfig.TUITION_QUEUE), exchange);
            } else {
                RabbitMQConfig.declareQueue(channel, RabbitMQConfig.EMAIL_QUEUE);
                RabbitMQConfig.declareQueue(channel, RabbitMQConfig.TUITION_QUEUE);
                RabbitMQConfig.declareQueue(channel, RabbitMQConfig.TIMETABLE_QUEUE);
            }
            channel.confirmSelect();
            System.out.println("[PUBLISHER] mode=" + mode + " exchange=" + exchange + " Connected. Commands: publish <studentId> <courseId> <credits> | resend <eventId> | list | quit");
            while (true) {
                System.out.print("> ");
                if (!input.hasNextLine()) break;
                String[] parts = input.nextLine().trim().split("\\s+");
                try {
                    switch (parts[0]) {
                        case "publish" -> {
                            if (parts.length != 4) throw new IllegalArgumentException("Usage: publish <studentId> <courseId> <credits>");
                            RegistrationEvent event = new RegistrationEvent(UUID.randomUUID().toString(), parts[1], parts[2], Integer.parseInt(parts[3]));
                            send(channel, exchange, event);
                            history.put(event.eventId(), event);
                        }
                        case "resend" -> {
                            if (parts.length != 2 || !history.containsKey(parts[1])) throw new IllegalArgumentException("Unknown eventId in current session");
                            send(channel, exchange, history.get(parts[1]));
                        }
                        case "list" -> history.values().forEach(event -> System.out.println("[HISTORY] " + event));
                        case "quit", "exit" -> { return; }
                        default -> System.out.println("[PUBLISHER] Unknown command");
                    }
                } catch (Exception e) {
                    System.err.println("[PUBLISHER] ERROR " + e.getMessage());
                }
            }
        }
    }

    private static void send(Channel channel, String exchange, RegistrationEvent event) throws Exception {
        byte[] payload = JSON.writeValueAsBytes(event);
        channel.basicPublish(exchange, "",
                new AMQP.BasicProperties.Builder().contentType("application/json").deliveryMode(2).messageId(event.eventId()).build(), payload);
        channel.waitForConfirmsOrDie(5000);
        System.out.println("[PUBLISHER] PUBLISHED exchange=" + exchange + " eventId=" + event.eventId() + " studentId=" + event.studentId()
                + " courseId=" + event.courseId() + " credits=" + event.credits());
    }
}
