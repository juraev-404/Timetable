package ru.fa.schedule.service;

import org.slf4j.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import ru.fa.schedule.domain.*;
import ru.fa.schedule.repository.*;
import java.time.*;
import java.util.*;

@Service
@Transactional(readOnly = true)
public class LessonService {
    private static final Logger log = LoggerFactory.getLogger(LessonService.class);
    private final LessonRepository lessons;
    private final DirectoryService directory;
    private final LockRepository lock;
    private final AccessService access;
    public LessonService(LessonRepository lessons, DirectoryService directory, LockRepository lock, AccessService access) {
        this.lessons = lessons; this.directory = directory; this.lock = lock; this.access = access;
    }
    public Lesson get(String actor, Long id) {
        AppUser viewer = access.admin(actor);
        Lesson lesson = lessons.findById(id).orElseThrow(() -> new Problem(404, "Урок не найден"));
        access.sameSchool(viewer.school, lesson.school);
        return lesson;
    }
    public List<Lesson> search(AppUser viewer, Forms.Filter filter) {
        viewer = access.member(viewer.username);
        final AppUser member = viewer;
        String query = filter.q() == null ? "" : filter.q().strip().toLowerCase(Locale.ROOT);
        if (query.length() > 100) throw new Problem("Поисковый запрос: не более 100 символов");
        var candidates = filter.allDates() ? lessons.findBySchoolId(viewer.school.id) : lessons.findBySchoolIdAndDateBetween(viewer.school.id, filter.from(), filter.to());
        return candidates.stream()
            .filter(l -> member.role != Role.STUDENT || (member.schoolClass != null && l.schoolClass.id.equals(member.schoolClass.id)))
            .filter(l -> !filter.mine() || member.role != Role.TEACHER || (member.teacher != null && l.teacher.id.equals(member.teacher.id)))
            .filter(l -> matches(filter.classId(), l.schoolClass) && matches(filter.teacherId(), l.teacher)
                && matches(filter.subjectId(), l.subject) && matches(filter.roomId(), l.room))
            .filter(l -> (l.schoolClass.name + " " + l.subject.name + " " + l.teacher.name + " " + l.room.name).toLowerCase(Locale.ROOT).contains(query))
            .sorted(comparator(filter.sort()).thenComparing(l -> l.date).thenComparing(l -> l.startTime).thenComparing(l -> l.id))
            .toList();
    }
    private boolean matches(Long id, DirectoryEntry entry) { return id == null || entry.id.equals(id); }
    private Comparator<Lesson> comparator(String sort) {
        return switch (sort == null ? "date" : sort) {
            case "time" -> Comparator.comparing(l -> l.startTime);
            case "class" -> Comparator.comparing(l -> l.schoolClass.name);
            case "subject" -> Comparator.comparing(l -> l.subject.name);
            case "teacher" -> Comparator.comparing(l -> l.teacher.name);
            default -> Comparator.comparing(l -> l.date);
        };
    }
    @Transactional
    public Lesson save(String actor, Long id, Forms.LessonData form) {
        lock.acquire();
        AppUser admin = directory.requireAdmin(actor);
        if (!form.startTime().isBefore(form.endTime())) throw new Problem("Начало урока должно быть раньше окончания");
        if (form.startTime().getSecond() != 0 || form.endTime().getSecond() != 0) throw new Problem("Время задаётся с точностью до минуты");
        if (form.note() != null && form.note().length() > 300) throw new Problem("Примечание: не более 300 символов");
        // Сначала проверяем кандидат, не изменяя управляемую Hibernate сущность до проверки конфликтов.
        Lesson candidate = new Lesson();
        candidate.school = admin.school;
        candidate.id = id; candidate.date = form.date(); candidate.startTime = form.startTime(); candidate.endTime = form.endTime();
        candidate.schoolClass = directory.get(actor, form.classId(), EntryKind.CLASS);
        candidate.subject = directory.get(actor, form.subjectId(), EntryKind.SUBJECT);
        candidate.teacher = directory.get(actor, form.teacherId(), EntryKind.TEACHER);
        candidate.room = directory.get(actor, form.roomId(), EntryKind.ROOM);
        candidate.status = form.status(); candidate.note = form.note() == null ? "" : form.note().strip();
        if (candidate.status != LessonStatus.CANCELLED) {
            for (Lesson existing : lessons.findBySchoolIdAndDate(admin.school.id, candidate.date)) {
                if (Objects.equals(existing.id, id) || existing.status == LessonStatus.CANCELLED) continue;
                if (candidate.startTime.isBefore(existing.endTime) && candidate.endTime.isAfter(existing.startTime)) {
                    String reason = conflictReason(candidate, existing);
                    if (reason != null) {
                        log.warn("lesson.conflict actor={} existing={} reason={}", actor, existing.id, reason);
                        throw new Problem("Конфликт расписания: " + reason + " (урок №" + existing.id + ")");
                    }
                }
            }
        }
        Lesson target = id == null ? new Lesson() : get(actor, id);
        target.school = candidate.school; target.date = candidate.date; target.startTime = candidate.startTime; target.endTime = candidate.endTime;
        target.schoolClass = candidate.schoolClass; target.subject = candidate.subject;
        target.teacher = candidate.teacher; target.room = candidate.room; target.status = candidate.status; target.note = candidate.note;
        Lesson saved = lessons.save(target);
        log.info("lesson.saved actor={} id={} date={} status={}", actor, saved.id, saved.date, saved.status);
        return saved;
    }
    private String conflictReason(Lesson a, Lesson b) {
        if (a.schoolClass.id.equals(b.schoolClass.id)) return "класс уже занят";
        if (a.teacher.id.equals(b.teacher.id)) return "учитель уже занят";
        if (a.room.id.equals(b.room.id)) return "кабинет уже занят";
        return null;
    }
    @Transactional
    public void delete(String actor, Long id) {
        lock.acquire(); directory.requireAdmin(actor);
        lessons.delete(get(actor, id));
        log.info("lesson.deleted actor={} id={}", actor, id);
    }
    public Forms.LessonData form(String actor, Long id) {
        Lesson l = get(actor, id);
        return new Forms.LessonData(l.date, l.startTime, l.endTime, l.schoolClass.id, l.subject.id, l.teacher.id, l.room.id, l.status, l.note);
    }
}
