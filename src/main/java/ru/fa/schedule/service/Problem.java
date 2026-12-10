package ru.fa.schedule.service;

/** Ожидаемая ошибка, безопасная для показа пользователю. */
public class Problem extends RuntimeException {
    public final int status;
    public Problem(String message) { this(400, message); }
    public Problem(int status, String message) { super(message); this.status = status; }
}
