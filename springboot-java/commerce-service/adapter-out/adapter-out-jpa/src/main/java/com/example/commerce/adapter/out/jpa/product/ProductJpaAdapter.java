package com.example.commerce.adapter.out.jpa.product;

import com.example.commerce.application.domain.product.Product;
import com.example.commerce.application.domain.product.ProductNotFoundException;
import com.example.commerce.application.domain.product.ProductPage;
import com.example.commerce.application.domain.product.ProductSearch;
import com.example.commerce.application.port.out.product.ProductRepository;
import java.util.Optional;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronizationManager;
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

        return repository.saveAndFlush(new ProductJpaEntity(product)).toDomain();
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public Product update(Product product) {
        Assert.notNull(product.getId(), "저장된 상품만 수정할 수 있습니다.");
        Assert.state(!TransactionSynchronizationManager.isCurrentTransactionReadOnly(), "상품을 수정하려면 쓰기 트랜잭션이 필요합니다.");

        var entity = repository.findById(product.getId()).orElseThrow(ProductNotFoundException::new);
        entity.applyChanges(product);
        repository.flush();

        return entity.toDomain();
    }
}
