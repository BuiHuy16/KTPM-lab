package com.example.model;

public record RegistrationEvent(String eventId, String studentId, String courseId, int credits) {
    public RegistrationEvent {
        if (eventId == null || eventId.isBlank() || studentId == null || studentId.isBlank()
                || courseId == null || courseId.isBlank() || credits <= 0) {
            throw new IllegalArgumentException("eventId, studentId, courseId và credits (> 0) là bắt buộc");
        }
    }
}
