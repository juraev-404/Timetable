package ru.fa.schedule.config;

import org.slf4j.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.CommandLineRunner;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.security.crypto.password.PasswordEncoder;
import ru.fa.schedule.domain.*;
import ru.fa.schedule.repository.*;
import ru.fa.schedule.service.*;
import java.time.*;
import java.util.*;

@Component
public class DemoData implements CommandLineRunner {
    private static final Logger log = LoggerFactory.getLogger(DemoData.class);
    private final boolean enabled;
    private final DirectoryRepository entries;
    private final UserRepository users;
    private final LessonRepository lessons;
    private final LockRepository lock;
    private final PasswordEncoder passwords;
    private final SchoolRepository schools;
    private final SchoolService schoolService;
    public DemoData(@Value("${app.seed-demo:false}") boolean enabled, DirectoryRepository entries,
                    UserRepository users, LessonRepository lessons, LockRepository lock, PasswordEncoder passwords, SchoolRepository schools, SchoolService schoolService) {
        this.enabled = enabled; this.entries = entries; this.users = users; this.lessons = lessons; this.lock = lock; this.passwords = passwords; this.schools = schools; this.schoolService = schoolService;
    }
    @Override @Transactional
    public void run(String... args) {
        if (!enabled) return;
        lock.acquire();
        schoolService.bootstrap("system", "System123!");
        String system = users.findAll().stream().filter(u -> u.role == Role.SUPER_ADMIN).findFirst().orElseThrow().username;
        if (schools.findAll().stream().noneMatch(s -> s.name.equals("Школа №2")) && users.findByUsername("admin2").isEmpty())
            schoolService.create(system, new Forms.SchoolData("Школа №2", "admin2", "Администратор школы №2", "Admin234!"));
        School school = schools.findAll().stream().min(Comparator.comparing(s -> s.id)).orElseThrow();
        if (users.countBySchoolId(school.id) > 0) return;
        DirectoryEntry a = entry(school, EntryKind.CLASS, "7А"), b = entry(school, EntryKind.CLASS, "8Б");
        DirectoryEntry math = entry(school, EntryKind.SUBJECT, "Математика"), russian = entry(school, EntryKind.SUBJECT, "Русский язык"),
            history = entry(school, EntryKind.SUBJECT, "История");
        DirectoryEntry teacher = entry(school, EntryKind.TEACHER, "Иванова Анна Сергеевна"),
            otherTeacher = entry(school, EntryKind.TEACHER, "Петров Максим Андреевич");
        DirectoryEntry room = entry(school, EntryKind.ROOM, "201"), otherRoom = entry(school, EntryKind.ROOM, "305");
        for (int i = 0; i < 4; i++) {
            DirectoryEntry slot = new DirectoryEntry(); slot.school = school; slot.kind = EntryKind.SLOT; slot.name = "Урок " + (i + 1);
            slot.startTime = LocalTime.of(9,0).plusMinutes(i * 55L); slot.endTime = slot.startTime.plusMinutes(45); entries.save(slot);
        }
        user(school, "admin", "Admin123!", "Администратор школы", Role.ADMIN, null, null);
        user(school, "teacher", "Teacher123!", teacher.name, Role.TEACHER, null, teacher);
        user(school, "student", "Student123!", "Смирнов Алексей", Role.STUDENT, a, null);
        LocalDate monday = LocalDate.now().with(DayOfWeek.MONDAY);
        for (int day = 0; day < 5; day++) {
            lesson(school, monday.plusDays(day), LocalTime.of(9,0), a, math, teacher, room);
            lesson(school, monday.plusDays(day), LocalTime.of(9,55), a, russian, otherTeacher, otherRoom);
            lesson(school, monday.plusDays(day), LocalTime.of(10,50), b, history, teacher, room);
        }
        log.info("demo.initialized users=3 lessons=15 week={}", monday);
    }
    private DirectoryEntry entry(School school, EntryKind kind, String name) {
        DirectoryEntry e = new DirectoryEntry(); e.school = school; e.kind = kind; e.name = name; return entries.save(e);
    }
    private void user(School school, String login, String password, String name, Role role, DirectoryEntry schoolClass, DirectoryEntry teacher) {
        AppUser u = new AppUser(); u.username = login; u.passwordHash = passwords.encode(password); u.fullName = name;
        u.role = role; u.school = school; u.approvalStatus = ApprovalStatus.APPROVED; u.schoolClass = schoolClass; u.teacher = teacher; users.save(u);
    }
    private void lesson(School school, LocalDate date, LocalTime time, DirectoryEntry schoolClass, DirectoryEntry subject, DirectoryEntry teacher, DirectoryEntry room) {
        Lesson l = new Lesson(); l.school = school; l.date = date; l.startTime = time; l.endTime = time.plusMinutes(45);
        l.schoolClass = schoolClass; l.subject = subject; l.teacher = teacher; l.room = room;
        l.status = LessonStatus.PLANNED; l.note = ""; lessons.save(l);
    }
}
