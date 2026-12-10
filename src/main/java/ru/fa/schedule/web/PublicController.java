package ru.fa.schedule.web;

import jakarta.validation.Valid;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.*;
import ru.fa.schedule.domain.*;
import java.security.Principal;
import ru.fa.schedule.service.*;

@Controller
public class PublicController {
    private final UserService users;
    private final SchoolService schools;
    public PublicController(UserService users, SchoolService schools) { this.users = users; this.schools = schools; }
    @GetMapping("/") public String home() { return "redirect:/schedule"; }
    @GetMapping("/login") public String login() { return "login"; }
    @GetMapping("/about") public String about() { return "about"; }
    @GetMapping("/error/forbidden") public String forbidden(HttpServletResponse response, Model model) {
        response.setStatus(403); model.addAttribute("code", 403); model.addAttribute("message", "Действие недоступно для вашей роли"); return "problem";
    }
    @GetMapping("/register") public String register(Model model) {
        model.addAttribute("form", new Forms.Registration("", "", null, "", "", "")); return registrationPage(model);
    }
    @PostMapping("/register") public String register(@Valid @ModelAttribute("form") Forms.Registration form, BindingResult errors, Model model) {
        if (errors.hasErrors()) return registrationPage(model);
        try { users.register(form); }
        catch (Problem e) { model.addAttribute("error", e.getMessage()); return registrationPage(model); }
        return "redirect:/login?registered";
    }
    @GetMapping("/approval") public String approval(Principal principal) {
        AppUser viewer = users.current(principal.getName());
        if (viewer.approvalStatus == ApprovalStatus.APPROVED)
            return viewer.role == Role.SUPER_ADMIN ? "redirect:/system/schools" : "redirect:/schedule";
        return "approval";
    }
    private String registrationPage(Model model) { model.addAttribute("schools", schools.catalog()); return "register"; }
}
