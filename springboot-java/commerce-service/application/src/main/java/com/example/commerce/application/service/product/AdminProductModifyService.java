package com.example.commerce.application.service.product;

import com.example.commerce.application.domain.product.Product;
import com.example.commerce.application.domain.product.RegisterProductCommand;
import com.example.commerce.application.domain.product.UpdateProductCommand;
import com.example.commerce.application.domain.product.exception.ProductNotFoundException;
import com.example.commerce.application.port.in.product.AdminProductManager;
import com.example.commerce.application.port.out.product.ProductRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class AdminProductModifyService implements AdminProductManager {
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
        var product = findForUpdate(productId);
        product.updateInfo(command);

        return productRepository.update(product);
    }

    @Override
    @Transactional
    public void stopSale(long productId) {
        var product = findForUpdate(productId);
        if (product.stopSale()) {
            productRepository.update(product);
        }
    }

    @Override
    @Transactional
    public void resumeSale(long productId) {
        var product = findForUpdate(productId);
        if (product.resumeSale()) {
            productRepository.update(product);
        }
    }

    @Override
    @Transactional
    public void delete(long productId) {
        var product = findForUpdate(productId);
        product.delete();

        productRepository.update(product);
    }

    private Product findForUpdate(long productId) {
        return productRepository.findByIdForUpdate(productId).orElseThrow(ProductNotFoundException::new);
    }
}
