package com.example.subscriber;

import com.example.config.RabbitMQConfig;
import java.util.HashMap;
import java.util.Map;
import java.util.HashSet;
import java.util.Set;

public final class TuitionSubscriber {
    public static void main(String[] args) throws Exception {
        String mode = RabbitMQConfig.parseMode(args);
        Map<String, Long> totals = new HashMap<>();
        Set<String> processedEventIds = new HashSet<>();
        SubscriberRunner.run("TUITION", RabbitMQConfig.TUITION_QUEUE, args, event -> {
            boolean g5 = "g5-before".equals(mode) || "g5-after".equals(mode);
            boolean duplicate = g5 && !processedEventIds.add(event.eventId());
            boolean skipCharge = "g5-after".equals(mode) && duplicate;
            long amount = event.credits() * 500_000L;
            long total = skipCharge ? totals.getOrDefault(event.studentId(), 0L)
                    : totals.merge(event.studentId(), amount, Long::sum);
            System.out.println("[TUITION] studentId=" + event.studentId() + " courseId=" + event.courseId()
                    + " eventId=" + event.eventId() + (g5 ? " duplicate=" + duplicate : "")
                    + " amount=" + (skipCharge ? 0 : amount) + " VND total=" + total + " VND");
        });
    }
}
