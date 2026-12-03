package com.boutique.manager.service;

import com.boutique.manager.model.OrderSequence;
import com.boutique.manager.repository.OrderSequenceRepository;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.LocalDate;
import java.util.Optional;

/**
 * Allocates collision-free, human friendly order numbers (ORD-YYYY-NNNN).
 *
 * <p>The previous implementation derived the next number from the highest
 * primary key, which breaks as soon as the newest order is deleted or two
 * requests arrive at the same time. This generator keeps a per-year counter in
 * the {@code order_sequences} table, locks the counter row
 * ({@code SELECT ... FOR UPDATE}) and allocates inside its own short
 * transaction. Running in a separate transaction means a failed order insert
 * can never hand out the same number twice; the only downside is a harmless
 * gap in numbering, which is standard for business document sequences.</p>
 */
@Service
public class OrderNumberGenerator {

    private final OrderSequenceRepository sequenceRepository;
    private final TransactionTemplate newTransaction;

    public OrderNumberGenerator(OrderSequenceRepository sequenceRepository,
                                PlatformTransactionManager transactionManager) {
        this.sequenceRepository = sequenceRepository;
        this.newTransaction = new TransactionTemplate(transactionManager);
        this.newTransaction.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
    }

    /**
     * @return the next order number for the current year.
     */
    public String next() {
        try {
            return newTransaction.execute(status -> allocateNext());
        } catch (DataIntegrityViolationException firstAttemptRace) {
            // Two requests tried to create the very first counter row for this
            // year. The winner has committed by now, so retry against the row.
            return newTransaction.execute(status -> allocateNext());
        }
    }

    private String allocateNext() {
        int year = LocalDate.now().getYear();
        Optional<OrderSequence> existing = sequenceRepository.findBySeqYearForUpdate(year);

        if (existing.isEmpty()) {
            // Reserve number 1 and make the next available number 2.
            sequenceRepository.saveAndFlush(new OrderSequence(year, 2L));
            return format(year, 1L);
        }

        OrderSequence sequence = existing.get();
        long current = (sequence.getNextVal() == null || sequence.getNextVal() < 1)
                ? 1L
                : sequence.getNextVal();
        sequence.setNextVal(current + 1);
        sequenceRepository.saveAndFlush(sequence);
        return format(year, current);
    }

    /**
     * Startup reconciliation: makes sure an existing database continues after
     * the highest number already present, e.g. after restoring a backup.
     */
    public void ensureCounterAtLeast(int year, long minimumNextValue) {
        newTransaction.executeWithoutResult(status -> {
            OrderSequence sequence = sequenceRepository.findBySeqYearForUpdate(year)
                    .orElseGet(() -> sequenceRepository.saveAndFlush(new OrderSequence(year, minimumNextValue)));
            if (sequence.getNextVal() == null || sequence.getNextVal() < minimumNextValue) {
                sequence.setNextVal(minimumNextValue);
                sequenceRepository.saveAndFlush(sequence);
            }
        });
    }

    public static String format(int year, long value) {
        return String.format("ORD-%d-%04d", year, value);
    }
}
