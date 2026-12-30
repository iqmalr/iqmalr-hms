package org.iqmalr.hms.service;

import org.iqmalr.hms.client.SatusehatClient.ConsentLink;
import org.iqmalr.hms.client.SatusehatClient.NationalEmrLink;
import java.util.UUID;

public interface ConsentLinkService {
    ConsentLink create(UUID encounterId);

    NationalEmrLink openNationalEmr(UUID encounterId);
}
