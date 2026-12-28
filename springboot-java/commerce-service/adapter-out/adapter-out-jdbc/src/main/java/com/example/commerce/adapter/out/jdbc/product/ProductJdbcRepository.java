package com.example.commerce.adapter.out.jdbc.product;

import com.example.commerce.application.domain.EntityStatus;
import com.example.commerce.application.domain.product.Product;
import com.example.commerce.application.domain.product.SaleStatus;
import java.util.Optional;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Slice;
import org.springframework.data.relational.core.sql.LockMode;
import org.springframework.data.relational.repository.Lock;
import org.springframework.data.repository.ListCrudRepository;

interface ProductJdbcRepository extends ListCrudRepository<Product, Long> {
    Optional<Product> findByIdAndEntityStatus(long id, EntityStatus entityStatus);

    @Lock(LockMode.PESSIMISTIC_WRITE)
    Optional<Product> findWithLockByIdAndEntityStatus(long id, EntityStatus entityStatus);

    @Lock(LockMode.PESSIMISTIC_WRITE)
    Optional<Product> findWithLockById(long id);

    Slice<Product> findAllByEntityStatusAndIdGreaterThan(
            EntityStatus entityStatus, long lastProductId, Pageable pageable);

    Slice<Product> findAllByEntityStatusAndSaleStatusAndIdGreaterThan(
            EntityStatus entityStatus, SaleStatus saleStatus, long lastProductId, Pageable pageable);
}
