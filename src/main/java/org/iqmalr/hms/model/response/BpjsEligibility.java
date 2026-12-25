package org.iqmalr.hms.model.response;

public record BpjsEligibility(String cardNumber, String name, boolean active, String status, String classCode, String memberType) {
}
