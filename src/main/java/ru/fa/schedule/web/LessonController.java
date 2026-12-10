package ru.fa.schedule.web;

import jakarta.validation.Valid;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import ru.fa.schedule.domain.LessonStatus;
import ru.fa.schedule.service.*;
import java.security.Principal;

@Controller
@RequestMapping("/admin/lessons")
public class LessonController {
    private final LessonService lessons;
    private final DirectoryService directory;
    public LessonController(LessonService lessons, DirectoryService directory) { this.lessons = lessons; this.directory = directory; }
    @GetMapping("/new") public String create(Principal principal, Model model) {
        model.addAttribute("form", Forms.LessonData.blank()); return page(null, principal.getName(), model);
    }
    @GetMapping("/{id}/edit") public String edit(@PathVariable Long id, Principal principal, Model model) {
        model.addAttribute("form", lessons.form(principal.getName(), id)); return page(id, principal.getName(), model);
    }
    @PostMapping("/save") public String save(@RequestParam(required = false) Long id, @Valid @ModelAttribute("form") Forms.LessonData form,
        BindingResult errors, Principal principal, Model model, RedirectAttributes flash) {
        if (errors.hasErrors()) return page(id, principal.getName(), model);
        try { lessons.save(principal.getName(), id, form); }
        catch (Problem e) { if (e.status != 400) throw e; model.addAttribute("error", e.getMessage()); return page(id, principal.getName(), model); }
        flash.addFlashAttribute("success", "Урок сохранён");
        return "redirect:/schedule?date=" + form.date();
    }
    @PostMapping("/{id}/delete") public String delete(@PathVariable Long id, Principal principal, RedirectAttributes flash) {
        lessons.delete(principal.getName(), id); flash.addFlashAttribute("success", "Урок удалён"); return "redirect:/schedule";
    }
    private String page(Long id, String actor, Model model) {
        model.addAttribute("id", id); model.addAttribute("statuses", LessonStatus.values());
        ScheduleController.choices(model, directory, actor); return "lesson-form";
    }
}
