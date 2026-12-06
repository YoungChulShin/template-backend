package com.example.commerce.application.service.product;

import com.example.commerce.application.domain.product.Product;
import com.example.commerce.application.domain.product.RegisterProductCommand;
import com.example.commerce.application.port.driven.product.ProductRepository;
import com.example.commerce.application.port.driving.product.ProductRegister;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class ProductRegisterService implements ProductRegister {
    private final ProductRepository productRepository;

    @Override
    @Transactional
    public Product register(RegisterProductCommand command) {
        var product = Product.register(command);

        return productRepository.save(product);
    }
}
