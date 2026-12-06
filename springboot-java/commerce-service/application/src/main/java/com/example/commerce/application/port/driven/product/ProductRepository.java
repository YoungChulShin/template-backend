package com.example.commerce.application.port.driven.product;

import com.example.commerce.application.domain.product.Product;

/** 상품 저장 */
public interface ProductRepository {
    Product save(Product product);
}
