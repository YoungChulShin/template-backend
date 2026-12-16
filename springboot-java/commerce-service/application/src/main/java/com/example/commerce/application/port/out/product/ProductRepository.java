package com.example.commerce.application.port.out.product;

import com.example.commerce.application.domain.product.Product;
import com.example.commerce.application.domain.product.ProductPage;
import com.example.commerce.application.domain.product.ProductSearch;
import java.util.Optional;

/** 상품 저장 및 조회 */
public interface ProductRepository {
    Optional<Product> findById(long id);

    Optional<ProductSnapshot> findSnapshotById(long id);

    ProductPage findAll(ProductSearch search);

    Product save(Product product);

    Product update(ProductSnapshot snapshot);
}
