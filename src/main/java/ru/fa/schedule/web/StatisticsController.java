package ru.fa.schedule.web;

import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import ru.fa.schedule.service.StatisticsService;
import java.security.Principal;
import java.time.*;

@Controller
public class StatisticsController {
    private final StatisticsService statistics;
    public StatisticsController(StatisticsService statistics) { this.statistics = statistics; }
    @GetMapping("/admin/statistics") public String statistics(@RequestParam(required = false) LocalDate from,
        @RequestParam(required = false) LocalDate to, Principal principal, Model model) {
        LocalDate start = from == null ? LocalDate.now().with(DayOfWeek.MONDAY) : from;
        LocalDate end = to == null ? start.plusDays(6) : to;
        model.addAttribute("from", start); model.addAttribute("to", end);
        model.addAttribute("stats", statistics.calculate(principal.getName(), start, end)); return "statistics";
    }
}
