package org.iqmalr.hms.service;

import java.io.IOException;
import org.iqmalr.hms.entity.Icd10;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.web.multipart.MultipartFile;

public interface Icd10Service {
    Page<Icd10> search(String text, Pageable pageable);

    int importFile(MultipartFile file) throws IOException;
}
