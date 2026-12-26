package org.iqmalr.hms.service.impl;

import org.iqmalr.hms.service.StockService;
import org.iqmalr.hms.constant.StockMovementType;
import org.iqmalr.hms.entity.StockBatch;
import org.iqmalr.hms.entity.StockMovement;
import org.iqmalr.hms.repository.MedicineRepository;
import org.iqmalr.hms.repository.StockBatchRepository;
import org.iqmalr.hms.repository.StockMovementRepository;
import lombok.RequiredArgsConstructor;
import org.iqmalr.hms.exception.ApiException;
import org.iqmalr.hms.model.request.AdjustRequest;
import org.iqmalr.hms.model.request.ReceiveRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class StockServiceImpl implements StockService {
    private final StockBatchRepository batches;
    private final StockMovementRepository movements;
    private final MedicineRepository medicines;

    @Override
    @Transactional
    public StockBatch receive(ReceiveRequest request) {
        return receive(request, null);
    }

    @Override
    @Transactional
    public StockBatch receive(ReceiveRequest request, String reference) {
        if (!medicines.existsById(request.medicineId())) {
            throw ApiException.notFound("Medicine");
        }
        StockBatch batch = batches.lockByMedicineIdAndBatchNumber(request.medicineId(), request.batchNumber().trim())
                .orElseGet(() -> {
                    StockBatch created = new StockBatch();
                    created.setMedicineId(request.medicineId());
                    created.setBatchNumber(request.batchNumber().trim());
                    created.setExpiryDate(request.expiryDate());
                    return created;
                });
        if (!batch.getExpiryDate().equals(request.expiryDate())) {
            throw ApiException.conflict("This batch already exists with expiry date " + batch.getExpiryDate());
        }
        batch.setQuantityOnHand(Math.addExact(batch.getQuantityOnHand(), request.quantity()));
        batches.saveAndFlush(batch);
        movements.save(StockMovement.of(batch.getId(), StockMovementType.RECEIVE, request.quantity(), reference, null));
        return batch;
    }

    @Override
    @Transactional
    public StockBatch adjust(UUID batchId, AdjustRequest request) {
        if (request.quantity() == 0) {
            throw ApiException.badRequest("quantity must not be zero");
        }
        StockBatch batch = batches.lockById(batchId).orElseThrow(() -> ApiException.notFound("Stock batch"));
        int adjusted = Math.addExact(batch.getQuantityOnHand(), request.quantity());
        if (adjusted < 0) {
            throw ApiException.conflict("The adjustment would make stock negative; on hand: " + batch.getQuantityOnHand());
        }
        batch.setQuantityOnHand(adjusted);
        movements.save(StockMovement.of(batch.getId(), StockMovementType.ADJUST, request.quantity(), null, request.reason()));
        return batch;
    }

    @Override
    @Transactional(readOnly = true)
    public List<StockBatch> list(UUID medicineId) {
        return medicineId == null ? batches.findAllByOrderByExpiryDate() : batches.findByMedicineIdOrderByExpiryDate(medicineId);
    }

    @Override
    @Transactional(readOnly = true)
    public List<StockMovement> movements(UUID batchId) {
        if (!batches.existsById(batchId)) {
            throw ApiException.notFound("Stock batch");
        }
        return movements.findByBatchIdOrderByCreatedAt(batchId);
    }
}
