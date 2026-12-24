package org.iqmalr.hms.model.request;

import jakarta.validation.constraints.AssertTrue;
import org.springframework.util.StringUtils;

public record ProgressNoteRequest(String subjective, String objective, String assessment, String plan) {
    @AssertTrue(message = "At least one of subjective, objective, assessment or plan is required")
    public boolean isFilled() {
        return StringUtils.hasText(subjective) || StringUtils.hasText(objective)
                || StringUtils.hasText(assessment) || StringUtils.hasText(plan);
    }
}
