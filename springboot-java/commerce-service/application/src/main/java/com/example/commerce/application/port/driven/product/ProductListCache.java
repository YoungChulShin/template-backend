package com.example.commerce.application.port.driven.product;

import com.example.commerce.application.domain.product.ProductPage;
import com.example.commerce.application.domain.product.ProductSearch;
import java.util.function.Supplier;

/** 상품 목록 조회 캐시 */
public interface ProductListCache {
    ProductPage getOrLoad(ProductSearch search, Supplier<ProductPage> loader);
}
