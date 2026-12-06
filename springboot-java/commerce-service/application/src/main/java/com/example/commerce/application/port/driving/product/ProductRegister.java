package com.example.commerce.application.port.driving.product;

import com.example.commerce.application.domain.product.Product;
import com.example.commerce.application.domain.product.RegisterProductCommand;

/** 상품 등록 */
public interface ProductRegister {
    Product register(RegisterProductCommand command);
}
