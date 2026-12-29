package xyz.catuns.edupulse.quiz.domain.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
@Entity
@Table(name = "students")
public class Student extends BaseEntity {

    @Column(name = "email", nullable = false, unique = true)
    private String email;

    /** Never checked. Kept because the column is required; it goes when students are keyed by issuer and subject. */
    @Column(name = "pwd_hash", nullable = false)
    private String password;

    @Column(name = "name")
    private String name;
}
