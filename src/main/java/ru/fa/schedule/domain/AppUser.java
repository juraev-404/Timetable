package ru.fa.schedule.domain;
import jakarta.persistence.*;

@Entity
@Table(name = "app_user")
public class AppUser {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) public Long id;
    @Column(nullable = false, unique = true, length = 40) public String username;
    @Column(name = "password_hash", nullable = false) public String passwordHash;
    @Column(name = "full_name", nullable = false, length = 100) public String fullName;
    @Enumerated(EnumType.STRING) @Column(nullable = false) public Role role;
    @ManyToOne @JoinColumn(name = "school_id") public School school;
    @Enumerated(EnumType.STRING) @Column(name = "approval_status", nullable = false) public ApprovalStatus approvalStatus = ApprovalStatus.PENDING;
    @Column(name = "requested_class", nullable = false, length = 100) public String requestedClass = "";
    @ManyToOne @JoinColumn(name = "school_class_id") public DirectoryEntry schoolClass;
    @ManyToOne @JoinColumn(name = "teacher_id") public DirectoryEntry teacher;
}
