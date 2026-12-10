package ru.fa.schedule.service;

import org.slf4j.*;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import ru.fa.schedule.domain.*;
import ru.fa.schedule.repository.*;
import java.nio.charset.StandardCharsets;
import java.util.*;

@Service
@Transactional(readOnly = true)
public class UserService {
    private static final Logger log = LoggerFactory.getLogger(UserService.class);
    private final UserRepository users;
    private final DirectoryService directory;
    private final PasswordEncoder passwords;
    private final LockRepository lock;
    private final SchoolRepository schools;
    private final AccessService access;
    public UserService(UserRepository users, DirectoryService directory, PasswordEncoder passwords,
                       LockRepository lock, SchoolRepository schools, AccessService access) {
        this.users = users; this.directory = directory; this.passwords = passwords;
        this.lock = lock; this.schools = schools; this.access = access;
    }
    public AppUser current(String username) { return access.current(username); }
    public List<AppUser> list(String actor) { return users.findBySchoolIdOrderByUsernameAsc(access.admin(actor).school.id); }
    public AppUser get(String actor, Long id) {
        AppUser admin = access.admin(actor);
        AppUser user = users.findById(id).orElseThrow(() -> new Problem(404, "Пользователь не найден"));
        access.sameSchool(admin.school, user.school);
        return user;
    }
    public static String validateCredentials(String username, String fullName, String password) {
        if (username == null || !username.matches("[a-zA-Z0-9_]{3,40}")) throw new Problem("Некорректный логин");
        if (password == null || password.length() < 8 || password.getBytes(StandardCharsets.UTF_8).length > 72)
            throw new Problem("Пароль: от 8 символов и не более 72 байт UTF-8");
        if (fullName == null || fullName.isBlank() || fullName.length() > 100) throw new Problem("Укажите ФИО длиной до 100 символов");
        return username.toLowerCase(Locale.ROOT);
    }
    @Transactional
    public void register(Forms.Registration form) {
        lock.acquire();
        String username = validateCredentials(form.username(), form.fullName(), form.password());
        if (users.findByUsername(username).isPresent()) throw new Problem("Этот логин уже занят");
        if (!form.password().equals(form.confirmPassword())) throw new Problem("Пароли не совпадают");
        School school = schools.findById(form.schoolId()).orElseThrow(() -> new Problem("Школа не найдена"));
        if (form.requestedClass() == null || form.requestedClass().isBlank() || form.requestedClass().length() > 100)
            throw new Problem("Укажите класс или должность: не более 100 символов");
        AppUser user = new AppUser();
        user.username = username; user.fullName = form.fullName().strip();
        user.passwordHash = passwords.encode(form.password()); user.role = Role.STUDENT;
        user.school = school; user.approvalStatus = ApprovalStatus.PENDING;
        user.requestedClass = form.requestedClass().strip();
        users.save(user);
        log.info("user.registered id={} school={} status=PENDING", user.id, school.id);
    }
    private void protectLastAdmin(AppUser user) {
        if (user.role == Role.ADMIN && user.approvalStatus == ApprovalStatus.APPROVED
            && users.countBySchoolIdAndRoleAndApprovalStatus(user.school.id, Role.ADMIN, ApprovalStatus.APPROVED) == 1)
            throw new Problem("Нельзя изменить доступ последнего администратора школы");
    }
    private void assignRole(String actor, AppUser user, Forms.UserRole form) {
        if (form.role() == null || form.role() == Role.SUPER_ADMIN) throw new Problem("Выберите школьную роль");
        if (form.role() == Role.STUDENT && form.classId() == null) throw new Problem("Для ученика выберите класс");
        if (form.role() == Role.TEACHER && form.teacherId() == null) throw new Problem("Для учителя выберите запись в справочнике учителей");
        DirectoryEntry schoolClass = form.role() == Role.STUDENT ? directory.get(actor, form.classId(), EntryKind.CLASS) : null;
        DirectoryEntry teacher = form.role() == Role.TEACHER ? directory.get(actor, form.teacherId(), EntryKind.TEACHER) : null;
        user.schoolClass = schoolClass; user.teacher = teacher; user.role = form.role();
    }
    @Transactional
    public void changeRole(String actor, Long id, Forms.UserRole form) {
        lock.acquire();
        AppUser user = get(actor, id);
        if (user.approvalStatus != ApprovalStatus.APPROVED) throw new Problem("Сначала подтвердите заявку пользователя");
        if (form.role() != Role.ADMIN) protectLastAdmin(user);
        assignRole(actor, user, form);
        users.save(user);
        log.info("user.role_changed actor={} target={} school={} role={}", actor, id, user.school.id, form.role());
    }
    @Transactional
    public void approve(String actor, Long id, Forms.UserRole form) {
        lock.acquire();
        AppUser user = get(actor, id);
        if (user.approvalStatus == ApprovalStatus.APPROVED) throw new Problem("Пользователь уже подтверждён");
        assignRole(actor, user, form);
        user.approvalStatus = ApprovalStatus.APPROVED;
        users.save(user);
        log.info("user.membership_approved actor={} target={} school={} role={}", actor, id, user.school.id, user.role);
    }
    @Transactional
    public void reject(String actor, Long id) {
        lock.acquire();
        AppUser user = get(actor, id);
        protectLastAdmin(user);
        user.approvalStatus = ApprovalStatus.REJECTED;
        users.save(user);
        log.info("user.membership_rejected actor={} target={} school={}", actor, id, user.school.id);
    }
}
