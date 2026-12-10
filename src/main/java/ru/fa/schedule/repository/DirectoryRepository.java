package ru.fa.schedule.repository;
import ru.fa.schedule.domain.*;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface DirectoryRepository extends JpaRepository<DirectoryEntry, Long> {
    List<DirectoryEntry> findByKindOrderByNameAsc(EntryKind kind);
    List<DirectoryEntry> findBySchoolIdAndKindOrderByNameAsc(Long schoolId, EntryKind kind);
}
