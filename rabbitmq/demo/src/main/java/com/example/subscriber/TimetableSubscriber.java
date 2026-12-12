package com.example.subscriber;

import com.example.config.RabbitMQConfig;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public final class TimetableSubscriber {
    public static void main(String[] args) throws Exception {
        Map<String, List<String>> courses = new HashMap<>();
        SubscriberRunner.run("TIMETABLE", RabbitMQConfig.TIMETABLE_QUEUE, args, event -> {
            List<String> timetable = courses.computeIfAbsent(event.studentId(), key -> new ArrayList<>());
            timetable.add(event.courseId());
            System.out.println("[TIMETABLE] studentId=" + event.studentId() + " eventId=" + event.eventId()
                    + " courses=" + timetable);
        });
    }
}
