package org.iqmalr.hms.controller;

import org.iqmalr.hms.service.Icd10Service;
import org.iqmalr.hms.entity.Icd10;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.iqmalr.hms.model.response.CommonResponse;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;

@Tag(name = "ICD-10")
@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/icd10")
public class Icd10Controller {
    private final Icd10Service icd10;

    @GetMapping
    public ResponseEntity<CommonResponse<Page<Icd10>>> search(@RequestParam(name = "q", defaultValue = "") String text, Pageable pageable) {
        return CommonResponse.of(HttpStatus.OK, "OK", icd10.search(text, pageable));
    }

    @PreAuthorize("hasRole('ADMIN')")
    @PostMapping(value = "/import", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<CommonResponse<Integer>> importFile(@RequestPart("file") MultipartFile file) throws IOException {
        return CommonResponse.of(HttpStatus.OK, "ICD-10 imported", icd10.importFile(file));
    }
}
