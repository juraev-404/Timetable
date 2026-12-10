package ru.fa.schedule.web;

import jakarta.validation.Valid;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import ru.fa.schedule.domain.*;
import ru.fa.schedule.service.*;
import java.security.Principal;
import java.util.List;

@Controller
@RequestMapping("/admin/users")
public class UserController {
    private final UserService users;
    private final DirectoryService directory;
    public UserController(UserService users, DirectoryService directory) { this.users = users; this.directory = directory; }
    @GetMapping public String list(Principal principal, Model model) {
        model.addAttribute("users", users.list(principal.getName())); return "users";
    }
    @GetMapping("/{id}/edit") public String edit(@PathVariable Long id, Principal principal, Model model) {
        AppUser user = users.get(principal.getName(), id);
        model.addAttribute("form", new Forms.UserRole(user.role, user.schoolClass == null ? null : user.schoolClass.id, user.teacher == null ? null : user.teacher.id));
        return page(principal.getName(), id, model);
    }
    @PostMapping("/{id}/save") public String save(@PathVariable Long id, @Valid @ModelAttribute("form") Forms.UserRole form,
        BindingResult errors, Principal principal, Model model, RedirectAttributes flash) {
        if (errors.hasErrors()) return page(principal.getName(), id, model);
        try { users.changeRole(principal.getName(), id, form); }
        catch (Problem e) { if (e.status != 400) throw e; model.addAttribute("error", e.getMessage()); return page(principal.getName(), id, model); }
        flash.addFlashAttribute("success", "Права пользователя обновлены");
        return users.current(principal.getName()).role == Role.ADMIN ? "redirect:/admin/users" : "redirect:/schedule";
    }
    @PostMapping("/{id}/approve") public String approve(@PathVariable Long id, @Valid @ModelAttribute("form") Forms.UserRole form,
        BindingResult errors, Principal principal, Model model, RedirectAttributes flash) {
        if (errors.hasErrors()) return page(principal.getName(), id, model);
        try { users.approve(principal.getName(), id, form); }
        catch (Problem e) { if (e.status != 400) throw e; model.addAttribute("error", e.getMessage()); return page(principal.getName(), id, model); }
        flash.addFlashAttribute("success", "Принадлежность к школе подтверждена. Доступ открыт.");
        return "redirect:/admin/users";
    }
    @PostMapping("/{id}/reject") public String reject(@PathVariable Long id, Principal principal, RedirectAttributes flash) {
        try { users.reject(principal.getName(), id); flash.addFlashAttribute("success", "Доступ к школе отклонён"); }
        catch (Problem e) { if (e.status != 400) throw e; flash.addFlashAttribute("error", e.getMessage()); }
        return "redirect:/admin/users";
    }
    private String page(String actor, Long id, Model model) {
        model.addAttribute("editedUser", users.get(actor, id));
        model.addAttribute("roles", List.of(Role.STUDENT, Role.TEACHER, Role.ADMIN));
        model.addAttribute("classes", directory.list(actor, EntryKind.CLASS));
        model.addAttribute("teachers", directory.list(actor, EntryKind.TEACHER));
        return "user-form";
    }
}
