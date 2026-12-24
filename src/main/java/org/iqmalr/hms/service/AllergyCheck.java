package org.iqmalr.hms.service;

import org.iqmalr.hms.entity.Medicine;
import org.iqmalr.hms.entity.PatientAllergy;

public final class AllergyCheck {
    private AllergyCheck() {
    }

    public static boolean matches(PatientAllergy allergy, Medicine medicine) {
        if (medicine.getId().equals(allergy.getMedicineId())) {
            return true;
        }
        if (allergy.getSubstanceText() == null) {
            return false;
        }
        String substance = allergy.getSubstanceText().toLowerCase();
        String name = medicine.getName().toLowerCase();
        return name.contains(substance) || substance.contains(name);
    }
}
