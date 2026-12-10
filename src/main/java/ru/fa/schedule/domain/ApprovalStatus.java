package ru.fa.schedule.domain;
public enum ApprovalStatus {
    PENDING("Ожидает подтверждения"), APPROVED("Подтверждён"), REJECTED("Доступ отклонён");
    public final String label;
    ApprovalStatus(String label) { this.label = label; }
}
