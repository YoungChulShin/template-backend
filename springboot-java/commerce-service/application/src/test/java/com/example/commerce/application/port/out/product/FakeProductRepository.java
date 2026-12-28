package com.example.commerce.application.port.out.product;

import com.example.commerce.application.domain.product.Product;
import com.example.commerce.application.domain.product.ProductSearch;
import com.example.commerce.application.support.page.Slice;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

public final class FakeProductRepository implements ProductRepository {
    private final Product saveResult;
    private final List<Product> saveRequests = new ArrayList<>();
    private final List<Product> updateRequests = new ArrayList<>();
    private Product savedProduct;

    public FakeProductRepository(Product saveResult) {
        this(saveResult, null);
    }

    public FakeProductRepository(Product saveResult, Product savedProduct) {
        this.saveResult = saveResult;
        this.savedProduct = savedProduct;
    }

    @Override
    public Optional<Product> findById(long id) {
        return findByIdForUpdateIncludingDeleted(id).filter(product -> !product.isDeleted());
    }

    @Override
    public Optional<Product> findByIdForUpdate(long id) {
        return findById(id);
    }

    @Override
    public Optional<Product> findByIdForUpdateIncludingDeleted(long id) {
        return Optional.ofNullable(savedProduct).filter(product -> Objects.equals(product.getId(), id));
    }

    @Override
    public Slice<Product> findAll(ProductSearch search) {
        var products = Optional.ofNullable(savedProduct)
                .filter(product -> !product.isDeleted())
                .filter(product -> search.saleStatus()
                        .map(status -> status == product.getSaleStatus())
                        .orElse(true))
                .filter(product -> product.getId() > search.lastProductId().orElse(0L))
                .stream()
                .toList();

        return new Slice<>(products, false);
    }

    @Override
    public Product save(Product product) {
        saveRequests.add(product);
        savedProduct = saveResult;
        return saveResult;
    }

    public List<Product> saveRequests() {
        return List.copyOf(saveRequests);
    }

    @Override
    public Product update(Product product) {
        updateRequests.add(product);
        savedProduct = saveResult;
        return saveResult;
    }

    public List<Product> updateRequests() {
        return List.copyOf(updateRequests);
    }
}
