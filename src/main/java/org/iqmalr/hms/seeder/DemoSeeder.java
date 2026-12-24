package org.iqmalr.hms.seeder;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.iqmalr.hms.constant.AllergyCategory;
import org.iqmalr.hms.constant.PayerType;
import org.iqmalr.hms.constant.PractitionerType;
import org.iqmalr.hms.constant.Role;
import org.iqmalr.hms.constant.ServiceCategory;
import org.iqmalr.hms.constant.Sex;
import org.iqmalr.hms.entity.UserAccount;
import org.iqmalr.hms.model.request.*;
import org.iqmalr.hms.repository.FacilityRepository;
import org.iqmalr.hms.repository.UserAccountRepository;
import org.iqmalr.hms.security.Current;
import org.iqmalr.hms.security.CurrentUser;
import org.iqmalr.hms.service.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.core.annotation.Order;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.util.StringUtils;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

@Slf4j
@Order(2)
@Component
@ConditionalOnProperty(name = "iqmalrhms.demo.enabled", havingValue = "true")
@RequiredArgsConstructor
public class DemoSeeder implements ApplicationRunner {
    private static final String USERNAME = "demo";
    private static final String PRACTITIONER_IHS_NUMBER = "10009880728";

    private final FacilityRepository facilities;
    private final UserAccountRepository users;
    private final PasswordEncoder passwordEncoder;
    private final JdbcTemplate jdbc;
    private final TransactionTemplate transaction;
    private final FacilityService facilityService;
    private final DepartmentService departmentService;
    private final PractitionerService practitionerService;
    private final PracticeScheduleService scheduleService;
    private final MedicalServiceService medicalServiceService;
    private final MedicineService medicineService;
    private final StockService stockService;
    private final PatientService patientService;

    @Value("${iqmalrhms.admin.password:}")
    private String password;
    @Value("${iqmalrhms.satusehat.organization-id:}")
    private String organizationId;
    @Value("${iqmalrhms.satusehat.client-id:}")
    private String clientId;
    @Value("${iqmalrhms.satusehat.client-secret:}")
    private String clientSecret;
    @Value("${iqmalrhms.satusehat.location-id:}")
    private String locationId;

    @Override
    public void run(ApplicationArguments args) {
        if (facilities.count() > 0) {
            return;
        }
        seed();
        log.info("Demo data created. Log in as '{}' with the admin password.", USERNAME);
    }

    private void seed() {
        boolean real = StringUtils.hasText(clientId) && StringUtils.hasText(clientSecret);
        UUID facilityId = facilityService.create(new FacilityRequest("Demo Clinic", null,
                real ? organizationId : "demo-organization",
                real ? clientId : "demo-client",
                real ? clientSecret : "demo-secret")).getId();
        Set<Role> roles = Set.of(Role.values());
        UserAccount user = users.save(UserAccount.builder()
                .username(USERNAME)
                .password(passwordEncoder.encode(password))
                .roles(new HashSet<>(roles))
                .facilityIds(new HashSet<>(Set.of(facilityId)))
                .build());
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(
                new CurrentUser(user.getId(), USERNAME, facilityId, roles), null, List.of()));
        try {
            // shortcut: facility and user are committed first because the facility filter binds when a session opens; reset the database if seeding fails.
            transaction.executeWithoutResult(status -> seedClinic(user.getId(), real));
        } finally {
            SecurityContextHolder.clearContext();
        }
    }

    private void seedClinic(UUID userId, boolean real) {
        String location = StringUtils.hasText(locationId) ? locationId : real ? null : "demo-location";
        if (location == null) {
            log.warn("SATUSEHAT_LOCATION_ID is empty: encounters will not be sent until the department has a location ID");
        }
        UUID departmentId = departmentService.create(new DepartmentRequest("General", location)).getId();
        UUID practitionerId = practitionerService.create(new PractitionerRequest("dr. Alexander", PractitionerType.DOCTOR,
                userId, PRACTITIONER_IHS_NUMBER)).getId();
        for (DayOfWeek day : DayOfWeek.values()) {
            scheduleService.create(new ScheduleRequest(practitionerId, departmentId, day, LocalTime.MIN, LocalTime.of(23, 59), 50));
        }
        medicalServiceService.create(new ServiceRequest("Registration fee", ServiceCategory.REGISTRATION, 10_000, null, null));
        medicalServiceService.create(new ServiceRequest("General physical examination", ServiceCategory.PROCEDURE, 50_000, "89.7", null));
        jdbc.batchUpdate("INSERT INTO m_icd10 (code, description) VALUES (?, ?) ON CONFLICT (code) DO NOTHING", List.of(
                new Object[]{"J06.9", "Acute upper respiratory infection, unspecified"},
                new Object[]{"K30", "Functional dyspepsia"}));
        UUID medicineId = medicineService.create(new MedicineRequest("Ampicillin Trihydrate 500 mg Tablet", "tablet", "93005512")).getId();
        medicineService.setPrice(medicineId, new PriceRequest(2_000));
        stockService.receive(new ReceiveRequest(medicineId, "DEMO-1", Current.today().plusYears(1), 100));
        UUID patientId = patientService.register(new PatientRequest("9271060312000001", "Ardianto Putra", LocalDate.of(1992, 1, 9),
                Sex.MALE, null, null, PayerType.SELF_PAY, null, null)).id();
        patientService.addAllergy(patientId, new AllergyRequest(null, "Ibuprofen", null, "387207008", AllergyCategory.MEDICATION));
    }
}
