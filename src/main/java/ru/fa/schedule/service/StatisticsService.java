package ru.fa.schedule.service;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import ru.fa.schedule.domain.*;
import ru.fa.schedule.repository.*;
import java.time.*;
import java.time.temporal.ChronoUnit;
import java.util.*;
import java.util.stream.Collectors;

@Service
@Transactional(readOnly = true)
public class StatisticsService {
    private final LessonRepository lessons;
    private final UserRepository users;
    private final DirectoryService directory;
    public StatisticsService(LessonRepository lessons, UserRepository users, DirectoryService directory) {
        this.lessons = lessons; this.users = users; this.directory = directory;
    }
    public record Workload(String teacher, long lessons, long minutes) {}
    public record Statistics(long users, long planned, long cancelled, long minutes,
                             long breaks, Double averageBreakMinutes, List<Workload> workload) {}
    private record ClassDay(Long classId, LocalDate date) {}
    public Statistics calculate(String actor, LocalDate from, LocalDate to) {
        AppUser admin = directory.requireAdmin(actor);
        if (to.isBefore(from) || ChronoUnit.DAYS.between(from, to) > 366) throw new Problem("Выберите период от 1 до 367 дней");
        List<Lesson> all = lessons.findBySchoolIdAndDateBetween(admin.school.id, from, to);
        List<Lesson> active = all.stream().filter(l -> l.status == LessonStatus.PLANNED).toList();
        List<Workload> workload = directory.list(actor, EntryKind.TEACHER).stream().map(t -> {
            List<Lesson> own = active.stream().filter(l -> l.teacher.id.equals(t.id)).toList();
            return new Workload(t.name, own.size(), own.stream().mapToLong(this::minutes).sum());
        }).toList();
        LongSummaryStatistics breaks = new LongSummaryStatistics();
        var days = active.stream().collect(Collectors.groupingBy(l -> new ClassDay(l.schoolClass.id, l.date)));
        for (List<Lesson> day : days.values()) {
            day.sort(Comparator.comparing(l -> l.startTime));
            for (int i = 1; i < day.size(); i++) {
                Lesson previous = day.get(i - 1), next = day.get(i);
                if (!previous.endTime.isAfter(next.startTime)) {
                    breaks.accept(ChronoUnit.MINUTES.between(previous.endTime, next.startTime));
                }
            }
        }
        return new Statistics(users.countBySchoolId(admin.school.id), active.size(), all.size() - active.size(),
            active.stream().mapToLong(this::minutes).sum(), breaks.getCount(),
            breaks.getCount() == 0 ? null : breaks.getAverage(), workload);
    }
    private long minutes(Lesson lesson) { return ChronoUnit.MINUTES.between(lesson.startTime, lesson.endTime); }
}
