package com.example.commerce.application.port.driving.product;

import com.example.commerce.application.domain.product.Product;
import com.example.commerce.application.domain.product.RegisterProductCommand;
import com.example.commerce.application.domain.product.UpdateProductCommand;

/** 운영자의 상품 관리 */
public interface ProductManager {
    Product register(RegisterProductCommand command);

    Product updateInfo(long productId, UpdateProductCommand command);

    void stopSale(long productId);

    void resumeSale(long productId);
}
