package com.bootcamp.account_service.repository;

import com.bootcamp.account_service.model.document.CreditSnapshot;
import io.reactivex.rxjava3.core.Flowable;
import org.springframework.data.repository.reactive.RxJava3CrudRepository;

public interface CreditSnapshotRepository extends RxJava3CrudRepository<CreditSnapshot, String> {
    Flowable<CreditSnapshot> findByCustomerId(String customerId);
}
