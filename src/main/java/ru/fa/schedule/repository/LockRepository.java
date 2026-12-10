package ru.fa.schedule.repository;
import ru.fa.schedule.domain.ScheduleLock;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.*;

public interface LockRepository extends JpaRepository<ScheduleLock, Long> {
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select s from ScheduleLock s where s.id = 1")
    ScheduleLock acquire();
}
