package com.example.commerce.adapter.out.jdbc.product;

import com.example.commerce.application.domain.product.Product;
import com.example.commerce.application.domain.product.SaleStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.repository.ListCrudRepository;
import org.springframework.data.repository.ListPagingAndSortingRepository;

interface ProductJdbcRepository
        extends ListCrudRepository<Product, Long>, ListPagingAndSortingRepository<Product, Long> {
    Page<Product> findAllBySaleStatus(SaleStatus saleStatus, Pageable pageable);
}
