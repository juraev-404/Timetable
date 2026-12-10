package ru.fa.schedule.web;

import jakarta.validation.Valid;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import ru.fa.schedule.service.*;
import java.security.Principal;

@Controller
@RequestMapping("/system/schools")
public class SchoolController {
    private final SchoolService schools;
    public SchoolController(SchoolService schools) { this.schools = schools; }
    @GetMapping public String list(Principal principal, Model model) {
        model.addAttribute("form", new Forms.SchoolData("", "", "", ""));
        return page(principal.getName(), model);
    }
    @PostMapping public String create(@Valid @ModelAttribute("form") Forms.SchoolData form,
        BindingResult errors, Principal principal, Model model, RedirectAttributes flash) {
        if (errors.hasErrors()) return page(principal.getName(), model);
        try { schools.create(principal.getName(), form); }
        catch (Problem e) { if (e.status != 400) throw e; model.addAttribute("error", e.getMessage()); return page(principal.getName(), model); }
        flash.addFlashAttribute("success", "Школа и её первый администратор созданы");
        return "redirect:/system/schools";
    }
    private String page(String actor, Model model) { model.addAttribute("schools", schools.list(actor)); return "schools"; }
}
