package com.example.commerce.application.service.product;

import com.example.commerce.application.domain.product.Product;
import com.example.commerce.application.domain.product.ProductNotFoundException;
import com.example.commerce.application.domain.product.ProductPage;
import com.example.commerce.application.domain.product.ProductSearch;
import com.example.commerce.application.port.driven.product.ProductListCache;
import com.example.commerce.application.port.driven.product.ProductRepository;
import com.example.commerce.application.port.driving.product.ProductFinder;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class ProductFinderService implements ProductFinder {
    private final ProductRepository productRepository;
    private final Optional<ProductListCache> productListCache;

    @Override
    @Transactional(readOnly = true)
    public Product find(long productId) {
        return productRepository.findById(productId).orElseThrow(ProductNotFoundException::new);
    }

    @Override
    @Transactional(readOnly = true)
    public ProductPage findAll(ProductSearch search) {
        return productListCache
                .map(cache -> cache.getOrLoad(search, () -> productRepository.findAll(search)))
                .orElseGet(() -> productRepository.findAll(search));
    }
}
