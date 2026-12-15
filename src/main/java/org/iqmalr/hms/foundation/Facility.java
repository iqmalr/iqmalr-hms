package org.iqmalr.hms.foundation;

import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;
import org.iqmalr.hms.common.BaseEntity;

@Getter
@Setter
@Entity
@Table(name = "m_facility")
public class Facility extends BaseEntity {
    @Column(nullable = false)
    private String name;
    private String address;
    private String satusehatOrganizationId;
    private String satusehatClientId;
    @JsonIgnore
    private String satusehatClientSecretEncrypted;
}
