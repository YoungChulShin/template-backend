package com.example.commerce.application.domain.product;

import com.example.commerce.application.domain.product.exception.InsufficientStockException;
import com.example.commerce.application.domain.product.exception.ProductNotOnSaleException;
import com.example.commerce.application.domain.shared.Money;
import lombok.Getter;
import org.springframework.data.annotation.Id;
import org.springframework.data.relational.core.mapping.Table;
import org.springframework.util.Assert;

@Getter
@Table("products")
public final class Product {
    @Id
    private final Long id;

    private String name;
    private Money price;
    private int stockQuantity;
    private SaleStatus saleStatus;

    private Product(Long id, String name, Money price, int stockQuantity, SaleStatus saleStatus) {
        Assert.isTrue(id == null || id > 0, "상품 ID는 0보다 커야 합니다.");
        validateInfo(name, price);
        Assert.isTrue(stockQuantity >= 0, "상품 재고 수량은 0 이상이어야 합니다.");
        Assert.notNull(saleStatus, "상품 판매 상태는 필수입니다.");

        this.id = id;
        this.name = name;
        this.price = price;
        this.stockQuantity = stockQuantity;
        this.saleStatus = saleStatus;
    }

    public static Product register(RegisterProductCommand command) {
        Assert.notNull(command, "상품 등록 명령은 필수입니다.");

        return new Product(null, command.name(), command.price(), command.stockQuantity(), SaleStatus.ON_SALE);
    }

    public static Product of(long id, String name, Money price, int stockQuantity, SaleStatus saleStatus) {
        return new Product(id, name, price, stockQuantity, saleStatus);
    }

    public void updateInfo(UpdateProductCommand command) {
        Assert.notNull(command, "상품 수정 명령은 필수입니다.");
        validateInfo(command.name(), command.price());

        this.name = command.name();
        this.price = command.price();
    }

    public void stopSale() {
        this.saleStatus = SaleStatus.STOPPED;
    }

    public void resumeSale() {
        this.saleStatus = SaleStatus.ON_SALE;
    }

    public void decreaseStock(int quantity) {
        Assert.isTrue(quantity > 0, "주문 수량은 1 이상이어야 합니다.");

        if (saleStatus != SaleStatus.ON_SALE) {
            throw new ProductNotOnSaleException();
        }

        if (stockQuantity < quantity) {
            throw new InsufficientStockException();
        }

        stockQuantity -= quantity;
    }

    /** 취소된 주문의 수량만큼 재고를 되돌린다. 판매 중지 상품도 복원한다. */
    public void increaseStock(int quantity) {
        Assert.isTrue(quantity > 0, "복원 수량은 1 이상이어야 합니다.");

        stockQuantity = Math.addExact(stockQuantity, quantity);
    }

    private Product withId(Long id) {
        return new Product(id, name, price, stockQuantity, saleStatus);
    }

    private static void validateInfo(String name, Money price) {
        Assert.hasText(name, "상품 이름은 필수입니다.");
        Assert.notNull(price, "상품 가격은 필수입니다.");
    }
}
