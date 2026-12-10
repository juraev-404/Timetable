package ru.fa.schedule.repository;
import ru.fa.schedule.domain.Lesson;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import java.time.LocalDate;
import java.util.List;

public interface LessonRepository extends JpaRepository<Lesson, Long> {
    List<Lesson> findByDateBetween(LocalDate from, LocalDate to);
    List<Lesson> findByDate(LocalDate date);
    List<Lesson> findBySchoolId(Long schoolId);
    List<Lesson> findBySchoolIdAndDateBetween(Long schoolId, LocalDate from, LocalDate to);
    List<Lesson> findBySchoolIdAndDate(Long schoolId, LocalDate date);
    @Query("select count(l) > 0 from Lesson l where l.schoolClass.id = :id or l.subject.id = :id or l.teacher.id = :id or l.room.id = :id")
    boolean usesEntry(Long id);
}
