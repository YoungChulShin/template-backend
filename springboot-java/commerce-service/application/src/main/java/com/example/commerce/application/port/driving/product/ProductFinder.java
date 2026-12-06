package com.example.commerce.application.port.driving.product;

import com.example.commerce.application.domain.product.Product;
import com.example.commerce.application.domain.product.ProductPage;
import com.example.commerce.application.domain.product.ProductSearch;

/** 상품 조회 */
public interface ProductFinder {
    Product find(long productId);

    ProductPage findAll(ProductSearch search);
}
