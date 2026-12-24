package com.example.commerce.adapter.out.jdbc.product;

import com.example.commerce.application.domain.product.Product;
import com.example.commerce.application.domain.product.SaleStatus;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Slice;
import org.springframework.data.repository.ListCrudRepository;

interface ProductJdbcRepository extends ListCrudRepository<Product, Long> {
    Slice<Product> findAllByIdGreaterThan(long lastProductId, Pageable pageable);

    Slice<Product> findAllBySaleStatusAndIdGreaterThan(SaleStatus saleStatus, long lastProductId, Pageable pageable);
}
