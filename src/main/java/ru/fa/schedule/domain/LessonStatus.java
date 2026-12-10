package ru.fa.schedule.domain;
public enum LessonStatus {
    PLANNED("По расписанию"), CANCELLED("Отменён");
    public final String label;
    LessonStatus(String label) { this.label = label; }
}
