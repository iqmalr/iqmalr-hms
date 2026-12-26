package org.iqmalr.hms.service;

import org.iqmalr.hms.entity.Depot;
import org.iqmalr.hms.entity.StockBatch;
import org.iqmalr.hms.entity.StockMovement;
import org.iqmalr.hms.model.request.AdjustRequest;
import org.iqmalr.hms.model.request.ReceiveRequest;
import org.iqmalr.hms.model.request.TransferStockRequest;
import java.util.List;
import java.util.UUID;

public interface StockService {
    StockBatch receive(ReceiveRequest request);

    StockBatch receive(ReceiveRequest request, String reference);

    StockBatch adjust(UUID batchId, AdjustRequest request);

    StockBatch transfer(UUID batchId, TransferStockRequest request);

    List<Depot> depots();

    Depot createDepot(String name);

    void requireDepot(UUID depotId);

    List<StockBatch> list(UUID medicineId);

    List<StockMovement> movements(UUID batchId);
}
