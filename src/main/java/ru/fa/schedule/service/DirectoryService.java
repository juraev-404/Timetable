package ru.fa.schedule.service;

import org.slf4j.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import ru.fa.schedule.domain.*;
import ru.fa.schedule.repository.*;
import java.util.List;
import java.util.Objects;

@Service
@Transactional(readOnly = true)
public class DirectoryService {
    private static final Logger log = LoggerFactory.getLogger(DirectoryService.class);
    private final DirectoryRepository entries;
    private final LessonRepository lessons;
    private final UserRepository users;
    private final LockRepository lock;
    private final AccessService access;
    public DirectoryService(DirectoryRepository entries, LessonRepository lessons, UserRepository users, LockRepository lock, AccessService access) {
        this.entries = entries; this.lessons = lessons; this.users = users; this.lock = lock; this.access = access;
    }
    public List<DirectoryEntry> list(String actor, EntryKind kind) { return entries.findBySchoolIdAndKindOrderByNameAsc(access.member(actor).school.id, kind); }
    public DirectoryEntry get(String actor, Long id, EntryKind kind) {
        AppUser viewer = access.member(actor);
        DirectoryEntry entry = entries.findById(id).orElseThrow(() -> new Problem(404, "Запись справочника не найдена"));
        access.sameSchool(viewer.school, entry.school);
        if (entry.kind != kind) throw new Problem("Выбрана запись из другого справочника");
        return entry;
    }
    public AppUser requireAdmin(String actor) { return access.admin(actor); }
    @Transactional
    public DirectoryEntry save(String actor, EntryKind kind, Long id, Forms.Entry form) {
        lock.acquire();
        AppUser admin = requireAdmin(actor);
        String name = form.name().strip();
        if (name.isEmpty() || name.length() > 100) throw new Problem("Название: от 1 до 100 символов");
        // Unicode-сравнение не зависит от collation базы (в PostgreSQL с locale C
        // upper/lower не меняют регистр кириллицы). Общая блокировка защищает от гонки.
        if (list(actor, kind).stream().anyMatch(e -> e.name.equalsIgnoreCase(name) && !Objects.equals(e.id, id)))
            throw new Problem("Запись с таким названием уже существует");
        if (kind == EntryKind.SLOT && (form.startTime() == null || form.endTime() == null || !form.startTime().isBefore(form.endTime())))
            throw new Problem("Укажите время: начало должно быть раньше окончания");
        DirectoryEntry entry = id == null ? new DirectoryEntry() : get(actor, id, kind);
        entry.school = admin.school;
        entry.kind = kind; entry.name = name;
        entry.startTime = kind == EntryKind.SLOT ? form.startTime() : null;
        entry.endTime = kind == EntryKind.SLOT ? form.endTime() : null;
        DirectoryEntry saved = entries.save(entry);
        log.info("directory.saved actor={} kind={} id={}", actor, kind, saved.id);
        return saved;
    }
    @Transactional
    public void delete(String actor, EntryKind kind, Long id) {
        lock.acquire();
        requireAdmin(actor);
        DirectoryEntry entry = get(actor, id, kind);
        if (lessons.usesEntry(id) || users.existsBySchoolClassIdOrTeacherId(id, id))
            throw new Problem("Запись используется в расписании или учётных записях. Сначала измените связанные данные.");
        entries.delete(entry);
        log.info("directory.deleted actor={} kind={} id={}", actor, kind, id);
    }
}
