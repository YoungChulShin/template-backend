package com.example.commerce.application.service.product;

import com.example.commerce.application.domain.product.Product;
import com.example.commerce.application.domain.product.ProductDetail;
import com.example.commerce.application.domain.product.ProductSearch;
import com.example.commerce.application.domain.product.exception.ProductNotFoundException;
import com.example.commerce.application.port.in.product.ProductFinder;
import com.example.commerce.application.port.out.product.ProductRepository;
import com.example.commerce.application.support.cache.CacheManagers;
import com.example.commerce.application.support.cache.CacheNames;
import com.example.commerce.application.support.page.Slice;
import lombok.RequiredArgsConstructor;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.Assert;

@Service
@RequiredArgsConstructor
public class ProductQueryService implements ProductFinder {
    private final ProductRepository productRepository;

    @Override
    @Transactional(readOnly = true)
    public Product find(Long productId) {
        Assert.notNull(productId, "상품 ID는 필수입니다.");

        return productRepository.findById(productId).orElseThrow(ProductNotFoundException::new);
    }

    @Override
    @Cacheable(cacheManager = CacheManagers.SHARED, cacheNames = CacheNames.PRODUCT_DETAIL)
    @Transactional(readOnly = true)
    public ProductDetail findDetail(long productId) {
        return ProductDetail.from(find(productId));
    }

    @Override
    @Transactional(readOnly = true)
    public Slice<Product> findAll(ProductSearch search) {
        return productRepository.findAll(search);
    }
}
