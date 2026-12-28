package com.example.commerce.adapter.out.jdbc.product;

import com.example.commerce.adapter.out.jdbc.support.conversion.StoredMoney;
import com.example.commerce.application.domain.EntityStatus;
import com.example.commerce.application.domain.product.Product;
import com.example.commerce.application.domain.product.ProductSearch;
import com.example.commerce.application.domain.product.exception.ProductNotFoundException;
import com.example.commerce.application.port.out.product.ProductRepository;
import com.example.commerce.application.support.cache.CacheManagers;
import com.example.commerce.application.support.cache.CacheNames;
import com.example.commerce.application.support.page.Slice;
import java.util.Optional;
import org.springframework.cache.annotation.CacheEvict;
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
        return repository.findByIdAndEntityStatus(id, EntityStatus.ACTIVE);
    }

    /** 트랜잭션이 없으면 읽자마자 잠금이 풀리므로 쓰기 트랜잭션 안에서만 부를 수 있다. */
    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public Optional<Product> findByIdForUpdate(long id) {
        requireWritableTransaction();

        return repository.findWithLockByIdAndEntityStatus(id, EntityStatus.ACTIVE);
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public Optional<Product> findByIdForUpdateIncludingDeleted(long id) {
        requireWritableTransaction();

        return repository.findWithLockById(id);
    }

    @Override
    public Slice<Product> findAll(ProductSearch search) {
        // 앞의 상품을 건너뛰며 읽지 않도록 항상 첫 페이지를 읽고, 시작 위치는 상품 ID 조건으로 정한다.
        var pageable = PageRequest.of(0, search.size(), Sort.by("id"));
        long lastProductId = search.lastProductId().orElse(0L);
        var result = search.saleStatus()
                .map(status -> repository.findAllByEntityStatusAndSaleStatusAndIdGreaterThan(
                        EntityStatus.ACTIVE, status, lastProductId, pageable))
                .orElseGet(() ->
                        repository.findAllByEntityStatusAndIdGreaterThan(EntityStatus.ACTIVE, lastProductId, pageable));

        return new Slice<>(result.getContent(), result.hasNext());
    }

    @Override
    public Product save(Product product) {
        Assert.isNull(product.getId(), "새 상품만 등록할 수 있습니다.");
        StoredMoney.requireStorable(product.getPrice(), PRICE);

        return reload(repository.save(product));
    }

    /** 정보 수정, 판매 상태 변경, 삭제, 주문, 취소가 모두 이 메서드로 저장하므로 여기에서 상품 캐시를 지운다. */
    @Override
    @CacheEvict(cacheManager = CacheManagers.SHARED, cacheNames = CacheNames.PRODUCT_DETAIL, key = "#product.id")
    @Transactional(propagation = Propagation.MANDATORY)
    public Product update(Product product) {
        Assert.notNull(product.getId(), "저장된 상품만 수정할 수 있습니다.");
        requireWritableTransaction();
        StoredMoney.requireStorable(product.getPrice(), PRICE);

        if (!repository.existsById(product.getId())) {
            throw new ProductNotFoundException();
        }

        return reload(repository.save(product));
    }

    private static void requireWritableTransaction() {
        Assert.state(!TransactionSynchronizationManager.isCurrentTransactionReadOnly(), "상품을 수정하려면 쓰기 트랜잭션이 필요합니다.");
    }

    /** 저장된 컬럼 값(금액 자릿수 등)으로 다시 읽어 반환한다. */
    private Product reload(Product saved) {
        return repository.findById(saved.getId()).orElseThrow();
    }
}
