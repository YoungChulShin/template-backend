package com.example.commerce.application.domain.product;

import com.example.commerce.application.domain.shared.Money;
import lombok.Getter;
import org.springframework.util.Assert;

@Getter
public final class Product {
    private final Long id;
    private final String name;
    private final Money price;
    private final int stockQuantity;
    private final SaleStatus saleStatus;

    private Product(RegisterProductCommand command) {
        Assert.hasText(command.name(), "상품 이름은 필수입니다.");
        Assert.notNull(command.price(), "상품 가격은 필수입니다.");
        Assert.isTrue(command.stockQuantity() >= 0, "상품 재고 수량은 0 이상이어야 합니다.");

        this.id = null;
        this.name = command.name();
        this.price = command.price();
        this.stockQuantity = command.stockQuantity();
        this.saleStatus = SaleStatus.ON_SALE;
    }

    public static Product register(RegisterProductCommand command) {
        Assert.notNull(command, "상품 등록 명령은 필수입니다.");

        return new Product(command);
    }
}
