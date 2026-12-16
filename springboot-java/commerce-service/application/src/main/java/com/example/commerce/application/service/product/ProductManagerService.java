package com.example.commerce.application.service.product;

import com.example.commerce.application.domain.product.Product;
import com.example.commerce.application.domain.product.ProductCatalogChanged;
import com.example.commerce.application.domain.product.RegisterProductCommand;
import com.example.commerce.application.domain.product.UpdateProductCommand;
import com.example.commerce.application.port.in.product.ProductFinder;
import com.example.commerce.application.port.in.product.ProductManager;
import com.example.commerce.application.port.out.product.ProductRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class ProductManagerService implements ProductManager {
    private final ProductRepository productRepository;
    private final ProductFinder productFinder;
    private final ApplicationEventPublisher events;

    @Override
    @Transactional
    public Product register(RegisterProductCommand command) {
        var product = Product.register(command);

        return publishChange(productRepository.save(product));
    }

    @Override
    @Transactional
    public Product updateInfo(long productId, UpdateProductCommand command) {
        var snapshot = productFinder.findForChange(productId);
        snapshot.product().updateInfo(command);

        return publishChange(productRepository.update(snapshot));
    }

    @Override
    @Transactional
    public void stopSale(long productId) {
        var snapshot = productFinder.findForChange(productId);
        snapshot.product().stopSale();

        publishChange(productRepository.update(snapshot));
    }

    @Override
    @Transactional
    public void resumeSale(long productId) {
        var snapshot = productFinder.findForChange(productId);
        snapshot.product().resumeSale();

        publishChange(productRepository.update(snapshot));
    }

    private Product publishChange(Product product) {
        events.publishEvent(new ProductCatalogChanged());

        return product;
    }
}
