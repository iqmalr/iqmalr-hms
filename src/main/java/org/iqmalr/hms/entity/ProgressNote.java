package org.iqmalr.hms.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;
import org.iqmalr.hms.constant.Role;

import java.util.UUID;

@Getter
@Setter
@Entity
@Table(name = "t_progress_note")
public class ProgressNote extends FacilityEntity {
    @Column(nullable = false, updatable = false)
    private UUID encounterId;
    @Column(nullable = false, updatable = false)
    private UUID authorId;
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, updatable = false)
    private Role authorRole;
    private String subjective;
    private String objective;
    private String assessment;
    private String plan;
}
