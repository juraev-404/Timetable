package ru.fa.schedule.domain;
import jakarta.persistence.*;
import java.time.LocalDate;
import java.time.LocalTime;

@Entity
public class Lesson {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) public Long id;
    @ManyToOne(optional = false) @JoinColumn(name = "school_id", nullable = false) public School school;
    @Column(name = "lesson_date", nullable = false) public LocalDate date;
    @Column(name = "start_time", nullable = false) public LocalTime startTime;
    @Column(name = "end_time", nullable = false) public LocalTime endTime;
    @ManyToOne(optional = false) @JoinColumn(name = "school_class_id") public DirectoryEntry schoolClass;
    @ManyToOne(optional = false) public DirectoryEntry subject;
    @ManyToOne(optional = false) public DirectoryEntry teacher;
    @ManyToOne(optional = false) public DirectoryEntry room;
    @Enumerated(EnumType.STRING) @Column(nullable = false) public LessonStatus status;
    @Column(nullable = false, length = 300) public String note;
}
