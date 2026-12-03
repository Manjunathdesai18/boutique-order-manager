package com.boutique.manager.service;

import com.boutique.manager.model.ShopOrderSequence;
import com.boutique.manager.repository.ShopOrderSequenceRepository;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.LocalDate;
import java.util.Optional;

/**
 * Collision-free e-commerce order numbers (SHOP-YYYY-NNNN).
 *
 * <p>Same proven pattern as {@link OrderNumberGenerator}: a per-year counter
 * row in {@code shop_order_sequences} is locked ({@code SELECT ... FOR UPDATE})
 * and bumped inside its own short {@code REQUIRES_NEW} transaction, so a
 * failed order can never hand out the same number twice and concurrent
 * checkouts cannot collide.</p>
 */
@Service
public class ShopOrderNumberGenerator {

    private final ShopOrderSequenceRepository sequenceRepository;
    private final TransactionTemplate newTransaction;

    public ShopOrderNumberGenerator(ShopOrderSequenceRepository sequenceRepository,
                                    PlatformTransactionManager transactionManager) {
        this.sequenceRepository = sequenceRepository;
        this.newTransaction = new TransactionTemplate(transactionManager);
        this.newTransaction.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
    }

    public String next() {
        try {
            return newTransaction.execute(status -> allocateNext());
        } catch (DataIntegrityViolationException firstAttemptRace) {
            return newTransaction.execute(status -> allocateNext());
        }
    }

    private String allocateNext() {
        int year = LocalDate.now().getYear();
        Optional<ShopOrderSequence> existing = sequenceRepository.findBySeqYearForUpdate(year);

        if (existing.isEmpty()) {
            sequenceRepository.saveAndFlush(new ShopOrderSequence(year, 2L));
            return format(year, 1L);
        }

        ShopOrderSequence sequence = existing.get();
        long current = (sequence.getNextVal() == null || sequence.getNextVal() < 1) ? 1L : sequence.getNextVal();
        sequence.setNextVal(current + 1);
        sequenceRepository.saveAndFlush(sequence);
        return format(year, current);
    }

    public static String format(int year, long value) {
        return String.format("SHOP-%d-%04d", year, value);
    }
}
