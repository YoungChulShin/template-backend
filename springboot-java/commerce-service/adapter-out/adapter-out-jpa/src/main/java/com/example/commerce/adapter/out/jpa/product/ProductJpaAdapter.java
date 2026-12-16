package com.example.commerce.adapter.out.jpa.product;

import com.example.commerce.application.domain.product.Product;
import com.example.commerce.application.domain.product.ProductConcurrentModificationException;
import com.example.commerce.application.domain.product.ProductPage;
import com.example.commerce.application.domain.product.ProductSearch;
import com.example.commerce.application.port.out.product.ProductRepository;
import com.example.commerce.application.port.out.product.ProductSnapshot;
import java.util.Optional;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.util.Assert;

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
    public Optional<ProductSnapshot> findSnapshotById(long id) {
        return repository.findById(id).map(ProductJpaEntity::toSnapshot);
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
    public Product save(Product product) {
        Assert.isNull(product.getId(), "새 상품만 등록할 수 있습니다.");

        return repository.saveAndFlush(new ProductJpaEntity(product, null)).toDomain();
    }

    @Override
    public Product update(ProductSnapshot snapshot) {
        var product = snapshot.product();
        Assert.notNull(product.getId(), "저장된 상품만 수정할 수 있습니다.");

        try {
            return repository
                    .saveAndFlush(new ProductJpaEntity(product, snapshot.version()))
                    .toDomain();
        } catch (OptimisticLockingFailureException exception) {
            throw new ProductConcurrentModificationException(exception);
        }
    }
}
