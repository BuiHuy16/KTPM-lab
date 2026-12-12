package com.example.subscriber;

import com.example.config.RabbitMQConfig;

public final class EmailSubscriber {
    public static void main(String[] args) throws Exception {
        SubscriberRunner.run("EMAIL", RabbitMQConfig.EMAIL_QUEUE, args, event ->
                System.out.println("[EMAIL] SEND studentId=" + event.studentId() + " courseId=" + event.courseId()
                        + " eventId=" + event.eventId()));
    }
}
