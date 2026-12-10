package ru.fa.schedule;

import org.junit.jupiter.api.*;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.*;
import org.springframework.mock.web.MockHttpSession;
import ru.fa.schedule.domain.*;
import ru.fa.schedule.service.*;
import java.time.*;
import java.util.List;
import static org.assertj.core.api.Assertions.*;
import static org.hamcrest.Matchers.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestBuilders.formLogin;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class MultiSchoolTest extends IntegrationTestBase {
    DirectoryEntry otherClass, otherTeacher, otherSubject, otherRoom;
    @BeforeEach void otherSchool() {
        otherClass = directory.save("admin2",EntryKind.CLASS,null,new Forms.Entry("7А",null,null));
        otherTeacher = directory.save("admin2",EntryKind.TEACHER,null,new Forms.Entry("Учитель второй школы",null,null));
        otherSubject = directory.save("admin2",EntryKind.SUBJECT,null,new Forms.Entry("Предмет второй школы",null,null));
        otherRoom = directory.save("admin2",EntryKind.ROOM,null,new Forms.Entry("Кабинет второй школы",null,null));
    }
    AppUser pending(String login, Long schoolId) {
        users.register(new Forms.Registration(login,"Новый пользователь",schoolId,"7А","Password1!","Password1!"));
        return users.current(login);
    }
    Forms.UserRole studentRole(Long classId) { return new Forms.UserRole(Role.STUDENT,classId,null); }
    Forms.LessonData otherLesson() {
        return new Forms.LessonData(monday,LocalTime.of(9,0),LocalTime.of(9,45),otherClass.id,otherSubject.id,otherTeacher.id,otherRoom.id,LessonStatus.PLANNED,"Вторая школа");
    }
    @Test void registrationSelectsSchoolButCannotSelfApproveOrAssignRoleOrActualClass() throws Exception {
        mvc.perform(post("/register").with(csrf()).param("username","pendinguser").param("fullName","Новый пользователь")
            .param("schoolId",otherClass.school.id.toString()).param("requestedClass"," 7А ")
            .param("password","Password1!").param("confirmPassword","Password1!")
            .param("role","ADMIN").param("approvalStatus","APPROVED").param("classId",schoolClass.id.toString()))
            .andExpect(redirectedUrl("/login?registered"));
        AppUser applicant = users.current("pendinguser");
        assertThat(applicant.school.id).isEqualTo(otherClass.school.id);
        assertThat(applicant.approvalStatus).isEqualTo(ApprovalStatus.PENDING);
        assertThat(applicant.role).isEqualTo(Role.STUDENT);
        assertThat(applicant.schoolClass).isNull(); assertThat(applicant.teacher).isNull();
        assertThat(applicant.requestedClass).isEqualTo("7А");
    }
    @ParameterizedTest @ValueSource(strings = {"/schedule", "/schedule?view=all&q=Математика", "/about", "/admin/users", "/admin/statistics", "/admin/directories/CLASS", "/admin/lessons/new", "/system/schools"})
    void pendingUsersCannotBypassGateUsingLinksOrForgedSessionRoles(String path) throws Exception {
        pending("pendinguser",schoolClass.school.id);
        mvc.perform(get(path).with(user("pendinguser").roles("ADMIN","SUPER_ADMIN"))).andExpect(redirectedUrl("/approval"));
    }
    @Test void approvalAndRevocationAffectExistingSessionImmediately() throws Exception {
        AppUser applicant = pending("pendinguser",schoolClass.school.id);
        var login = mvc.perform(formLogin().user("pendinguser").password("Password1!")).andExpect(redirectedUrl("/approval")).andReturn();
        var session = (MockHttpSession) login.getRequest().getSession(false);
        mvc.perform(get("/approval").session(session)).andExpect(status().isOk()).andExpect(content().string(containsString("Ожидает подтверждения")));
        mvc.perform(get("/schedule").session(session)).andExpect(redirectedUrl("/approval"));
        users.approve("admin",applicant.id,studentRole(schoolClass.id));
        mvc.perform(get("/schedule").session(session)).andExpect(status().isOk());
        mvc.perform(get("/approval").session(session)).andExpect(redirectedUrl("/schedule"));
        users.reject("admin",applicant.id);
        mvc.perform(get("/schedule").session(session)).andExpect(redirectedUrl("/approval"));
        mvc.perform(get("/approval").session(session)).andExpect(status().isOk()).andExpect(content().string(containsString("Доступ отклонён")));
        mvc.perform(post("/logout").session(session).with(csrf())).andExpect(redirectedUrl("/login?logout"));
    }
    @Test void unapprovedWritesAndDirectServiceCallsAreBlocked() throws Exception {
        AppUser applicant = pending("pendinguser",schoolClass.school.id);
        mvc.perform(post("/admin/directories/CLASS/save").with(user("pendinguser")).with(csrf()).param("name","Подмена"))
            .andExpect(redirectedUrl("/approval"));
        applicant.role = Role.ADMIN; // Даже подмена объекта вызывающей стороной не открывает доступ.
        assertThatThrownBy(() -> lessons.search(applicant,filter(null,null,null,null,"","date",false))).isInstanceOf(Problem.class);
        assertThatThrownBy(() -> directory.list("pendinguser",EntryKind.CLASS)).isInstanceOf(Problem.class);
        assertThatThrownBy(() -> users.list("pendinguser")).isInstanceOf(Problem.class);
        assertThatThrownBy(() -> statistics.calculate("pendinguser",monday,monday)).isInstanceOf(Problem.class);
        assertThat(directory.list("admin",EntryKind.CLASS)).noneMatch(e -> e.name.equals("Подмена"));
    }
    @Test void administratorsOnlySeeAndReviewTheirOwnSchool() throws Exception {
        AppUser applicant = pending("pendinguser",otherClass.school.id);
        assertThat(users.list("admin")).doesNotContain(applicant);
        assertThat(users.list("admin2")).contains(applicant).hasSize(2);
        mvc.perform(get("/admin/users").with(user("admin")).param("schoolId",otherClass.school.id.toString()))
            .andExpect(status().isOk()).andExpect(content().string(not(containsString("pendinguser"))));
        mvc.perform(get("/admin/users/"+applicant.id+"/edit").with(user("admin"))).andExpect(status().isNotFound());
        mvc.perform(post("/admin/users/"+applicant.id+"/approve").with(user("admin")).with(csrf()).param("role","STUDENT").param("classId",schoolClass.id.toString()))
            .andExpect(status().isNotFound());
        mvc.perform(post("/admin/users/"+applicant.id+"/reject").with(user("admin")).with(csrf())).andExpect(status().isNotFound());
        assertThat(applicant.approvalStatus).isEqualTo(ApprovalStatus.PENDING);
    }
    @Test void schoolApprovalCannotAssignForeignClassTeacherOrSystemRole() {
        AppUser applicant = pending("pendinguser",otherClass.school.id);
        assertThatThrownBy(() -> users.approve("admin2",applicant.id,studentRole(schoolClass.id))).hasMessageContaining("вашей школе");
        assertThatThrownBy(() -> users.approve("admin2",applicant.id,new Forms.UserRole(Role.TEACHER,null,teacher.id))).hasMessageContaining("вашей школе");
        assertThatThrownBy(() -> users.approve("admin2",applicant.id,new Forms.UserRole(Role.SUPER_ADMIN,null,null))).hasMessageContaining("школьную роль");
        assertThatThrownBy(() -> users.changeRole("admin2",applicant.id,studentRole(otherClass.id))).hasMessageContaining("Сначала подтвердите");
        assertThat(applicant.approvalStatus).isEqualTo(ApprovalStatus.PENDING);
        users.approve("admin2",applicant.id,studentRole(otherClass.id));
        assertThat(applicant.schoolClass.id).isEqualTo(otherClass.id);
        assertThatThrownBy(() -> users.changeRole("admin2",applicant.id,studentRole(schoolClass.id))).isInstanceOf(Problem.class);
        assertThatThrownBy(() -> users.changeRole("admin2",applicant.id,new Forms.UserRole(Role.SUPER_ADMIN,null,null))).isInstanceOf(Problem.class);
    }
    @Test void teacherApprovalAndSchoolAdminApprovalRequireLocalRecords() {
        AppUser applicant = pending("pendinguser",otherClass.school.id);
        users.approve("admin2",applicant.id,new Forms.UserRole(Role.TEACHER,null,otherTeacher.id));
        assertThat(applicant.teacher.id).isEqualTo(otherTeacher.id); assertThat(applicant.schoolClass).isNull();
        Lesson own = lessons.save("admin2",null,otherLesson());
        assertThat(lessons.search(applicant,filter(null,null,null,null,"","date",true))).containsExactly(own);
        users.changeRole("admin2",applicant.id,new Forms.UserRole(Role.ADMIN,null,null));
        assertThat(applicant.teacher).isNull();
        users.reject("admin2",applicant.id);
        users.approve("admin2",applicant.id,new Forms.UserRole(Role.ADMIN,null,null));
        assertThat(applicant.approvalStatus).isEqualTo(ApprovalStatus.APPROVED);
    }
    @Test void approvalAndRejectionWebFormsValidateAndProtectAgainstCsrf() throws Exception {
        AppUser applicant = pending("pendinguser",schoolClass.school.id);
        String base = "/admin/users/"+applicant.id;
        mvc.perform(get(base+"/edit").with(user("admin"))).andExpect(status().isOk()).andExpect(content().string(containsString("Подтвердить принадлежность")));
        mvc.perform(post(base+"/approve").with(user("admin"))).andExpect(status().isForbidden());
        mvc.perform(post(base+"/approve").with(user("admin")).with(csrf())).andExpect(status().isOk()).andExpect(model().attributeHasErrors("form"));
        mvc.perform(post(base+"/approve").with(user("admin")).with(csrf()).param("role","STUDENT"))
            .andExpect(status().isOk()).andExpect(content().string(containsString("выберите класс")));
        mvc.perform(post(base+"/approve").with(user("admin")).with(csrf()).param("role","STUDENT").param("classId",schoolClass.id.toString()))
            .andExpect(redirectedUrl("/admin/users"));
        mvc.perform(post(base+"/approve").with(user("admin")).with(csrf()).param("role","STUDENT").param("classId",schoolClass.id.toString()))
            .andExpect(status().isOk()).andExpect(content().string(containsString("уже подтверждён")));
        mvc.perform(post(base+"/reject").with(user("admin")).with(csrf())).andExpect(redirectedUrl("/admin/users"));
        mvc.perform(post("/admin/users/-1/approve").with(user("admin")).with(csrf()).param("role","ADMIN")).andExpect(status().isNotFound());
    }
    @Test void eachSchoolKeepsItsLastApprovedAdminEvenWhenOthersExist() throws Exception {
        assertThatThrownBy(() -> users.reject("admin2",users.current("admin2").id)).hasMessageContaining("последнего администратора школы");
        assertThatThrownBy(() -> users.changeRole("admin2",users.current("admin2").id,studentRole(otherClass.id))).hasMessageContaining("последнего администратора школы");
        mvc.perform(post("/admin/users/"+users.current("admin").id+"/reject").with(user("admin")).with(csrf()))
            .andExpect(redirectedUrl("/admin/users")).andExpect(flash().attribute("error",containsString("последнего администратора")));
        assertThat(users.current("admin").approvalStatus).isEqualTo(ApprovalStatus.APPROVED);
    }
    @Test void scheduleSearchFiltersDirectoriesAndStatisticsAreSchoolScoped() throws Exception {
        Lesson own = lessons.save("admin2",null,otherLesson());
        assertThat(lessons.search(users.current("admin2"),new Forms.Filter(monday,"all",null,null,null,null,"","date",false))).containsExactly(own);
        assertThat(lessons.search(users.current("admin"),new Forms.Filter(monday,"all",null,null,null,null,"","date",false))).hasSize(15).doesNotContain(own);
        assertThat(lessons.search(users.current("admin"),filter(otherClass.id,null,null,null,"","date",false))).isEmpty();
        assertThat(directory.list("admin2",EntryKind.CLASS)).containsExactly(otherClass);
        assertThat(statistics.calculate("admin2",monday,monday.plusDays(6)).planned()).isEqualTo(1);
        assertThat(statistics.calculate("admin2",monday,monday.plusDays(6)).users()).isEqualTo(1);
        assertThat(statistics.calculate("admin",monday,monday.plusDays(6)).planned()).isEqualTo(15);
        var response = mvc.perform(get("/schedule").with(user("admin")).param("view","all").param("schoolId",otherClass.school.id.toString()))
            .andExpect(status().isOk()).andExpect(content().string(not(containsString("Предмет второй школы")))).andReturn();
        assertThat((List<?>) response.getModelAndView().getModel().get("classes")).noneMatch(otherClass::equals);
    }
    @ParameterizedTest @ValueSource(strings = {"class", "subject", "teacher", "room"})
    void cannotCreateLessonsUsingAnotherSchoolsDirectoryEntries(String field) {
        Forms.LessonData valid = otherLesson();
        var bad = new Forms.LessonData(valid.date(),valid.startTime(),valid.endTime(),
            field.equals("class") ? schoolClass.id : valid.classId(),field.equals("subject") ? subject.id : valid.subjectId(),
            field.equals("teacher") ? teacher.id : valid.teacherId(),field.equals("room") ? room.id : valid.roomId(),valid.status(),"");
        long count = lessonRepository.count();
        assertThatThrownBy(() -> lessons.save("admin2",null,bad)).hasMessageContaining("вашей школе");
        assertThat(lessonRepository.count()).isEqualTo(count);
    }
    @Test void foreignLessonIdsCannotBeReadEditedOrDeleted() throws Exception {
        Lesson foreign = lessons.save("admin2",null,otherLesson());
        assertThatThrownBy(() -> lessons.get("admin",foreign.id)).hasMessageContaining("вашей школе");
        assertThatThrownBy(() -> lessons.delete("admin",foreign.id)).hasMessageContaining("вашей школе");
        assertThatThrownBy(() -> lessons.save("admin",foreign.id,freeData())).hasMessageContaining("вашей школе");
        mvc.perform(get("/admin/lessons/"+foreign.id+"/edit").with(user("admin"))).andExpect(status().isNotFound());
        mvc.perform(post("/admin/lessons/"+foreign.id+"/delete").with(user("admin")).with(csrf())).andExpect(status().isNotFound());
        assertThat(lessons.get("admin2",foreign.id).note).isEqualTo("Вторая школа");
    }
    @Test void foreignDirectoryIdsCannotBeReadEditedOrDeleted() throws Exception {
        assertThatThrownBy(() -> directory.get("admin",otherRoom.id,EntryKind.ROOM)).hasMessageContaining("вашей школе");
        mvc.perform(get("/admin/directories/ROOM/"+otherRoom.id+"/edit").with(user("admin"))).andExpect(status().isNotFound());
        mvc.perform(post("/admin/directories/ROOM/"+otherRoom.id+"/delete").with(user("admin")).with(csrf())).andExpect(status().isNotFound());
        mvc.perform(post("/admin/directories/ROOM/save").with(user("admin")).with(csrf()).param("id",otherRoom.id.toString()).param("name","Подмена"))
            .andExpect(status().isNotFound());
        assertThat(directory.get("admin2",otherRoom.id,EntryKind.ROOM).name).isEqualTo("Кабинет второй школы");
    }
    @Test void schoolCreationIsAtomicAndOnlyAvailableToSystemAdmin() throws Exception {
        long count = schools.count();
        mvc.perform(get("/system/schools").with(user("admin").roles("SUPER_ADMIN"))).andExpect(status().isForbidden());
        mvc.perform(get("/system/schools").with(user("system"))).andExpect(status().isOk());
        mvc.perform(post("/system/schools").with(user("system")).with(csrf()).param("name","Школа №3")
            .param("username","school3admin").param("fullName","Администратор третьей школы").param("password","Password1!"))
            .andExpect(redirectedUrl("/system/schools"));
        assertThat(schools.count()).isEqualTo(count+1);
        AppUser admin = users.current("school3admin");
        assertThat(admin.school.name).isEqualTo("Школа №3"); assertThat(admin.role).isEqualTo(Role.ADMIN);
        assertThat(admin.approvalStatus).isEqualTo(ApprovalStatus.APPROVED);
        assertThat(users.list("school3admin")).containsExactly(admin);
        assertThatThrownBy(() -> schoolService.create("admin",new Forms.SchoolData("Чужая","anotheradmin","ФИО","Password1!"))).isInstanceOf(Problem.class);
    }
    @Test void systemAdminHasSeparateLoginAndDoesNotReadSchoolData() throws Exception {
        mvc.perform(formLogin().user("system").password("System123!")).andExpect(redirectedUrl("/system/schools"));
        mvc.perform(get("/schedule").with(user("system"))).andExpect(redirectedUrl("/system/schools"));
        mvc.perform(get("/approval").with(user("system"))).andExpect(redirectedUrl("/system/schools"));
        assertThatThrownBy(() -> lessons.search(users.current("system"),filter(null,null,null,null,"","date",false))).isInstanceOf(Problem.class);
        assertThatThrownBy(() -> users.approve("system",users.current("student").id,studentRole(schoolClass.id))).isInstanceOf(Problem.class);
        assertThatThrownBy(() -> access.systemAdmin("student")).isInstanceOf(Problem.class);
        assertThatThrownBy(() -> users.get("admin",users.current("system").id)).isInstanceOf(Problem.class);
    }
    @Test void schoolCreationFormsRejectInvalidDataAndDoNotEchoPasswords() throws Exception {
        mvc.perform(post("/system/schools").with(user("system")).with(csrf())).andExpect(status().isOk()).andExpect(model().attributeHasErrors("form"));
        mvc.perform(post("/system/schools").with(user("system")).with(csrf()).param("name","Школа №1")
            .param("username","otheradmin").param("fullName","ФИО").param("password","Password1!"))
            .andExpect(status().isOk()).andExpect(content().string(containsString("уже существует")))
            .andExpect(content().string(not(containsString("value=\"Password1!\""))));
        long count = schools.count();
        assertThatThrownBy(() -> schoolService.create("system",new Forms.SchoolData("школа №1","otheradmin","ФИО","Password1!"))).isInstanceOf(Problem.class);
        assertThatThrownBy(() -> schoolService.create("system",new Forms.SchoolData("Новая","admin","ФИО","Password1!"))).hasMessageContaining("логин уже занят");
        assertThatThrownBy(() -> schoolService.create("system",new Forms.SchoolData(" ","otheradmin","ФИО","Password1!"))).isInstanceOf(Problem.class);
        assertThatThrownBy(() -> schoolService.create("system",new Forms.SchoolData("x".repeat(151),"otheradmin","ФИО","Password1!"))).isInstanceOf(Problem.class);
        assertThat(schools.count()).isEqualTo(count);
    }
    @ParameterizedTest @NullAndEmptySource @ValueSource(strings = {" ", "x"})
    void registrationRequiresClassOrPosition(String requested) {
        assertThatThrownBy(() -> users.register(new Forms.Registration("newuser","ФИО",schoolClass.school.id,
            "x".equals(requested) ? "x".repeat(101) : requested,"Password1!","Password1!"))).isInstanceOf(Problem.class);
    }
    @Test void explicitBootstrapIsIdempotentAndProtectsExistingLogins() throws Exception {
        schoolService.bootstrap("different","Password1!");
        assertThat(userRepository.findByUsername("different")).isEmpty();
        userRepository.delete(users.current("system")); userRepository.flush();
        assertThatThrownBy(() -> schoolService.bootstrap("admin","Password1!")).hasMessageContaining("уже занят");
        schoolService.bootstrap("rootadmin","Password1!");
        assertThat(users.current("rootadmin").school).isNull();
        assertThat(users.current("rootadmin").role).isEqualTo(Role.SUPER_ADMIN);
        var config = new ru.fa.schedule.config.SecurityConfiguration();
        config.bootstrapAdmin(schoolService,"","").run();
        config.bootstrapAdmin(schoolService,"rootadmin","Password1!").run();
    }
}
