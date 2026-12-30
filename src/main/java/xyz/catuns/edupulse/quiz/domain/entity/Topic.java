package xyz.catuns.edupulse.quiz.domain.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.util.List;

@Getter
@Setter
@Entity
@Table(name = "topics",
    indexes = @Index(name = "idx_skill_topic", columnList = "skill"))
public class Topic extends BaseEntity {

    @Column(name = "skill", unique = true, nullable = false)
    private String skill;

    /** Question bank tags. The topic's questions carry any or all of them. */
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "tag_labels", nullable = false)
    private List<String> tagLabels;

    @Enumerated(EnumType.STRING)
    @Column(name = "tag_mode", nullable = false)
    private TagMode tagMode = TagMode.ANY;
}
