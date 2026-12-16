package com.example.commerce.application.port.out.product;

import com.example.commerce.application.domain.product.Product;

/** 변경할 상품과 조회 시점의 저장 버전 */
public record ProductSnapshot(Product product, long version) {}
