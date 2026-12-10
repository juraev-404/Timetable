package ru.fa.schedule.domain;
import jakarta.persistence.*;

@Entity
public class School {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) public Long id;
    @Column(nullable = false, unique = true, length = 150) public String name;
}
