package org.iqmalr.hms.service.impl;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.iqmalr.hms.service.DepartmentService;
import java.util.List;
import java.util.UUID;
import org.iqmalr.hms.entity.Department;
import org.iqmalr.hms.exception.ApiException;
import org.iqmalr.hms.model.request.DepartmentRequest;
import org.iqmalr.hms.repository.DepartmentRepository;

@Service
@RequiredArgsConstructor
public class DepartmentServiceImpl implements DepartmentService {
    private final DepartmentRepository departments;

    @Override
    public List<Department> list() {
        return departments.findAll();
    }

    @Override
    public Department create(DepartmentRequest request) {
        return departments.save(apply(new Department(), request));
    }

    @Override
    public Department update(UUID id, DepartmentRequest request) {
        return departments.save(apply(find(id), request));
    }

    @Override
    public void delete(UUID id) {
        departments.delete(find(id));
    }

    private Department find(UUID id) {
        return departments.findById(id).orElseThrow(() -> ApiException.notFound("Department"));
    }

    private static Department apply(Department department, DepartmentRequest request) {
        department.setName(request.name());
        department.setSatusehatLocationId(request.satusehatLocationId());
        return department;
    }
}
