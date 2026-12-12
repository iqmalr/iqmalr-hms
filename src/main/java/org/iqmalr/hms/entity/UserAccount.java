package org.iqmalr.hms.entity;

import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.SQLDelete;
import org.hibernate.annotations.SQLRestriction;
import org.hibernate.annotations.UpdateTimestamp;
import org.iqmalr.hms.audit.AuditListener;
import org.iqmalr.hms.common.HasId;
import org.iqmalr.hms.common.Role;
import org.iqmalr.hms.constant.DbBash;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.UserDetails;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

@Setter
@Getter
@Entity
@Table(name = DbBash.USER_ACCOUNT)
@SQLDelete(sql = "UPDATE " + DbBash.USER_ACCOUNT + DbBash.SOFT_DELETE_SQL)
@SQLRestriction(DbBash.SOFT_DELETE_FILTER)
@EntityListeners(AuditListener.class)
@AllArgsConstructor
@NoArgsConstructor
@Builder
public class UserAccount implements UserDetails, HasId {
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;
    @Column(unique = true, nullable = false, length = 50)
    private String username;
    @Column(nullable = false)
    private String password;
    @Builder.Default
    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "m_user_role", joinColumns = @JoinColumn(name = "user_id"))
    @Column(name = "role")
    @Enumerated(EnumType.STRING)
    private Set<Role> roles = new HashSet<>();
    @Builder.Default
    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "m_user_facility", joinColumns = @JoinColumn(name = "user_id"))
    @Column(name = "facility_id")
    private Set<UUID> facilityIds = new HashSet<>();
    @CreationTimestamp
    private LocalDateTime createdAt;
    @UpdateTimestamp
    private LocalDateTime updatedAt;
    private LocalDateTime deletedAt;

    @Override
    public Collection<? extends GrantedAuthority> getAuthorities() {
        return roles.stream().map(role -> new SimpleGrantedAuthority("ROLE_" + role.name())).toList();
    }

    @Override
    public boolean isEnabled() {
        return deletedAt == null;
    }
}
