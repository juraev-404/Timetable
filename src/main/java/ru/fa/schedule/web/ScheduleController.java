package ru.fa.schedule.web;

import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import ru.fa.schedule.domain.*;
import ru.fa.schedule.service.*;
import java.security.Principal;
import java.time.LocalDate;

@Controller
public class ScheduleController {
    private final LessonService lessons;
    private final UserService users;
    private final DirectoryService directory;
    public ScheduleController(LessonService lessons, UserService users, DirectoryService directory) {
        this.lessons = lessons; this.users = users; this.directory = directory;
    }
    @GetMapping("/schedule")
    public String schedule(@RequestParam(required = false) LocalDate date, @RequestParam(defaultValue = "week") String view,
        @RequestParam(required = false) Long classId, @RequestParam(required = false) Long teacherId,
        @RequestParam(required = false) Long subjectId, @RequestParam(required = false) Long roomId,
        @RequestParam(defaultValue = "") String q, @RequestParam(defaultValue = "date") String sort,
        @RequestParam(required = false) Boolean mine, @RequestParam(name = "_mine", required = false) String mineMarker,
        Principal principal, Model model) {
        AppUser viewer = users.current(principal.getName());
        boolean ownLessons = mine != null ? mine : viewer.role == Role.TEACHER && mineMarker == null;
        var filter = new Forms.Filter(date == null ? LocalDate.now() : date, view, classId, teacherId, subjectId, roomId, q, sort, ownLessons);
        model.addAttribute("filter", filter);
        model.addAttribute("lessons", lessons.search(viewer, filter));
        model.addAttribute("from", filter.from()); model.addAttribute("to", filter.to());
        model.addAttribute("previous", filter.date().minusDays("day".equals(view) ? 1 : 7));
        model.addAttribute("next", filter.date().plusDays("day".equals(view) ? 1 : 7));
        choices(model, directory, principal.getName());
        return "schedule";
    }
    public static void choices(Model model, DirectoryService directory, String actor) {
        model.addAttribute("classes", directory.list(actor, EntryKind.CLASS));
        model.addAttribute("teachers", directory.list(actor, EntryKind.TEACHER));
        model.addAttribute("subjects", directory.list(actor, EntryKind.SUBJECT));
        model.addAttribute("rooms", directory.list(actor, EntryKind.ROOM));
        model.addAttribute("slots", directory.list(actor, EntryKind.SLOT));
    }
}
