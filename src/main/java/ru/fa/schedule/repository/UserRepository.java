package ru.fa.schedule.repository;
import ru.fa.schedule.domain.*;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.*;

public interface UserRepository extends JpaRepository<AppUser, Long> {
    Optional<AppUser> findByUsername(String username);
    List<AppUser> findBySchoolIdOrderByUsernameAsc(Long schoolId);
    long countBySchoolId(Long schoolId);
    long countBySchoolIdAndRoleAndApprovalStatus(Long schoolId, Role role, ApprovalStatus approvalStatus);
    List<AppUser> findAllByOrderByUsernameAsc();
    long countByRole(Role role);
    boolean existsBySchoolClassIdOrTeacherId(Long classId, Long teacherId);
}
