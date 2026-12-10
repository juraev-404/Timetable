package ru.fa.schedule;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import ru.fa.schedule.domain.Lesson;
import ru.fa.schedule.service.Forms;
import java.util.List;
import static org.assertj.core.api.Assertions.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class TeacherScheduleTest extends IntegrationTestBase {
    @Test void teacherSeesOnlyOwnLessonsByDefaultAndCheckboxIsChecked() throws Exception {
        var result = mvc.perform(get("/schedule").with(user("teacher")).param("date",monday.toString()))
            .andExpect(status().isOk()).andReturn();
        Forms.Filter filter = (Forms.Filter) result.getModelAndView().getModel().get("filter");
        assertThat(filter.mine()).isTrue();
        assertThat((List<?>) result.getModelAndView().getModel().get("lessons"))
            .hasSize(10).allMatch(l -> ((Lesson) l).teacher.id.equals(teacher.id));
        assertThat(result.getResponse().getContentAsString())
            .containsPattern("<input\\b(?=[^>]*type=\"checkbox\")(?=[^>]*name=\"mine\")(?=[^>]*checked)[^>]*>");
    }
    @Test void uncheckedCheckboxOpensWholeSchoolWithoutJavascript() throws Exception {
        var result = mvc.perform(get("/schedule").with(user("teacher")).param("date",monday.toString()).param("_mine","on"))
            .andExpect(status().isOk()).andReturn();
        assertThat(((Forms.Filter) result.getModelAndView().getModel().get("filter")).mine()).isFalse();
        assertThat((List<?>) result.getModelAndView().getModel().get("lessons")).hasSize(15);
        assertThat(result.getResponse().getContentAsString()).contains("mine=false")
            .containsPattern("<input\\b(?=[^>]*type=\"hidden\")(?=[^>]*name=\"mine\")(?=[^>]*value=\"false\")[^>]*>");
    }
    @ParameterizedTest @CsvSource({"true,10", "false,15"})
    void explicitSelectionSurvivesNavigationAndSearch(boolean mine, int expected) throws Exception {
        var result = mvc.perform(get("/schedule").with(user("teacher")).param("view","all")
                .param("q","").param("mine",Boolean.toString(mine)).param("_mine","on"))
            .andExpect(status().isOk()).andReturn();
        assertThat(((Forms.Filter) result.getModelAndView().getModel().get("filter")).mine()).isEqualTo(mine);
        assertThat((List<?>) result.getModelAndView().getModel().get("lessons")).hasSize(expected);
        assertThat(result.getResponse().getContentAsString())
            .containsPattern("<input\\b(?=[^>]*type=\"hidden\")(?=[^>]*name=\"mine\")(?=[^>]*value=\"" + mine + "\")[^>]*>");
    }
    @ParameterizedTest @CsvSource({"admin,15", "student,10"})
    void otherRolesKeepTheirExistingDefault(String login, int expected) throws Exception {
        var result = mvc.perform(get("/schedule").with(user(login)).param("date",monday.toString()))
            .andExpect(status().isOk()).andReturn();
        assertThat(((Forms.Filter) result.getModelAndView().getModel().get("filter")).mine()).isFalse();
        assertThat((List<?>) result.getModelAndView().getModel().get("lessons")).hasSize(expected);
    }
}
