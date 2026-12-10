package ru.fa.schedule.domain;
import jakarta.persistence.*;

/** Один ряд блокируется на время изменения расписания и связанных справочников. */
@Entity @Table(name = "schedule_lock")
public class ScheduleLock {
    @Id public Long id;
}
