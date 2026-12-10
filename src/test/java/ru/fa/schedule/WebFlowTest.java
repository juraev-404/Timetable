package ru.fa.schedule;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.*;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import ru.fa.schedule.domain.*;
import ru.fa.schedule.service.Forms;
import java.time.*;
import java.util.List;
import static org.assertj.core.api.Assertions.*;
import static org.hamcrest.Matchers.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestBuilders.formLogin;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class WebFlowTest extends IntegrationTestBase {
    @Test void authenticationRedirectAndLoginFailureAndLogout() throws Exception {
        mvc.perform(get("/schedule")).andExpect(status().is3xxRedirection()).andExpect(redirectedUrl("/login"));
        mvc.perform(get("/login")).andExpect(status().isOk()).andExpect(content().string(containsString("Войти в систему")));
        mvc.perform(formLogin().user("admin").password("wrong")).andExpect(redirectedUrl("/login?error"));
        var result = mvc.perform(formLogin().user("ADMIN").password("Admin123!")).andExpect(redirectedUrl("/schedule")).andReturn();
        var session = (MockHttpSession) result.getRequest().getSession(false);
        mvc.perform(get("/schedule").session(session)).andExpect(status().isOk());
        mvc.perform(post("/logout").session(session).with(csrf())).andExpect(redirectedUrl("/login?logout"));
    }
    @ParameterizedTest @ValueSource(strings = {"/", "/schedule", "/about", "/admin/directories", "/admin/directories/CLASS", "/admin/directories/SLOT", "/admin/users", "/admin/statistics", "/admin/lessons/new"})
    void rendersAdminPagesAndRedirects(String path) throws Exception {
        mvc.perform(get(path).with(user("admin"))).andExpect(status().is(path.equals("/") || path.equals("/admin/directories") ? 302 : 200));
    }
    @ParameterizedTest @ValueSource(strings = {"/admin/lessons/new", "/admin/users", "/admin/directories/CLASS", "/admin/statistics"})
    void studentCannotOpenAdminPagesEvenWithForgedSessionAuthority(String path) throws Exception {
        mvc.perform(get(path).with(user("student").roles("ADMIN"))).andExpect(status().isForbidden());
    }
    @Test void csrfRequiredForMutationsAndLogout() throws Exception {
        mvc.perform(post("/admin/lessons/1/delete").with(user("admin"))).andExpect(status().isForbidden());
        mvc.perform(post("/register").param("username","newstudent")).andExpect(status().isForbidden());
        mvc.perform(post("/logout").with(user("admin"))).andExpect(status().isForbidden());
    }
    @Test void registrationValidatesAndNeverLetsClientChooseRole() throws Exception {
        mvc.perform(get("/register")).andExpect(status().isOk());
        mvc.perform(post("/register").with(csrf()).param("username","!")).andExpect(status().isOk()).andExpect(model().attributeHasErrors("form"));
        mvc.perform(registration("newstudent","Password1!","bad")).andExpect(status().isOk()).andExpect(content().string(containsString("Пароли не совпадают")));
        mvc.perform(registration("newstudent","Password1!","Password1!").param("role","ADMIN"))
            .andExpect(redirectedUrl("/login?registered"));
        assertThat(users.current("newstudent").role).isEqualTo(Role.STUDENT);
        mvc.perform(registration("newstudent","Password1!","Password1!")).andExpect(status().isOk()).andExpect(content().string(containsString("логин уже занят")));
    }
    MockHttpServletRequestBuilder registration(String login, String pass, String confirm) {
        return post("/register").with(csrf()).param("username",login).param("fullName","Новый ученик")
            .param("schoolId",schoolClass.school.id.toString()).param("requestedClass","7А").param("password",pass).param("confirmPassword",confirm);
    }
    @Test void classIsolationAndTeacherOwnScheduleAreEnforced() throws Exception {
        var studentResult = mvc.perform(get("/schedule").with(user("student")).param("classId",secondClass.id.toString()))
            .andExpect(status().isOk()).andReturn();
        assertThat((List<?>) studentResult.getModelAndView().getModel().get("lessons")).isEmpty();
        mvc.perform(get("/schedule").with(user("teacher")).param("mine","true").param("view","day").param("date",monday.toString()))
            .andExpect(status().isOk()).andExpect(content().string(containsString("Только мои занятия")));
    }
    @Test void lessonCreateEditCancelAndDeleteThroughMvc() throws Exception {
        mvc.perform(lessonPost(freeData())).andExpect(status().is3xxRedirection()).andExpect(flash().attribute("success","Урок сохранён"));
        Lesson added = lessonRepository.findByDate(monday.plusDays(5)).getFirst();
        mvc.perform(get("/admin/lessons/"+added.id+"/edit").with(user("admin"))).andExpect(status().isOk());
        var f = freeData();
        var cancelled = new Forms.LessonData(f.date(),f.startTime(),f.endTime(),f.classId(),f.subjectId(),f.teacherId(),f.roomId(),LessonStatus.CANCELLED,"Отмена");
        mvc.perform(lessonPost(cancelled).param("id",added.id.toString())).andExpect(status().is3xxRedirection());
        assertThat(lessons.get("admin", added.id).status).isEqualTo(LessonStatus.CANCELLED);
        mvc.perform(post("/admin/lessons/"+added.id+"/delete").with(user("admin")).with(csrf())).andExpect(redirectedUrl("/schedule"));
        assertThat(lessonRepository.findById(added.id)).isEmpty();
    }
    MockHttpServletRequestBuilder lessonPost(Forms.LessonData f) {
        return post("/admin/lessons/save").with(user("admin")).with(csrf()).param("date",f.date().toString())
            .param("startTime",f.startTime().toString()).param("endTime",f.endTime().toString()).param("classId",f.classId().toString())
            .param("subjectId",f.subjectId().toString()).param("teacherId",f.teacherId().toString()).param("roomId",f.roomId().toString())
            .param("status",f.status().name()).param("note",f.note());
    }
    @Test void lessonFormsHandleValidationConflictAndMissingId() throws Exception {
        mvc.perform(post("/admin/lessons/save").with(user("admin")).with(csrf()))
            .andExpect(status().isOk()).andExpect(model().attributeHasErrors("form"));
        Lesson l = existing();
        mvc.perform(lessonPost(lessons.form("admin", l.id))).andExpect(status().isOk()).andExpect(content().string(containsString("Конфликт расписания")))
            .andExpect(htmlDateValue(l.date));
        mvc.perform(lessonPost(freeData()).param("id","-1")).andExpect(status().isNotFound());
        mvc.perform(get("/admin/lessons/-1/edit").with(user("admin"))).andExpect(status().isNotFound());
    }
    @Test void htmlDateFieldsUseIsoFormatWithRussianLocale() throws Exception {
        mvc.perform(get("/admin/lessons/new").with(user("admin"))).andExpect(status().isOk())
            .andExpect(htmlDateValue(LocalDate.now()));
        Lesson first = existing();
        mvc.perform(get("/admin/lessons/"+first.id+"/edit").with(user("admin"))).andExpect(status().isOk())
            .andExpect(htmlDateValue(first.date));
    }
    private org.springframework.test.web.servlet.ResultMatcher htmlDateValue(LocalDate expected) {
        return result -> assertThat(result.getResponse().getContentAsString())
            .containsPattern("<input\\b(?=[^>]*name=\"date\")(?=[^>]*value=\"" + expected + "\")[^>]*>");
    }
    @ParameterizedTest @EnumSource(EntryKind.class)
    void directoryCrudThroughMvc(EntryKind kind) throws Exception {
        String base = "/admin/directories/"+kind;
        mvc.perform(post(base+"/save").with(user("admin")).with(csrf()).param("name","Тестовая запись").param("startTime","08:00").param("endTime","08:45"))
            .andExpect(redirectedUrl(base));
        DirectoryEntry added = find(kind,"Тестовая запись");
        mvc.perform(get(base+"/"+added.id+"/edit").with(user("admin"))).andExpect(status().isOk());
        mvc.perform(post(base+"/save").with(user("admin")).with(csrf()).param("id",added.id.toString()).param("name","Изменённая запись").param("startTime","08:00").param("endTime","08:45"))
            .andExpect(redirectedUrl(base));
        assertThat(directory.get("admin", added.id,kind).name).isEqualTo("Изменённая запись");
        mvc.perform(post(base+"/"+added.id+"/delete").with(user("admin")).with(csrf())).andExpect(redirectedUrl(base));
        assertThat(entries.findById(added.id)).isEmpty();
    }
    @Test void directoryFormsHandleErrorsAndEscapeUserContent() throws Exception {
        mvc.perform(post("/admin/directories/CLASS/save").with(user("admin")).with(csrf()).param("name"," "))
            .andExpect(status().isOk()).andExpect(model().attributeHasErrors("form"));
        mvc.perform(post("/admin/directories/CLASS/save").with(user("admin")).with(csrf()).param("name","7А"))
            .andExpect(status().isOk()).andExpect(content().string(containsString("уже существует")));
        mvc.perform(post("/admin/directories/CLASS/"+schoolClass.id+"/delete").with(user("admin")).with(csrf()))
            .andExpect(status().is3xxRedirection()).andExpect(flash().attribute("error",containsString("используется")));
        mvc.perform(post("/admin/directories/CLASS/-1/delete").with(user("admin")).with(csrf())).andExpect(status().isNotFound());
        mvc.perform(post("/admin/directories/CLASS/save").with(user("admin")).with(csrf()).param("id","-1").param("name","Не существует"))
            .andExpect(status().isNotFound());
        directory.save("admin",EntryKind.ROOM,null,new Forms.Entry("<script>alert(1)</script>",null,null));
        mvc.perform(get("/admin/directories/ROOM").with(user("admin"))).andExpect(status().isOk())
            .andExpect(content().string(not(containsString("<script>alert(1)</script>"))))
            .andExpect(content().string(containsString("&lt;script&gt;")));
    }
    @Test void roleFormsValidateAndPromoteUsers() throws Exception {
        Long studentId = users.current("student").id;
        mvc.perform(get("/admin/users/"+studentId+"/edit").with(user("admin"))).andExpect(status().isOk());
        mvc.perform(get("/admin/users/"+users.current("teacher").id+"/edit").with(user("admin"))).andExpect(status().isOk());
        mvc.perform(get("/admin/users/"+users.current("admin").id+"/edit").with(user("admin"))).andExpect(status().isOk());
        mvc.perform(post("/admin/users/"+studentId+"/save").with(user("admin")).with(csrf()))
            .andExpect(status().isOk()).andExpect(model().attributeHasErrors("form"));
        mvc.perform(post("/admin/users/"+studentId+"/save").with(user("admin")).with(csrf()).param("role","TEACHER"))
            .andExpect(status().isOk()).andExpect(content().string(containsString("справочнике учителей")));
        mvc.perform(post("/admin/users/"+studentId+"/save").with(user("admin")).with(csrf()).param("role","TEACHER").param("teacherId",teacher.id.toString()))
            .andExpect(redirectedUrl("/admin/users"));
        assertThat(users.get("admin", studentId).role).isEqualTo(Role.TEACHER);
        mvc.perform(post("/admin/users/-1/save").with(user("admin")).with(csrf()).param("role","ADMIN")).andExpect(status().isNotFound());
    }
    @Test void demotionRevokesAdminRoutesImmediatelyAndRedirectsSelf() throws Exception {
        users.changeRole("admin",users.current("student").id,new Forms.UserRole(Role.ADMIN,null,null));
        mvc.perform(post("/admin/users/"+users.current("admin").id+"/save").with(user("admin")).with(csrf()).param("role","STUDENT").param("classId",schoolClass.id.toString()))
            .andExpect(redirectedUrl("/schedule"));
        mvc.perform(get("/admin/users").with(user("admin").roles("ADMIN"))).andExpect(status().isForbidden());
    }
    @Test void missingAccountCannotUseAdminRoutes() throws Exception {
        mvc.perform(get("/admin/users").with(user("deleted"))).andExpect(status().isForbidden());
    }
    @Test void statisticsDatesAndErrorPagesAreHandled() throws Exception {
        mvc.perform(get("/admin/statistics").with(user("admin")).param("from",monday.toString()).param("to",monday.plusDays(6).toString()))
            .andExpect(status().isOk()).andExpect(content().string(containsString("675")));
        mvc.perform(get("/admin/statistics").with(user("admin")).param("from",monday.toString()).param("to",monday.minusDays(1).toString())).andExpect(status().isBadRequest());
        mvc.perform(get("/schedule").with(user("admin")).param("date","not-a-date")).andExpect(status().isBadRequest());
        mvc.perform(get("/nothing-here").with(user("student"))).andExpect(status().isNotFound());
        mvc.perform(get("/error/forbidden").with(user("student"))).andExpect(status().isForbidden());
    }
}
