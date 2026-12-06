package com.example.commerce.application.port.driven.product;

import com.example.commerce.application.domain.product.Product;
import java.util.ArrayList;
import java.util.List;

public final class FakeProductRepository implements ProductRepository {
    private final Product saveResult;
    private final List<Product> saveRequests = new ArrayList<>();

    public FakeProductRepository(Product saveResult) {
        this.saveResult = saveResult;
    }

    @Override
    public Product save(Product product) {
        saveRequests.add(product);
        return saveResult;
    }

    public List<Product> saveRequests() {
        return List.copyOf(saveRequests);
    }
}
