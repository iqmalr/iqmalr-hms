package org.iqmalr.hms.service;

import org.iqmalr.hms.client.SatusehatClient.ConsentLink;
import java.util.UUID;

public interface ConsentLinkService {
    ConsentLink create(UUID encounterId);
}
