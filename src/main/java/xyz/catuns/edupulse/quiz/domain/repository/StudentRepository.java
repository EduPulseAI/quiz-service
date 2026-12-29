package xyz.catuns.edupulse.quiz.domain.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import xyz.catuns.edupulse.quiz.domain.entity.Student;

import java.util.Optional;
import java.util.UUID;

public interface StudentRepository extends JpaRepository<Student, UUID> {

    @Query("SELECT s.id FROM Student s WHERE s.idpIssuer = :issuer AND s.idpSubject = :subject")
    Optional<UUID> findIdByIdentity(@Param("issuer") String issuer, @Param("subject") String subject);

    /** Does nothing when the student exists, so simultaneous first requests create one row. */
    @Modifying
    @Query(nativeQuery = true, value = """
            INSERT INTO students (id, created_at, updated_at, idp_issuer, idp_subject, email, name)
            VALUES (gen_random_uuid(), now(), now(), :issuer, :subject, :email, :name)
            ON CONFLICT (idp_issuer, idp_subject) DO NOTHING
            """)
    void createIfMissing(@Param("issuer") String issuer, @Param("subject") String subject,
                         @Param("email") String email, @Param("name") String name);
}
