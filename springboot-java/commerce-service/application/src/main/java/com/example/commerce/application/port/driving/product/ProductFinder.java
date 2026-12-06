package com.example.commerce.application.port.driving.product;

import com.example.commerce.application.domain.product.Product;

/** 상품 조회 */
public interface ProductFinder {
    Product find(long productId);
}
