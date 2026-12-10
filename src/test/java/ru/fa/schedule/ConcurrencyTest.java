package ru.fa.schedule;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import ru.fa.schedule.domain.*;
import ru.fa.schedule.repository.*;
import ru.fa.schedule.service.*;
import java.time.*;
import java.util.concurrent.*;
import static org.assertj.core.api.Assertions.*;

/** Настоящие отдельные транзакции: тест намеренно не помечен @Transactional. */
@SpringBootTest
@ActiveProfiles("test")
class ConcurrencyTest {
    @Autowired LessonService lessons;
    @Autowired LessonRepository repository;
    @Autowired DirectoryService directory;
    @Test void simultaneousConflictingRequestsCanCommitOnlyOneLesson() throws Exception {
        Long classId = directory.list("admin", EntryKind.CLASS).getFirst().id;
        Long teacherId = directory.list("admin", EntryKind.TEACHER).getFirst().id;
        Long subjectId = directory.list("admin", EntryKind.SUBJECT).getFirst().id;
        Long roomId = directory.list("admin", EntryKind.ROOM).getFirst().id;
        LocalDate date = LocalDate.of(2088,12,10);
        var form = new Forms.LessonData(date,LocalTime.NOON,LocalTime.of(12,45),classId,subjectId,teacherId,roomId,LessonStatus.PLANNED,"Проверка конкуренции");
        var ready = new CountDownLatch(2); var start = new CountDownLatch(1);
        Callable<String> request = () -> {
            ready.countDown();
            if (!start.await(5,TimeUnit.SECONDS)) throw new IllegalStateException("Start timeout");
            try { lessons.save("admin",null,form); return "saved"; }
            catch (Problem e) { return e.getMessage(); }
        };
        try (var executor = Executors.newFixedThreadPool(2)) {
            Future<String> a = executor.submit(request); Future<String> b = executor.submit(request);
            assertThat(ready.await(5,TimeUnit.SECONDS)).isTrue(); start.countDown();
            assertThat(java.util.List.of(a.get(15,TimeUnit.SECONDS),b.get(15,TimeUnit.SECONDS)))
                .filteredOn(result -> result.equals("saved")).hasSize(1);
            assertThat(repository.findByDate(date)).hasSize(1);
        } finally {
            for (Lesson lesson : repository.findByDate(date)) lessons.delete("admin",lesson.id);
        }
    }
    @Test void rejectedEditLeavesCommittedOriginalUnchanged() {
        Lesson source = repository.findAll().stream().min(java.util.Comparator.comparing(l -> l.date)).orElseThrow();
        var free = new Forms.LessonData(LocalDate.of(2088,12,11),LocalTime.NOON,LocalTime.of(12,45),source.schoolClass.id,source.subject.id,source.teacher.id,source.room.id,LessonStatus.PLANNED,"Исходный урок");
        Lesson target = lessons.save("admin",null,free);
        try {
            assertThatThrownBy(() -> lessons.save("admin",target.id,lessons.form("admin", source.id))).hasMessageContaining("Конфликт расписания");
            assertThat(lessons.form("admin", target.id)).isEqualTo(free);
        } finally { lessons.delete("admin",target.id); }
    }
}
