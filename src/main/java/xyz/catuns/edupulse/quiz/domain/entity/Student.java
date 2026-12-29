package xyz.catuns.edupulse.quiz.domain.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;

/** Identified by the issuer and subject of their token, never by email. */
@Getter
@Setter
@Entity
@Table(name = "students")
public class Student extends BaseEntity {

    @Column(name = "idp_issuer")
    private String idpIssuer;

    @Column(name = "idp_subject")
    private String idpSubject;

    @Column(name = "email")
    private String email;

    @Column(name = "name")
    private String name;
}
