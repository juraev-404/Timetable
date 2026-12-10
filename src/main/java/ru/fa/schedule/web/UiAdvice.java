package ru.fa.schedule.web;

import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.*;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.servlet.resource.NoResourceFoundException;
import ru.fa.schedule.domain.*;
import ru.fa.schedule.service.*;
import java.security.Principal;
import java.util.UUID;

@ControllerAdvice
public class UiAdvice {
    private static final Logger log = LoggerFactory.getLogger(UiAdvice.class);
    private final UserService users;
    public UiAdvice(UserService users) { this.users = users; }
    @ModelAttribute
    public void navigation(Principal principal, Model model) {
        if (principal != null) {
            AppUser viewer = users.current(principal.getName());
            model.addAttribute("viewer", viewer);
            model.addAttribute("isSystemAdmin", viewer.role == Role.SUPER_ADMIN && viewer.approvalStatus == ApprovalStatus.APPROVED);
            model.addAttribute("canUseSchool", viewer.approvalStatus == ApprovalStatus.APPROVED && viewer.role != Role.SUPER_ADMIN);
            model.addAttribute("isAdmin", viewer.role == Role.ADMIN && viewer.approvalStatus == ApprovalStatus.APPROVED);
        }
    }
    @ExceptionHandler(Problem.class)
    public String problem(Problem error, HttpServletResponse response, Model model) {
        return page(error.status, error.getMessage(), response, model);
    }
    @ExceptionHandler({MethodArgumentTypeMismatchException.class, HttpMessageNotReadableException.class})
    public String badInput(Exception error, HttpServletResponse response, Model model) {
        return page(400, "Проверьте параметры запроса: дату, время и выбранные значения.", response, model);
    }
    @ExceptionHandler(NoResourceFoundException.class)
    public String missing(Exception error, HttpServletResponse response, Model model) {
        return page(404, "Страница не найдена", response, model);
    }
    @ExceptionHandler(AccessDeniedException.class)
    public String denied(Exception error, HttpServletResponse response, Model model) {
        return page(403, "Недостаточно прав для этого действия", response, model);
    }
    @ExceptionHandler(Exception.class)
    public String unexpected(Exception error, HttpServletResponse response, Model model) {
        String reference = UUID.randomUUID().toString().substring(0, 8);
        log.error("request.failed reference={}", reference, error);
        return page(500, "Не удалось выполнить операцию. Код обращения: " + reference, response, model);
    }
    private String page(int status, String message, HttpServletResponse response, Model model) {
        response.setStatus(status); model.addAttribute("code", status); model.addAttribute("message", message); return "problem";
    }
}
