package ru.fa.schedule.service;

import jakarta.validation.constraints.*;
import org.springframework.format.annotation.DateTimeFormat;
import ru.fa.schedule.domain.*;
import java.time.*;

public final class Forms {
    private Forms() {}
    public record Registration(
        @NotBlank(message = "Укажите логин") @Pattern(regexp = "[a-zA-Z0-9_]{3,40}", message = "Логин: 3–40 латинских букв, цифр или _") String username,
        @NotBlank(message = "Укажите ФИО") @Size(max = 100, message = "ФИО: не более 100 символов") String fullName,
        @NotNull(message = "Выберите школу") Long schoolId,
        @NotBlank(message = "Укажите класс или должность") @Size(max = 100, message = "Не более 100 символов") String requestedClass,
        @NotBlank(message = "Укажите пароль") @Size(min = 8, max = 72, message = "Пароль: 8–72 символа") String password,
        @NotBlank(message = "Повторите пароль") String confirmPassword) {}
    public record Entry(
        @NotBlank(message = "Укажите название") @Size(max = 100, message = "Не более 100 символов") String name,
        LocalTime startTime, LocalTime endTime) {}
    public record LessonData(
        @NotNull(message = "Укажите дату") @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date,
        @NotNull(message = "Укажите начало") LocalTime startTime,
        @NotNull(message = "Укажите окончание") LocalTime endTime,
        @NotNull(message = "Выберите класс") Long classId,
        @NotNull(message = "Выберите предмет") Long subjectId,
        @NotNull(message = "Выберите учителя") Long teacherId,
        @NotNull(message = "Выберите кабинет") Long roomId,
        @NotNull(message = "Выберите статус") LessonStatus status,
        @Size(max = 300, message = "Примечание: не более 300 символов") String note) {
        public static LessonData blank() {
            return new LessonData(LocalDate.now(), LocalTime.of(9,0), LocalTime.of(9,45), null, null, null, null, LessonStatus.PLANNED, "");
        }
    }
    public record UserRole(@NotNull(message = "Выберите роль") Role role, Long classId, Long teacherId) {}
    public record SchoolData(
        @NotBlank(message = "Укажите название школы") @Size(max = 150) String name,
        @NotBlank @Pattern(regexp = "[a-zA-Z0-9_]{3,40}", message = "Логин: 3–40 латинских букв, цифр или _") String username,
        @NotBlank @Size(max = 100) String fullName,
        @NotBlank @Size(min = 8, max = 72) String password) {}
    public record Filter(LocalDate date, String view, Long classId, Long teacherId, Long subjectId, Long roomId, String q, String sort, boolean mine) {
        public boolean allDates() { return "all".equals(view); }
        public LocalDate from() { return "day".equals(view) ? date : date.with(DayOfWeek.MONDAY); }
        public LocalDate to() { return "day".equals(view) ? date : from().plusDays(6); }
    }
}
