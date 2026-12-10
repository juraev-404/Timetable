package ru.fa.schedule;

import org.junit.jupiter.api.Test;
import ru.fa.schedule.domain.*;
import ru.fa.schedule.service.Forms;
import java.time.*;
import java.time.format.DateTimeFormatter;
import java.util.List;
import static org.assertj.core.api.Assertions.*;
import static org.hamcrest.Matchers.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class MethodologyFeaturesTest extends IntegrationTestBase {
    Forms.Filter allDates(Long classId, Long teacherId, Long subjectId, Long roomId, String query, String sort, boolean mine) {
        return new Forms.Filter(monday, "all", classId, teacherId, subjectId, roomId, query, sort, mine);
    }

    @Test void allDatesFindsPastAndFutureLessonsAndKeepsFiltersAndSorting() {
        Lesson past = lessons.save("admin", null, data(monday.minusYears(1), LocalTime.of(12,0), LocalTime.of(12,45),
            schoolClass.id, teacher.id, room.id, LessonStatus.PLANNED));
        Lesson future = lessons.save("admin", null, data(monday.plusYears(1), LocalTime.of(12,0), LocalTime.of(12,45),
            schoolClass.id, teacher.id, room.id, LessonStatus.PLANNED));
        var result = lessons.search(users.current("admin"), allDates(schoolClass.id, teacher.id, subject.id, room.id, " МАТЕМАТИКА ", "date", false));
        assertThat(result).hasSize(7).startsWith(past).endsWith(future);
        assertThat(lessons.search(users.current("admin"), filter(null,null,null,null,"","date",false))).hasSize(15);
        assertThat(lessons.search(users.current("admin"), allDates(null,null,null,null,"несуществующий предмет","date",false))).isEmpty();
    }

    @Test void allDatesPreservesStudentIsolationAndTeacherOwnLessons() {
        Lesson own = lessons.save("admin", null, data(monday.plusYears(1), LocalTime.of(12,0), LocalTime.of(12,45),
            schoolClass.id, teacher.id, room.id, LessonStatus.PLANNED));
        Lesson other = lessons.save("admin", null, data(monday.plusYears(1), LocalTime.of(12,0), LocalTime.of(12,45),
            secondClass.id, secondTeacher.id, secondRoom.id, LessonStatus.PLANNED));
        assertThat(lessons.search(users.current("student"), allDates(null,null,null,null,"","date",false)))
            .hasSize(11).contains(own).doesNotContain(other).allMatch(l -> l.schoolClass.id.equals(schoolClass.id));
        assertThat(lessons.search(users.current("student"), allDates(secondClass.id,null,null,null,"","date",false))).isEmpty();
        assertThat(lessons.search(users.current("teacher"), allDates(null,null,null,null,"","date",true)))
            .hasSize(11).contains(own).doesNotContain(other).allMatch(l -> l.teacher.id.equals(teacher.id));
        assertThat(lessons.search(users.current("teacher"), allDates(null,null,null,null,"","date",false))).hasSize(17);
    }

    @Test void allDatesPageRendersFullYearAndDisablesIrrelevantDateNavigation() throws Exception {
        LocalDate future = monday.plusYears(1);
        lessons.save("admin", null, data(future, LocalTime.of(12,0), LocalTime.of(12,45),
            schoolClass.id, teacher.id, room.id, LessonStatus.PLANNED));
        var result = mvc.perform(get("/schedule").with(user("admin")).param("view","all"))
            .andExpect(status().isOk())
            .andExpect(content().string(containsString(future.format(DateTimeFormatter.ofPattern("dd.MM.yyyy")))))
            .andReturn();
        assertThat(result.getResponse().getContentAsString())
            .containsPattern("<option\\b(?=[^>]*value=\"all\")(?=[^>]*selected)[^>]*>")
            .containsPattern("<input\\b(?=[^>]*name=\"date\")(?=[^>]*disabled)[^>]*>")
            .contains("name=\"view\" value=\"all\"")
            .doesNotContain("aria-label=\"Предыдущий период\"", "aria-label=\"Следующий период\"");
        var dayResult = mvc.perform(get("/schedule").with(user("admin")).param("view","day").param("date",monday.toString()))
            .andExpect(status().isOk()).andReturn();
        assertThat(dayResult.getResponse().getContentAsString())
            .doesNotContainPattern("<input\\b(?=[^>]*name=\"date\")(?=[^>]*disabled)[^>]*>");
    }

    @Test void allDatesWebSearchCombinesQueryAndRoleRestrictions() throws Exception {
        var result = mvc.perform(get("/schedule").with(user("student")).param("view","all")
                .param("q","Математика").param("classId",secondClass.id.toString()))
            .andExpect(status().isOk()).andExpect(content().string(containsString("Занятий не найдено"))).andReturn();
        assertThat((List<?>) result.getModelAndView().getModel().get("lessons")).isEmpty();
        mvc.perform(get("/schedule").param("view","all")).andExpect(redirectedUrl("/login"));
    }

    @Test void averagesBreaksWithinEachClassAndDayIncludingZeroAndIgnoringCancelledLessons() {
        LocalDate day = monday.plusYears(5);
        add(day, schoolClass, "10:15", "11:00", LessonStatus.PLANNED);
        add(day, schoolClass, "08:00", "08:45", LessonStatus.PLANNED);
        add(day, schoolClass, "09:00", "09:45", LessonStatus.PLANNED);
        add(day, schoolClass, "09:45", "10:00", LessonStatus.CANCELLED);
        add(day, secondClass, "08:00", "08:45", LessonStatus.PLANNED);
        add(day, secondClass, "08:45", "09:30", LessonStatus.PLANNED);
        add(day.plusDays(1), schoolClass, "09:00", "09:45", LessonStatus.PLANNED);
        var stats = statistics.calculate("admin", day, day.plusDays(1));
        assertThat(stats.breaks()).isEqualTo(3);
        assertThat(stats.averageBreakMinutes()).isEqualTo(15.0); // (15 + 30 + 0) / 3
        assertThat(stats.cancelled()).isEqualTo(1);
    }

    @Test void preservesFractionalAverageAndExcludesLessonsOutsideThePeriod() {
        LocalDate day = monday.plusYears(5);
        add(day, schoolClass, "08:00", "08:45", LessonStatus.PLANNED);
        add(day, schoolClass, "08:55", "09:40", LessonStatus.PLANNED);
        add(day, schoolClass, "09:55", "10:40", LessonStatus.PLANNED);
        add(day.minusDays(1), schoolClass, "08:00", "08:45", LessonStatus.PLANNED);
        add(day.minusDays(1), schoolClass, "12:00", "12:45", LessonStatus.PLANNED);
        var stats = statistics.calculate("admin", day, day);
        assertThat(stats.breaks()).isEqualTo(2);
        assertThat(stats.averageBreakMinutes()).isEqualTo(12.5);
    }

    @Test void missingBreaksAreNotReportedAsZeroOrCountedBetweenClassesAndDays() {
        LocalDate day = monday.plusYears(5);
        assertThat(statistics.calculate("admin",day,day).averageBreakMinutes()).isNull();
        add(day, schoolClass, "08:00", "08:45", LessonStatus.PLANNED);
        add(day, secondClass, "09:00", "09:45", LessonStatus.PLANNED);
        add(day.plusDays(1), schoolClass, "09:00", "09:45", LessonStatus.PLANNED);
        add(day.plusDays(1), schoolClass, "10:00", "10:45", LessonStatus.CANCELLED);
        var stats = statistics.calculate("admin",day,day.plusDays(1));
        assertThat(stats.breaks()).isZero();
        assertThat(stats.averageBreakMinutes()).isNull();
    }

    @Test void adjacentLessonsHaveARealZeroMinuteAverage() {
        LocalDate day = monday.plusYears(5);
        add(day, schoolClass, "08:00", "08:45", LessonStatus.PLANNED);
        add(day, schoolClass, "08:45", "09:30", LessonStatus.PLANNED);
        var stats = statistics.calculate("admin",day,day);
        assertThat(stats.breaks()).isEqualTo(1);
        assertThat(stats.averageBreakMinutes()).isZero();
    }

    @Test void statisticsPageDisplaysAverageAndExplicitEmptyStateAndRemainsAdminOnly() throws Exception {
        LocalDate day = monday.plusYears(5);
        mvc.perform(get("/admin/statistics").with(user("admin")).param("from",day.toString()).param("to",day.toString()))
            .andExpect(status().isOk()).andExpect(content().string(containsString("Нет данных")));
        add(day, schoolClass, "08:00", "08:45", LessonStatus.PLANNED);
        add(day, schoolClass, "08:55", "09:40", LessonStatus.PLANNED);
        add(day, schoolClass, "09:55", "10:40", LessonStatus.PLANNED);
        mvc.perform(get("/admin/statistics").with(user("admin")).param("from",day.toString()).param("to",day.toString()))
            .andExpect(status().isOk()).andExpect(content().string(containsString("12,5 мин")))
            .andExpect(content().string(containsString("Перемен за выбранный период: 2")));
        mvc.perform(get("/admin/statistics").with(user("student"))).andExpect(status().isForbidden());
        mvc.perform(get("/admin/statistics").with(user("teacher"))).andExpect(status().isForbidden());
    }

    private void add(LocalDate date, DirectoryEntry schoolClass, String start, String end, LessonStatus status) {
        boolean firstClass = schoolClass.id.equals(this.schoolClass.id);
        lessons.save("admin", null, data(date, LocalTime.parse(start), LocalTime.parse(end), schoolClass.id,
            firstClass ? teacher.id : secondTeacher.id, firstClass ? room.id : secondRoom.id, status));
    }
}
