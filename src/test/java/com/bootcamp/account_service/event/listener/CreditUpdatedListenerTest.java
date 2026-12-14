package com.bootcamp.account_service.event.listener;

import com.bootcamp.account_service.event.dto.CreditUpdatedEvent;
import com.bootcamp.account_service.model.document.CreditSnapshot;
import com.bootcamp.account_service.repository.CreditSnapshotRepository;
import io.reactivex.rxjava3.core.Completable;
import io.reactivex.rxjava3.core.Single;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class CreditUpdatedListenerTest {

    private static final String CREDIT_ID = "credit-1";
    private static final String CUSTOMER_ID = "customer-1";
    private static final LocalDate DUE_DATE = LocalDate.of(2026, 12, 31);

    @Mock
    private CreditSnapshotRepository creditSnapshotRepository;

    @InjectMocks
    private CreditUpdatedListener listener;

    @Test
    void onCreditUpdated_whenDeleted_deletesSnapshot() {
        when(creditSnapshotRepository.deleteById(CREDIT_ID)).thenReturn(Completable.complete());

        listener.onCreditUpdated(event(true));

        verify(creditSnapshotRepository).deleteById(CREDIT_ID);
        verify(creditSnapshotRepository, never()).save(any(CreditSnapshot.class));
    }

    @Test
    void onCreditUpdated_whenNotDeleted_savesSnapshotFromEvent() {
        CreditSnapshot expected = CreditSnapshot.builder()
                .creditId(CREDIT_ID)
                .customerId(CUSTOMER_ID)
                .outstandingBalance(new BigDecimal("300"))
                .dueDate(DUE_DATE)
                .build();
        when(creditSnapshotRepository.save(expected)).thenReturn(Single.just(expected));

        listener.onCreditUpdated(event(false));

        verify(creditSnapshotRepository).save(expected);
        verify(creditSnapshotRepository, never()).deleteById(anyString());
    }

    @Test
    void onCreditUpdated_whenRepositoryFails_propagatesErrorSoKafkaCanRetry() {
        when(creditSnapshotRepository.save(any(CreditSnapshot.class)))
                .thenReturn(Single.error(new IllegalStateException("Mongo unavailable")));

        assertThatThrownBy(() -> listener.onCreditUpdated(event(false)))
                .isInstanceOf(IllegalStateException.class)
                .hasMessage("Mongo unavailable");
    }

    private static CreditUpdatedEvent event(boolean deleted) {
        return new CreditUpdatedEvent(CREDIT_ID, CUSTOMER_ID, new BigDecimal("300"), DUE_DATE, deleted);
    }
}
