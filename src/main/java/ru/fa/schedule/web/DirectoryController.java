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

@Controller
@RequestMapping("/admin/directories")
public class DirectoryController {
    private final DirectoryService directory;
    public DirectoryController(DirectoryService directory) { this.directory = directory; }
    @GetMapping public String index() { return "redirect:/admin/directories/CLASS"; }
    @GetMapping("/{kind}") public String list(@PathVariable EntryKind kind, Principal principal, Model model) {
        model.addAttribute("form", new Forms.Entry("", null, null)); return page(kind, null, principal.getName(), model);
    }
    @GetMapping("/{kind}/{id}/edit") public String edit(@PathVariable EntryKind kind, @PathVariable Long id, Principal principal, Model model) {
        DirectoryEntry entry = directory.get(principal.getName(), id, kind);
        model.addAttribute("form", new Forms.Entry(entry.name, entry.startTime, entry.endTime)); return page(kind, id, principal.getName(), model);
    }
    @PostMapping("/{kind}/save") public String save(@PathVariable EntryKind kind, @RequestParam(required = false) Long id,
        @Valid @ModelAttribute("form") Forms.Entry form, BindingResult errors, Principal principal, Model model, RedirectAttributes flash) {
        if (errors.hasErrors()) return page(kind, id, principal.getName(), model);
        try { directory.save(principal.getName(), kind, id, form); }
        catch (Problem e) { if (e.status != 400) throw e; model.addAttribute("error", e.getMessage()); return page(kind, id, principal.getName(), model); }
        flash.addFlashAttribute("success", "Запись сохранена"); return "redirect:/admin/directories/" + kind;
    }
    @PostMapping("/{kind}/{id}/delete") public String delete(@PathVariable EntryKind kind, @PathVariable Long id,
        Principal principal, RedirectAttributes flash) {
        try { directory.delete(principal.getName(), kind, id); flash.addFlashAttribute("success", "Запись удалена"); }
        catch (Problem e) { if (e.status != 400) throw e; flash.addFlashAttribute("error", e.getMessage()); }
        return "redirect:/admin/directories/" + kind;
    }
    private String page(EntryKind kind, Long id, String actor, Model model) {
        model.addAttribute("kind", kind); model.addAttribute("kinds", EntryKind.values()); model.addAttribute("id", id);
        model.addAttribute("entries", directory.list(actor, kind)); return "directories";
    }
}
