package ru.fa.schedule;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.*;
import ru.fa.schedule.domain.*;
import ru.fa.schedule.service.*;
import java.time.*;
import static org.assertj.core.api.Assertions.*;

class LessonServiceTest extends IntegrationTestBase {
    @Test void savesUpdatesAndDeletesLesson() {
        Lesson saved = lessons.save("admin", null, freeData());
        assertThat(lessons.get("admin", saved.id).note).isEqualTo("Проверка");
        assertThat(lessons.form("admin", saved.id)).isEqualTo(freeData());
        var moved = data(monday.plusDays(5), LocalTime.of(13,0), LocalTime.of(13,45), secondClass.id, secondTeacher.id, secondRoom.id, LessonStatus.PLANNED);
        lessons.save("admin", saved.id, moved);
        assertThat(lessons.form("admin", saved.id)).isEqualTo(moved);
        lessons.delete("admin", saved.id);
        assertThat(lessonRepository.findById(saved.id)).isEmpty();
    }
    @ParameterizedTest @ValueSource(strings = {"class", "teacher", "room"})
    void rejectsEachConflictAndPreservesSavedData(String reason) {
        var form = data(monday, LocalTime.of(9,15), LocalTime.of(10,0),
            reason.equals("class") ? schoolClass.id : secondClass.id,
            reason.equals("teacher") ? teacher.id : secondTeacher.id,
            reason.equals("room") ? room.id : secondRoom.id, LessonStatus.PLANNED);
        long count = lessonRepository.count();
        assertThatThrownBy(() -> lessons.save("admin", null, form)).isInstanceOf(Problem.class).hasMessageContaining("Конфликт расписания");
        assertThat(lessonRepository.count()).isEqualTo(count);
        assertThat(existing().startTime).isEqualTo(LocalTime.of(9,0));
    }
    @Test void conflictingEditDoesNotDirtyExistingEntity() {
        Lesson later = lessons.save("admin", null, freeData());
        var bad = data(monday, LocalTime.of(9,0), LocalTime.of(9,45), schoolClass.id, teacher.id, room.id, LessonStatus.PLANNED);
        assertThatThrownBy(() -> lessons.save("admin", later.id, bad)).hasMessageContaining("Конфликт");
        assertThat(lessons.get("admin", later.id).date).isEqualTo(monday.plusDays(5));
    }
    @ParameterizedTest @CsvSource({"08:15,09:00", "09:45,09:55", "11:35,12:20"})
    void adjacentTimesDoNotOverlap(LocalTime start, LocalTime end) {
        assertThat(lessons.save("admin", null, data(monday, start, end, schoolClass.id, teacher.id, room.id, LessonStatus.PLANNED)).id).isNotNull();
    }
    @Test void simultaneousLessonsWithDifferentResourcesAreAllowed() {
        assertThat(lessons.save("admin", null, data(monday, LocalTime.of(9,0), LocalTime.of(9,45), secondClass.id, secondTeacher.id, secondRoom.id, LessonStatus.PLANNED)).id).isNotNull();
    }
    @Test void cancelledLessonsFreeAllResourcesAndReactivationIsChecked() {
        Lesson first = existing();
        var cancelled = data(monday, first.startTime, first.endTime, schoolClass.id, teacher.id, room.id, LessonStatus.CANCELLED);
        lessons.save("admin", first.id, cancelled);
        Lesson replacement = lessons.save("admin", null, data(monday, first.startTime, first.endTime, schoolClass.id, teacher.id, room.id, LessonStatus.PLANNED));
        assertThatThrownBy(() -> lessons.save("admin", first.id, lessons.form("admin", replacement.id))).hasMessageContaining("Конфликт");
        assertThat(lessons.get("admin", first.id).status).isEqualTo(LessonStatus.CANCELLED);
        assertThat(lessons.save("admin", null, cancelled).id).isNotNull();
    }
    @Test void unchangedLessonCanBeSavedWithoutSelfConflict() {
        Lesson first = existing();
        assertThat(lessons.save("admin", first.id, lessons.form("admin", first.id)).id).isEqualTo(first.id);
    }
    @ParameterizedTest @CsvSource({"12:00,12:00", "13:00,12:00", "12:00:01,12:45", "12:00,12:45:01"})
    void rejectsInvalidTimes(LocalTime start, LocalTime end) {
        assertThatThrownBy(() -> lessons.save("admin", null, data(monday.plusDays(5), start, end, schoolClass.id, teacher.id, room.id, LessonStatus.PLANNED))).isInstanceOf(Problem.class);
    }
    @Test void trimsOrDefaultsNotesAndRejectsOversize() {
        var f = freeData();
        Lesson saved = lessons.save("admin", null, new Forms.LessonData(f.date(), f.startTime(), f.endTime(), f.classId(), f.subjectId(), f.teacherId(), f.roomId(), f.status(), null));
        assertThat(saved.note).isEmpty();
        assertThatThrownBy(() -> lessons.save("admin", saved.id, new Forms.LessonData(f.date(), f.startTime(), f.endTime(), f.classId(), f.subjectId(), f.teacherId(), f.roomId(), f.status(), "x".repeat(301)))).hasMessageContaining("300");
    }
    @Test void rejectsMissingLessonAndWritesByNonAdmin() {
        assertThatThrownBy(() -> lessons.get("admin", -1L)).hasMessageContaining("не найден");
        assertThatThrownBy(() -> lessons.save("student", null, freeData())).hasMessageContaining("администратору");
        assertThatThrownBy(() -> lessons.delete("teacher", existing().id)).hasMessageContaining("администратору");
        assertThatThrownBy(() -> lessons.save("admin", -1L, freeData())).hasMessageContaining("не найден");
    }
    @ParameterizedTest @ValueSource(strings = {"date", "time", "class", "subject", "teacher", "unknown"})
    void supportsSortingAndRoleScopedSearch(String sort) {
        var all = lessons.search(users.current("admin"), filter(null,null,null,null,"",sort,false));
        assertThat(all).hasSize(15);
        assertThat(lessons.search(users.current("student"), filter(null,null,null,null,"",sort,false))).hasSize(10).allMatch(l -> l.schoolClass.id.equals(schoolClass.id));
        assertThat(lessons.search(users.current("teacher"), filter(null,null,null,null,"",sort,true))).hasSize(10).allMatch(l -> l.teacher.id.equals(teacher.id));
    }
    @Test void filtersCombineAndSearchIgnoresCase() {
        assertThat(lessons.search(users.current("admin"), filter(schoolClass.id,teacher.id,subject.id,room.id," МАТЕМАТИКА ",null,false))).hasSize(5);
        assertThat(lessons.search(users.current("admin"), filter(-1L,null,null,null,null,"date",false))).isEmpty();
        assertThat(lessons.search(users.current("admin"), filter(null,-1L,null,null,"","date",false))).isEmpty();
        assertThat(lessons.search(users.current("admin"), filter(null,null,-1L,null,"","date",false))).isEmpty();
        assertThat(lessons.search(users.current("admin"), filter(null,null,null,-1L,"","date",false))).isEmpty();
        assertThat(lessons.search(users.current("admin"), filter(null,null,null,null,"неизвестно","date",false))).isEmpty();
        assertThatThrownBy(() -> lessons.search(users.current("admin"), filter(null,null,null,null,"x".repeat(101),"date",false))).hasMessageContaining("100");
    }
    @Test void dayFilterAndUnassignedUsersReturnCorrectResults() {
        var f = new Forms.Filter(monday, "day", null,null,null,null,"","date",false);
        assertThat(f.from()).isEqualTo(monday); assertThat(f.to()).isEqualTo(monday);
        assertThat(lessons.search(users.current("admin"), f)).hasSize(3);
        AppUser viewer = users.current("student"); viewer.schoolClass = null;
        assertThat(lessons.search(viewer, f)).isEmpty();
        AppUser teacherUser = users.current("teacher"); teacherUser.teacher = null;
        assertThat(lessons.search(teacherUser, filter(null,null,null,null,"","date",true))).isEmpty();
        assertThat(lessons.search(teacherUser, f)).hasSize(3);
    }
}
