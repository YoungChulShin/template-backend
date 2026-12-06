package com.example.commerce.adapter.driven.jpa.product;

import com.example.commerce.application.domain.product.Product;
import com.example.commerce.application.domain.product.ProductPage;
import com.example.commerce.application.domain.product.ProductSearch;
import com.example.commerce.application.port.driven.product.ProductRepository;
import java.util.Optional;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;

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
    public ProductPage findAll(ProductSearch search) {
        var pageable = PageRequest.of(search.page(), search.size(), Sort.by("id"));
        var result = search.saleStatus()
                .map(status -> repository.findAllBySaleStatus(status.name(), pageable))
                .orElseGet(() -> repository.findAll(pageable));
        var items = result.getContent().stream().map(ProductJpaEntity::toDomain).toList();

        return new ProductPage(items, search.page(), search.size(), result.getTotalElements());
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
