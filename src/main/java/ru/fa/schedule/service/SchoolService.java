package ru.fa.schedule.service;

import org.slf4j.*;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import ru.fa.schedule.domain.*;
import ru.fa.schedule.repository.*;
import java.util.List;

@Service
@Transactional(readOnly = true)
public class SchoolService {
    private static final Logger log = LoggerFactory.getLogger(SchoolService.class);
    private final SchoolRepository schools;
    private final UserRepository users;
    private final AccessService access;
    private final PasswordEncoder passwords;
    private final LockRepository lock;
    public SchoolService(SchoolRepository schools, UserRepository users, AccessService access, PasswordEncoder passwords, LockRepository lock) {
        this.schools = schools; this.users = users; this.access = access; this.passwords = passwords; this.lock = lock;
    }
    // Публичный каталог содержит только названия школ, без классов и расписания.
    public List<School> catalog() { return schools.findAllByOrderByNameAsc(); }
    public List<School> list(String actor) { access.systemAdmin(actor); return catalog(); }
    @Transactional
    public School create(String actor, Forms.SchoolData form) {
        lock.acquire(); access.systemAdmin(actor);
        String name = form.name().strip();
        if (name.isEmpty() || name.length() > 150) throw new Problem("Название школы: от 1 до 150 символов");
        if (catalog().stream().anyMatch(s -> s.name.equalsIgnoreCase(name))) throw new Problem("Школа с таким названием уже существует");
        String username = UserService.validateCredentials(form.username(), form.fullName(), form.password());
        if (users.findByUsername(username).isPresent()) throw new Problem("Этот логин уже занят");
        School school = new School(); school.name = name; schools.save(school);
        AppUser admin = new AppUser(); admin.username = username; admin.fullName = form.fullName().strip();
        admin.passwordHash = passwords.encode(form.password()); admin.role = Role.ADMIN;
        admin.school = school; admin.approvalStatus = ApprovalStatus.APPROVED; users.save(admin);
        log.info("school.created actor={} school={} admin={}", actor, school.id, admin.id);
        return school;
    }
    @Transactional
    public void bootstrap(String username, String password) {
        lock.acquire();
        if (users.countByRole(Role.SUPER_ADMIN) > 0) return;
        String login = UserService.validateCredentials(username, "Администратор системы", password);
        if (users.findByUsername(login).isPresent()) throw new Problem("Логин администратора системы уже занят");
        AppUser admin = new AppUser(); admin.username = login; admin.fullName = "Администратор системы";
        admin.passwordHash = passwords.encode(password); admin.role = Role.SUPER_ADMIN;
        admin.approvalStatus = ApprovalStatus.APPROVED; users.save(admin);
        log.info("system.admin_initialized id={}", admin.id);
    }
}
