package ru.fa.schedule.domain;
public enum EntryKind {
    CLASS("Классы"), SUBJECT("Предметы"), TEACHER("Учителя"), ROOM("Кабинеты"), SLOT("Время уроков");
    public final String label;
    EntryKind(String label) { this.label = label; }
}
