package com.example.config;

import com.rabbitmq.client.Channel;
import com.rabbitmq.client.Connection;
import com.rabbitmq.client.ConnectionFactory;
import java.io.IOException;

public final class RabbitMQConfig {
    public static final String EXCHANGE = "registration.events";
    public static final String EMAIL_QUEUE = "registration.email";
    public static final String TUITION_QUEUE = "registration.tuition";
    public static final String TIMETABLE_QUEUE = "registration.timetable";
    public static final String STATISTICS_QUEUE = "registration.statistics";
    public static final String SHARED_EXCHANGE = "registration.events.shared";
    public static final String SHARED_QUEUE = "registration.shared";
    public static final String BEFORE_EXCHANGE = "registration.reliability.before";
    public static final String BEFORE_QUEUE = "registration.tuition.before";
    public static final String AFTER_EXCHANGE = "registration.reliability.after";
    public static final String AFTER_QUEUE = "registration.tuition.after";
    public static final String IDEMPOTENCY_BEFORE_EXCHANGE = "registration.idempotency.before";
    public static final String IDEMPOTENCY_BEFORE_QUEUE = "registration.tuition.idempotency.before";
    public static final String IDEMPOTENCY_AFTER_EXCHANGE = "registration.idempotency.after";
    public static final String IDEMPOTENCY_AFTER_QUEUE = "registration.tuition.idempotency.after";

    private RabbitMQConfig() {}

    public static Connection connect() throws Exception {
        ConnectionFactory factory = new ConnectionFactory();
        factory.setHost(System.getenv().getOrDefault("RABBITMQ_HOST", "localhost"));
        factory.setPort(Integer.parseInt(System.getenv().getOrDefault("RABBITMQ_PORT", "5672")));
        factory.setUsername(System.getenv().getOrDefault("RABBITMQ_USER", "guest"));
        factory.setPassword(System.getenv().getOrDefault("RABBITMQ_PASSWORD", "guest"));
        return factory.newConnection();
    }

    public static void declareExchange(Channel channel) throws IOException {
        channel.exchangeDeclare(EXCHANGE, "fanout", true);
    }

    public static String exchangeFor(String mode) {
        return switch (mode) {
            case "shared" -> SHARED_EXCHANGE;
            case "before" -> BEFORE_EXCHANGE;
            case "after" -> AFTER_EXCHANGE;
            case "g5-before" -> IDEMPOTENCY_BEFORE_EXCHANGE;
            case "g5-after" -> IDEMPOTENCY_AFTER_EXCHANGE;
            default -> EXCHANGE;
        };
    }

    public static String queueFor(String mode, String separateQueue) {
        return switch (mode) {
            case "shared" -> SHARED_QUEUE;
            case "before" -> BEFORE_QUEUE;
            case "after" -> AFTER_QUEUE;
            case "g5-before" -> IDEMPOTENCY_BEFORE_QUEUE;
            case "g5-after" -> IDEMPOTENCY_AFTER_QUEUE;
            default -> separateQueue;
        };
    }

    public static String parseMode(String[] args) {
        if (args.length == 0 || (args.length == 1 && "separate".equals(args[0]))) return "separate";
        if (args.length == 1 && ("shared".equals(args[0]) || "before".equals(args[0]) || "after".equals(args[0])
                || "g5-before".equals(args[0]) || "g5-after".equals(args[0]))) return args[0];
        throw new IllegalArgumentException("Mode must be separate, shared, before, after, g5-before or g5-after");
    }

    public static void declareQueue(Channel channel, String queue) throws IOException {
        declareQueue(channel, queue, EXCHANGE);
    }

    public static void declareQueue(Channel channel, String queue, String exchange) throws IOException {
        declareQueue(channel, queue, exchange, true, false);
    }

    public static void declareQueue(Channel channel, String queue, String exchange,
                                    boolean durable, boolean autoDelete) throws IOException {
        declareQueue(channel, queue, exchange, durable, false, autoDelete);
    }

    public static void declareQueue(Channel channel, String queue, String exchange,
                                    boolean durable, boolean exclusive, boolean autoDelete) throws IOException {
        channel.exchangeDeclare(exchange, "fanout", true);
        channel.queueDeclare(queue, durable, exclusive, autoDelete, null);
        channel.queueBind(queue, exchange, "");
    }
}
