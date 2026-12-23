package org.iqmalr.hms.service.impl;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.iqmalr.hms.service.FacilityService;
import java.util.List;
import java.util.UUID;
import org.iqmalr.hms.entity.Facility;
import org.iqmalr.hms.exception.ApiException;
import org.iqmalr.hms.model.request.FacilityRequest;
import org.iqmalr.hms.repository.FacilityRepository;
import org.iqmalr.hms.service.CryptoService;
import org.springframework.util.StringUtils;

@Service
@RequiredArgsConstructor
public class FacilityServiceImpl implements FacilityService {
    private final FacilityRepository facilities;
    private final CryptoService crypto;

    @Override
    public List<Facility> list() {
        return facilities.findAll();
    }

    @Override
    public Facility create(FacilityRequest request) {
        return facilities.save(apply(new Facility(), request));
    }

    @Override
    public Facility update(UUID id, FacilityRequest request) {
        Facility facility = facilities.findById(id).orElseThrow(() -> ApiException.notFound("Facility"));
        return facilities.save(apply(facility, request));
    }

    private Facility apply(Facility facility, FacilityRequest request) {
        facility.setName(request.name());
        facility.setAddress(request.address());
        facility.setSatusehatOrganizationId(request.satusehatOrganizationId());
        facility.setSatusehatClientId(request.satusehatClientId());
        if (StringUtils.hasText(request.satusehatClientSecret())) {
            facility.setSatusehatClientSecretEncrypted(crypto.encrypt(request.satusehatClientSecret()));
        }
        return facility;
    }
}
