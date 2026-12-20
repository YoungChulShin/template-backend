package com.example.commerce.application.port.in.product;

import com.example.commerce.application.domain.product.Product;
import com.example.commerce.application.domain.product.ProductSearch;
import com.example.commerce.application.support.page.Page;

/** 상품 조회 */
public interface ProductFinder {
    Product find(Long productId);

    Page<Product> findAll(ProductSearch search);
}
