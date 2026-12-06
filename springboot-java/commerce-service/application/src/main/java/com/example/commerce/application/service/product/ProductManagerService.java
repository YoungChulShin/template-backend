package com.example.commerce.application.service.product;

import com.example.commerce.application.domain.product.Product;
import com.example.commerce.application.domain.product.ProductCatalogChanged;
import com.example.commerce.application.domain.product.ProductNotFoundException;
import com.example.commerce.application.domain.product.RegisterProductCommand;
import com.example.commerce.application.domain.product.UpdateProductCommand;
import com.example.commerce.application.port.driven.product.ProductRepository;
import com.example.commerce.application.port.driving.product.ProductManager;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class ProductManagerService implements ProductManager {
    private final ProductRepository productRepository;
    private final ApplicationEventPublisher events;

    @Override
    @Transactional
    public Product register(RegisterProductCommand command) {
        var product = Product.register(command);

        return saveAndPublishChange(product);
    }

    @Override
    @Transactional
    public Product updateInfo(long productId, UpdateProductCommand command) {
        var product = findForUpdate(productId);
        product.updateInfo(command);

        return saveAndPublishChange(product);
    }

    @Override
    @Transactional
    public void stopSale(long productId) {
        var product = findForUpdate(productId);
        product.stopSale();

        saveAndPublishChange(product);
    }

    @Override
    @Transactional
    public void resumeSale(long productId) {
        var product = findForUpdate(productId);
        product.resumeSale();

        saveAndPublishChange(product);
    }

    private Product findForUpdate(long productId) {
        return productRepository.findByIdForUpdate(productId).orElseThrow(ProductNotFoundException::new);
    }

    private Product saveAndPublishChange(Product product) {
        var saved = productRepository.save(product);
        events.publishEvent(new ProductCatalogChanged());

        return saved;
    }
}
