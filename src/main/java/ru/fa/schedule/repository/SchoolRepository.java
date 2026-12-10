package ru.fa.schedule.repository;
import org.springframework.data.jpa.repository.JpaRepository;
import ru.fa.schedule.domain.School;
import java.util.List;
public interface SchoolRepository extends JpaRepository<School, Long> {
    List<School> findAllByOrderByNameAsc();
}
