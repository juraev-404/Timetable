package ru.fa.schedule;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.crypto.password.PasswordEncoder;
import ru.fa.schedule.domain.*;
import ru.fa.schedule.service.*;
import java.time.*;
import static org.assertj.core.api.Assertions.*;

class UserAndDirectoryTest extends IntegrationTestBase {
    @Autowired PasswordEncoder encoder;
    Forms.Registration registration(String username, String password, String confirm, String name) { return new Forms.Registration(username,name,schoolClass.school.id,"7А",password,confirm); }
    @Test void registersStudentWithHashAndLowercaseLogin() {
        users.register(registration("New_Student","LongPass123!","LongPass123!"," Новый ученик "));
        AppUser u = users.current("new_student");
        assertThat(u.role).isEqualTo(Role.STUDENT); assertThat(u.fullName).isEqualTo("Новый ученик");
        assertThat(encoder.matches("LongPass123!",u.passwordHash)).isTrue(); assertThat(u.passwordHash).doesNotContain("LongPass");
        assertThat(u.schoolClass).isNull(); assertThat(u.school.id).isEqualTo(schoolClass.school.id);
        assertThat(u.approvalStatus).isEqualTo(ApprovalStatus.PENDING);
    }
    @ParameterizedTest @CsvSource({"ab,Password1!,Password1!,ФИО", "student,Password1!,Password1!,ФИО", "newuser,Password1!,Different1!,ФИО", "newuser,short,short,ФИО"})
    void rejectsBadRegistrationWithoutSaving(String login, String pass, String confirm, String name) {
        long count = userRepository.count();
        assertThatThrownBy(() -> users.register(registration(login,pass,confirm,name))).isInstanceOf(Problem.class);
        assertThat(userRepository.count()).isEqualTo(count);
    }
    @Test void validatesPasswordBytesNameAndClassKind() {
        String longPassword = "я".repeat(37);
        assertThatThrownBy(() -> users.register(registration("newuser",longPassword,longPassword,"ФИО"))).hasMessageContaining("UTF-8");
        assertThatThrownBy(() -> users.register(registration("newuser","Password1!","Password1!"," "))).hasMessageContaining("ФИО");
        assertThatThrownBy(() -> users.register(registration("newuser","Password1!","Password1!","x".repeat(101)))).hasMessageContaining("ФИО");
        assertThatThrownBy(() -> users.register(new Forms.Registration("newuser","ФИО",-1L,"7А","Password1!","Password1!"))).hasMessageContaining("Школа не найдена");
    }
    @Test void rolesRequireCorrectLinksAndLastAdminIsProtected() {
        AppUser student = users.current("student");
        assertThatThrownBy(() -> users.changeRole("admin",student.id,new Forms.UserRole(Role.TEACHER,null,null))).hasMessageContaining("учителя");
        assertThatThrownBy(() -> users.changeRole("admin",student.id,new Forms.UserRole(Role.STUDENT,null,null))).hasMessageContaining("класс");
        assertThatThrownBy(() -> users.changeRole("admin",users.current("admin").id,new Forms.UserRole(Role.STUDENT,schoolClass.id,null))).hasMessageContaining("последнего");
        users.changeRole("admin",student.id,new Forms.UserRole(Role.TEACHER,null,teacher.id));
        assertThat(student.role).isEqualTo(Role.TEACHER); assertThat(student.schoolClass).isNull(); assertThat(student.teacher.id).isEqualTo(teacher.id);
        users.changeRole("admin",student.id,new Forms.UserRole(Role.ADMIN,null,null));
        assertThat(student.teacher).isNull(); assertThat(student.role).isEqualTo(Role.ADMIN);
        users.changeRole("admin",users.current("admin").id,new Forms.UserRole(Role.STUDENT,secondClass.id,null));
        assertThat(users.current("admin").role).isEqualTo(Role.STUDENT);
    }
    @Test void switchesTeacherBackToStudentAndAdminCanRemainAdmin() {
        users.changeRole("admin",users.current("teacher").id,new Forms.UserRole(Role.STUDENT,secondClass.id,null));
        assertThat(users.current("teacher").teacher).isNull();
        assertThat(users.current("teacher").schoolClass.id).isEqualTo(secondClass.id);
        users.changeRole("admin",users.current("admin").id,new Forms.UserRole(Role.ADMIN,null,null));
        assertThat(users.current("admin").role).isEqualTo(Role.ADMIN);
    }
    @Test void missingUsersAndNonAdminsCannotManageData() {
        assertThatThrownBy(() -> users.current("missing")).isInstanceOf(Problem.class);
        assertThatThrownBy(() -> users.get("admin", -1L)).hasMessageContaining("не найден");
        assertThatThrownBy(() -> directory.requireAdmin("missing")).hasMessageContaining("недоступна");
        assertThatThrownBy(() -> users.changeRole("student",users.current("teacher").id,new Forms.UserRole(Role.ADMIN,null,null))).isInstanceOf(Problem.class);
        assertThat(users.list("admin")).hasSize(3);
    }
    @ParameterizedTest @EnumSource(EntryKind.class)
    void createsRenamesAndDeletesEachKind(EntryKind kind) {
        DirectoryEntry added = directory.save("admin",kind,null,new Forms.Entry(" Новая запись ",LocalTime.of(8,0),LocalTime.of(8,45)));
        assertThat(added.name).isEqualTo("Новая запись");
        DirectoryEntry renamed = directory.save("admin",kind,added.id,new Forms.Entry("Другая запись",LocalTime.of(8,10),LocalTime.of(8,55)));
        assertThat(renamed.id).isEqualTo(added.id);
        directory.delete("admin",kind,added.id); assertThat(entries.findById(added.id)).isEmpty();
    }
    @Test void rejectsDuplicatesIncludingCaseButAllowsUnchangedName() {
        assertThatThrownBy(() -> directory.save("admin",EntryKind.CLASS,null,new Forms.Entry("7а",null,null))).hasMessageContaining("существует");
        assertThat(directory.save("admin",EntryKind.CLASS,schoolClass.id,new Forms.Entry("7А",null,null)).id).isEqualTo(schoolClass.id);
    }
    @ParameterizedTest @ValueSource(strings = {"", "   "})
    void rejectsEmptyNames(String name) {
        assertThatThrownBy(() -> directory.save("admin",EntryKind.ROOM,null,new Forms.Entry(name,null,null))).hasMessageContaining("Название");
    }
    @Test void rejectsLongNameAndWrongKindAndMissingEntry() {
        assertThatThrownBy(() -> directory.save("admin",EntryKind.ROOM,null,new Forms.Entry("x".repeat(101),null,null))).hasMessageContaining("100");
        assertThatThrownBy(() -> directory.get("admin", room.id,EntryKind.CLASS)).hasMessageContaining("другого");
        assertThatThrownBy(() -> directory.get("admin", -1L,EntryKind.ROOM)).hasMessageContaining("не найдена");
    }
    @Test void validatesAllTimeSlotBoundaries() {
        assertThatThrownBy(() -> directory.save("admin",EntryKind.SLOT,null,new Forms.Entry("Пустое начало",null,LocalTime.NOON))).hasMessageContaining("время");
        assertThatThrownBy(() -> directory.save("admin",EntryKind.SLOT,null,new Forms.Entry("Пустой конец",LocalTime.NOON,null))).hasMessageContaining("время");
        assertThatThrownBy(() -> directory.save("admin",EntryKind.SLOT,null,new Forms.Entry("Обратное время",LocalTime.NOON,LocalTime.of(11,0)))).hasMessageContaining("время");
    }
    @Test void refusesDeletionOfEntriesReferencedByLessonsOrUsers() {
        assertThatThrownBy(() -> directory.delete("admin",EntryKind.CLASS,schoolClass.id)).hasMessageContaining("используется");
        DirectoryEntry ownClass = directory.save("admin",EntryKind.CLASS,null,new Forms.Entry("11В",null,null));
        users.changeRole("admin",users.current("student").id,new Forms.UserRole(Role.STUDENT,ownClass.id,null));
        assertThatThrownBy(() -> directory.delete("admin",EntryKind.CLASS,ownClass.id)).hasMessageContaining("используется");
        assertThatThrownBy(() -> directory.delete("student",EntryKind.ROOM,room.id)).isInstanceOf(Problem.class);
    }
    @Test void statisticsCountsUsersWorkloadAndCancellation() {
        var before = statistics.calculate("admin",monday,monday.plusDays(6));
        assertThat(before.users()).isEqualTo(3); assertThat(before.planned()).isEqualTo(15); assertThat(before.minutes()).isEqualTo(675);
        Lesson l = existing(); lessons.save("admin",l.id,data(l.date,l.startTime,l.endTime,l.schoolClass.id,l.teacher.id,l.room.id,LessonStatus.CANCELLED));
        var after = statistics.calculate("admin",monday,monday.plusDays(6));
        assertThat(after.cancelled()).isEqualTo(1); assertThat(after.minutes()).isEqualTo(630);
        assertThat(after.workload()).anySatisfy(w -> { assertThat(w.teacher()).isEqualTo(teacher.name); assertThat(w.lessons()).isEqualTo(9); assertThat(w.minutes()).isEqualTo(405); });
        assertThat(statistics.calculate("admin",monday.plusYears(10),monday.plusYears(10)).planned()).isZero();
    }
    @Test void statisticsRejectsWrongDatesAndNonAdmin() {
        assertThatThrownBy(() -> statistics.calculate("admin",monday,monday.minusDays(1))).hasMessageContaining("период");
        assertThatThrownBy(() -> statistics.calculate("admin",monday,monday.plusDays(367))).hasMessageContaining("период");
        assertThatThrownBy(() -> statistics.calculate("student",monday,monday)).isInstanceOf(Problem.class);
    }
}
