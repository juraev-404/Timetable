package ru.fa.schedule;

import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.*;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.WebApplicationContext;
import ru.fa.schedule.domain.*;
import ru.fa.schedule.repository.*;
import ru.fa.schedule.service.*;
import java.time.*;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;

@SpringBootTest
@ActiveProfiles("test")
@Transactional
abstract class IntegrationTestBase {
    @Autowired WebApplicationContext context;
    @Autowired DirectoryRepository entries;
    @Autowired LessonRepository lessonRepository;
    @Autowired UserRepository userRepository;
    @Autowired LockRepository lock;
    @Autowired DirectoryService directory;
    @Autowired UserService users;
    @Autowired LessonService lessons;
    @Autowired StatisticsService statistics;
    @Autowired SchoolRepository schools;
    @Autowired SchoolService schoolService;
    @Autowired AccessService access;
    MockMvc mvc;
    DirectoryEntry schoolClass, secondClass, subject, teacher, secondTeacher, room, secondRoom;
    LocalDate monday;
    @BeforeEach void setup() {
        mvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
        schoolClass = find(EntryKind.CLASS, "7А"); secondClass = find(EntryKind.CLASS, "8Б");
        subject = find(EntryKind.SUBJECT, "Математика"); teacher = find(EntryKind.TEACHER, "Иванова Анна Сергеевна");
        secondTeacher = find(EntryKind.TEACHER, "Петров Максим Андреевич");
        room = find(EntryKind.ROOM, "201"); secondRoom = find(EntryKind.ROOM, "305");
        monday = lessonRepository.findAll().stream().map(l -> l.date).min(LocalDate::compareTo).orElseThrow().with(DayOfWeek.MONDAY);
    }
    DirectoryEntry find(EntryKind kind, String name) { return directory.list("admin", kind).stream().filter(e -> e.name.equals(name)).findFirst().orElseThrow(); }
    Forms.LessonData data(LocalDate date, LocalTime start, LocalTime end, Long classId, Long teacherId, Long roomId, LessonStatus status) {
        return new Forms.LessonData(date, start, end, classId, subject.id, teacherId, roomId, status, "Проверка");
    }
    Forms.LessonData freeData() { return data(monday.plusDays(5), LocalTime.of(12,0), LocalTime.of(12,45), schoolClass.id, teacher.id, room.id, LessonStatus.PLANNED); }
    Forms.Filter filter(Long classId, Long teacherId, Long subjectId, Long roomId, String query, String sort, boolean mine) {
        return new Forms.Filter(monday, "week", classId, teacherId, subjectId, roomId, query, sort, mine);
    }
    Lesson existing() { return lessonRepository.findByDate(monday).stream().filter(l -> l.schoolClass.id.equals(schoolClass.id) && l.startTime.equals(LocalTime.of(9,0))).findFirst().orElseThrow(); }
}
