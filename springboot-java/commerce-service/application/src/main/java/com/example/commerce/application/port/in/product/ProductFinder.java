package com.example.commerce.application.port.in.product;

import com.example.commerce.application.domain.product.Product;
import com.example.commerce.application.domain.product.ProductPage;
import com.example.commerce.application.domain.product.ProductSearch;
import com.example.commerce.application.port.out.product.ProductSnapshot;

/** 상품 조회 */
public interface ProductFinder {
    Product find(Long productId);

    ProductSnapshot findForChange(Long productId);

    ProductPage findAll(ProductSearch search);
}
