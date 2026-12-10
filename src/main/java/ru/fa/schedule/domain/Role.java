package ru.fa.schedule.domain;
public enum Role {
    STUDENT("Ученик"), TEACHER("Учитель"), ADMIN("Администратор"), SUPER_ADMIN("Администратор системы");
    public final String label;
    Role(String label) { this.label = label; }
}
