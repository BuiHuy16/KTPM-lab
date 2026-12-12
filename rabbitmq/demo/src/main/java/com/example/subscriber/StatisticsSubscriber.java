package com.example.subscriber;

import com.example.config.RabbitMQConfig;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

public final class StatisticsSubscriber {
    public static void main(String[] args) throws Exception {
        if (args.length > 0 && (args.length != 1 || !"separate".equals(args[0]))) {
            throw new IllegalArgumentException("StatisticsSubscriber only supports separate mode");
        }
        Map<String, Set<String>> studentsByCourse = new HashMap<>();
        SubscriberRunner.run("STATISTICS", RabbitMQConfig.STATISTICS_QUEUE, args, event -> {
            Set<String> students = studentsByCourse.computeIfAbsent(event.courseId(), ignored -> new HashSet<>());
            students.add(event.studentId());
            System.out.println("[STATISTICS] eventId=" + event.eventId()
                    + " courseId=" + event.courseId() + " studentCount=" + students.size());
        });
    }
}
