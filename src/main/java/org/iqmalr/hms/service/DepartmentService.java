package org.iqmalr.hms.service;

import java.util.List;
import java.util.UUID;
import org.iqmalr.hms.entity.Department;
import org.iqmalr.hms.model.request.DepartmentRequest;

public interface DepartmentService {
    List<Department> list();

    Department create(DepartmentRequest request);

    Department update(UUID id, DepartmentRequest request);

    void delete(UUID id);
}
