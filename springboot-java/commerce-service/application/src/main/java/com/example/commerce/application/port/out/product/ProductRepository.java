package com.example.commerce.application.port.out.product;

import com.example.commerce.application.domain.product.Product;
import com.example.commerce.application.domain.product.ProductPage;
import com.example.commerce.application.domain.product.ProductSearch;
import java.util.Optional;

/** 상품 저장 및 조회 */
public interface ProductRepository {
    Optional<Product> findById(long id);

    ProductPage findAll(ProductSearch search);

    Product save(Product product);

    /** 같은 쓰기 트랜잭션에서 조회한 상품의 변경을 저장한다. */
    Product update(Product product);
}
