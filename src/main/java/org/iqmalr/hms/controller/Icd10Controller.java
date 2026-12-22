package org.iqmalr.hms.controller;

import org.iqmalr.hms.entity.Icd10;
import org.iqmalr.hms.repository.Icd10Repository;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.iqmalr.hms.exception.ApiException;
import org.iqmalr.hms.model.response.CommonResponse;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

@Tag(name = "ICD-10")
@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/icd10")
public class Icd10Controller {
    private static final int MAX_CODE_LENGTH = 10;

    private final Icd10Repository icd10;
    private final JdbcTemplate jdbc;

    @GetMapping
    public ResponseEntity<CommonResponse<Page<Icd10>>> search(@RequestParam(name = "q", defaultValue = "") String text, Pageable pageable) {
        return CommonResponse.of(HttpStatus.OK, "OK", icd10.search(text.trim(), pageable));
    }

    // shortcut: one "code,description" (or ';' / tab separated) pair per line, no quoted separators; use a CSV library if the source file needs it.
    @Transactional
    @PreAuthorize("hasRole('ADMIN')")
    @PostMapping(value = "/import", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<CommonResponse<Integer>> importFile(@RequestPart("file") MultipartFile file) throws IOException {
        List<Object[]> rows = new ArrayList<>();
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(file.getInputStream(), StandardCharsets.UTF_8))) {
            String line;
            while ((line = reader.readLine()) != null) {
                String[] parts = line.split("[,;\t]", 2);
                if (parts.length < 2) {
                    continue;
                }
                String code = unquote(parts[0]).toUpperCase();
                String description = unquote(parts[1]);
                if (code.isEmpty() || code.length() > MAX_CODE_LENGTH || description.isEmpty() || code.equalsIgnoreCase("code")) {
                    continue;
                }
                rows.add(new Object[]{code, description});
            }
        }
        if (rows.isEmpty()) {
            throw ApiException.badRequest("No ICD-10 rows found: expected lines of code,description");
        }
        jdbc.batchUpdate("""
                INSERT INTO m_icd10 (code, description) VALUES (?, ?)
                ON CONFLICT (code) DO UPDATE SET description = EXCLUDED.description""", rows);
        return CommonResponse.of(HttpStatus.OK, "ICD-10 imported", rows.size());
    }

    private static String unquote(String value) {
        return value.trim().replaceAll("^\"|\"$", "").trim();
    }
}
