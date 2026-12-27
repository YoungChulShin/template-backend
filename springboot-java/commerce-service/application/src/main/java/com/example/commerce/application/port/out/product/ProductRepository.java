package com.example.commerce.application.port.out.product;

import com.example.commerce.application.domain.product.Product;
import com.example.commerce.application.domain.product.ProductSearch;
import com.example.commerce.application.support.page.Slice;
import java.util.Optional;

/** 상품 저장 및 조회 */
public interface ProductRepository {
    Optional<Product> findById(long id);

    /**
     * 변경할 상품을 읽으면서 쓰기 트랜잭션이 끝날 때까지 잠근다. 같은 상품을 변경하려는 다른 요청은 기다린다.
     * 여러 상품을 잠글 때는 교착을 막기 위해 상품 ID 순서로 부른다.
     */
    Optional<Product> findByIdForUpdate(long id);

    Slice<Product> findAll(ProductSearch search);

    Product save(Product product);

    /** 같은 쓰기 트랜잭션에서 {@link #findByIdForUpdate}로 읽은 상품의 변경을 저장한다. */
    Product update(Product product);
}
