package ru.fa.schedule.domain;
import jakarta.persistence.*;
import java.time.LocalTime;

@Entity
@Table(name = "directory_entry")
public class DirectoryEntry {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) public Long id;
    @ManyToOne(optional = false) @JoinColumn(name = "school_id", nullable = false) public School school;
    @Enumerated(EnumType.STRING) @Column(nullable = false) public EntryKind kind;
    @Column(nullable = false, length = 100) public String name;
    @Column(name = "start_time") public LocalTime startTime;
    @Column(name = "end_time") public LocalTime endTime;
}
