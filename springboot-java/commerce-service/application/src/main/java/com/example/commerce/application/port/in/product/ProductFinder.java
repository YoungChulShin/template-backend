package com.example.commerce.application.port.in.product;

import com.example.commerce.application.domain.product.Product;
import com.example.commerce.application.domain.product.ProductDetail;
import com.example.commerce.application.domain.product.ProductSearch;
import com.example.commerce.application.support.page.Slice;

/** 상품 조회 */
public interface ProductFinder {
    /** 화면에 보여 줄 때 쓴다. 캐시한 값을 반환할 수 있다. */
    ProductDetail findDetail(long productId);

    Slice<Product> findAll(ProductSearch search);
}
