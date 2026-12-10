package ru.fa.schedule.service;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import ru.fa.schedule.domain.*;
import ru.fa.schedule.repository.UserRepository;

@Service
@Transactional(readOnly = true)
public class AccessService {
    private final UserRepository users;
    public AccessService(UserRepository users) { this.users = users; }
    public AppUser current(String actor) {
        return users.findByUsername(actor).orElseThrow(() -> new Problem(403, "Учётная запись недоступна"));
    }
    public AppUser member(String actor) {
        AppUser user = current(actor);
        if (user.approvalStatus != ApprovalStatus.APPROVED || user.school == null || user.role == Role.SUPER_ADMIN)
            throw new Problem(403, "Для доступа требуется подтверждение администратора своей школы");
        return user;
    }
    public AppUser admin(String actor) {
        AppUser user = member(actor);
        if (user.role != Role.ADMIN) throw new Problem(403, "Действие доступно только администратору");
        return user;
    }
    public void systemAdmin(String actor) {
        AppUser user = current(actor);
        if (user.role != Role.SUPER_ADMIN || user.approvalStatus != ApprovalStatus.APPROVED)
            throw new Problem(403, "Действие доступно только администратору системы");
    }
    public void sameSchool(School expected, School actual) {
        if (actual == null || !expected.id.equals(actual.id)) throw new Problem(404, "Запись не найдена в вашей школе");
    }
}
