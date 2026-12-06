package com.example.commerce.adapter.driven.jpa.product;

import com.example.commerce.application.domain.product.Product;
import com.example.commerce.application.port.driven.product.ProductRepository;
import java.util.Optional;

class ProductJpaAdapter implements ProductRepository {
    private final ProductJpaRepository repository;

    ProductJpaAdapter(ProductJpaRepository repository) {
        this.repository = repository;
    }

    @Override
    public Optional<Product> findById(long id) {
        return repository.findById(id).map(ProductJpaEntity::toDomain);
    }

    @Override
    public Optional<Product> findByIdForUpdate(long id) {
        return repository.findForUpdateById(id).map(ProductJpaEntity::toDomain);
    }

    @Override
    public Product save(Product product) {
        var entity = new ProductJpaEntity(product);

        return repository.saveAndFlush(entity).toDomain();
    }
}
