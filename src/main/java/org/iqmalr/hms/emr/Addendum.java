package org.iqmalr.hms.emr;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;
import org.iqmalr.hms.common.FacilityEntity;

import java.util.UUID;

@Getter
@Setter
@Entity
@Table(name = "t_clinical_note_addendum")
public class Addendum extends FacilityEntity {
    @Column(nullable = false, updatable = false)
    private UUID noteId;
    @Column(nullable = false, updatable = false)
    private String text;
    @Column(nullable = false, updatable = false)
    private UUID authorId;
}
