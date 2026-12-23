package org.iqmalr.hms.service.impl;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.iqmalr.hms.service.PractitionerService;
import java.util.List;
import java.util.UUID;
import org.iqmalr.hms.entity.Practitioner;
import org.iqmalr.hms.exception.ApiException;
import org.iqmalr.hms.model.request.PractitionerRequest;
import org.iqmalr.hms.repository.PractitionerRepository;
import org.iqmalr.hms.repository.UserAccountRepository;

@Service
@RequiredArgsConstructor
public class PractitionerServiceImpl implements PractitionerService {
    private final PractitionerRepository practitioners;
    private final UserAccountRepository users;

    @Override
    public List<Practitioner> list() {
        return practitioners.findAll();
    }

    @Override
    public Practitioner create(PractitionerRequest request) {
        return practitioners.save(apply(new Practitioner(), request));
    }

    @Override
    public Practitioner update(UUID id, PractitionerRequest request) {
        return practitioners.save(apply(find(id), request));
    }

    @Override
    public void delete(UUID id) {
        practitioners.delete(find(id));
    }

    private Practitioner find(UUID id) {
        return practitioners.findById(id).orElseThrow(() -> ApiException.notFound("Practitioner"));
    }

    private Practitioner apply(Practitioner practitioner, PractitionerRequest request) {
        if (request.userId() != null && !users.existsById(request.userId())) {
            throw ApiException.badRequest("Unknown user id");
        }
        practitioner.setName(request.name());
        practitioner.setType(request.type());
        practitioner.setUserId(request.userId());
        practitioner.setSatusehatPractitionerId(request.satusehatPractitionerId());
        return practitioner;
    }
}
