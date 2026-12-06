package com.example.commerce.adapter.driven.jpa.product;

import com.example.commerce.application.domain.product.Product;
import com.example.commerce.application.port.driven.product.ProductRepository;

class ProductJpaAdapter implements ProductRepository {
    private final ProductJpaRepository repository;

    ProductJpaAdapter(ProductJpaRepository repository) {
        this.repository = repository;
    }

    @Override
    public Product save(Product product) {
        var entity = new ProductJpaEntity(product);

        return repository.saveAndFlush(entity).toDomain();
    }
}
