package com.example.commerce.adapter.out.jdbc.product;

import com.example.commerce.adapter.out.jdbc.StoredMoney;
import com.example.commerce.application.domain.product.Product;
import com.example.commerce.application.domain.product.ProductSearch;
import com.example.commerce.application.domain.product.exception.ProductNotFoundException;
import com.example.commerce.application.port.out.product.ProductRepository;
import com.example.commerce.application.support.page.Page;
import java.util.Optional;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.util.Assert;

class ProductJdbcAdapter implements ProductRepository {
    private static final String PRICE = "상품 가격";

    private final ProductJdbcRepository repository;

    ProductJdbcAdapter(ProductJdbcRepository repository) {
        this.repository = repository;
    }

    @Override
    public Optional<Product> findById(long id) {
        return repository.findById(id);
    }

    @Override
    public Page<Product> findAll(ProductSearch search) {
        var pageable = PageRequest.of(search.page(), search.size(), Sort.by("id"));
        var result = search.saleStatus()
                .map(status -> repository.findAllBySaleStatus(status, pageable))
                .orElseGet(() -> repository.findAll(pageable));

        return new Page<>(result.getContent(), search.page(), search.size(), result.getTotalElements());
    }

    @Override
    public Product save(Product product) {
        Assert.isNull(product.getId(), "새 상품만 등록할 수 있습니다.");
        StoredMoney.requireStorable(product.getPrice(), PRICE);

        return reload(repository.save(product));
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public Product update(Product product) {
        Assert.notNull(product.getId(), "저장된 상품만 수정할 수 있습니다.");
        Assert.state(!TransactionSynchronizationManager.isCurrentTransactionReadOnly(), "상품을 수정하려면 쓰기 트랜잭션이 필요합니다.");
        StoredMoney.requireStorable(product.getPrice(), PRICE);

        if (!repository.existsById(product.getId())) {
            throw new ProductNotFoundException();
        }

        return reload(repository.save(product));
    }

    /** 저장된 컬럼 값(금액 자릿수 등)으로 다시 읽어 반환한다. */
    private Product reload(Product saved) {
        return repository.findById(saved.getId()).orElseThrow();
    }
}
