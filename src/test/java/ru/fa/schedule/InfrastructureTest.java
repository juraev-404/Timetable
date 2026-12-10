package ru.fa.schedule;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.ui.ExtendedModelMap;
import ru.fa.schedule.config.DemoData;
import ru.fa.schedule.web.UiAdvice;
import static org.assertj.core.api.Assertions.*;

class InfrastructureTest extends IntegrationTestBase {
    @Autowired DemoData demo;
    @Autowired PasswordEncoder encoder;
    @Autowired UiAdvice advice;
    @Test void demoInitializationIsExplicitAndIdempotent() {
        demo.run();
        new DemoData(false,entries,userRepository,lessonRepository,lock,encoder,schools,schoolService).run();
        assertThat(userRepository.count()).isEqualTo(5); assertThat(lessonRepository.count()).isEqualTo(15);
    }
    @Test void unexpectedErrorsDoNotLeakTechnicalDetails() {
        var response = new MockHttpServletResponse(); var model = new ExtendedModelMap();
        assertThat(advice.unexpected(new IllegalStateException("jdbc secret-password"),response,model)).isEqualTo("problem");
        assertThat(response.getStatus()).isEqualTo(500);
        assertThat(model.get("message").toString()).contains("Код обращения").doesNotContain("jdbc","secret-password");
    }
    @Test void deniedHandlerGivesUseful403() {
        var response = new MockHttpServletResponse(); var model = new ExtendedModelMap();
        assertThat(advice.denied(new AccessDeniedException("internal"),response,model)).isEqualTo("problem");
        assertThat(response.getStatus()).isEqualTo(403); assertThat(model.get("message").toString()).doesNotContain("internal");
    }
}
