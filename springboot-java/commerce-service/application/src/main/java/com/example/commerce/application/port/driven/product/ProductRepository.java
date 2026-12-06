package com.example.commerce.application.port.driven.product;

import com.example.commerce.application.domain.product.Product;
import java.util.Optional;

/** 상품 저장 및 조회 */
public interface ProductRepository {
    Optional<Product> findById(long id);

    /** 현재 트랜잭션에서 상품을 수정할 수 있도록 잠그고 조회한다. */
    Optional<Product> findByIdForUpdate(long id);

    Product save(Product product);
}
