package com.example.commerce.application.service.product;

import com.example.commerce.application.domain.product.Product;
import com.example.commerce.application.domain.product.ProductNotFoundException;
import com.example.commerce.application.domain.product.RegisterProductCommand;
import com.example.commerce.application.domain.product.UpdateProductCommand;
import com.example.commerce.application.port.driven.product.ProductRepository;
import com.example.commerce.application.port.driving.product.ProductManager;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class ProductManagerService implements ProductManager {
    private final ProductRepository productRepository;

    @Override
    @Transactional
    public Product register(RegisterProductCommand command) {
        var product = Product.register(command);

        return productRepository.save(product);
    }

    @Override
    @Transactional
    public Product updateInfo(long productId, UpdateProductCommand command) {
        var product = productRepository.findByIdForUpdate(productId).orElseThrow(ProductNotFoundException::new);
        product.updateInfo(command);

        return productRepository.save(product);
    }
}
