package com.example.commerce.application.domain.product;

import com.example.commerce.application.domain.StatefulEntity;
import com.example.commerce.application.domain.product.exception.InsufficientStockException;
import com.example.commerce.application.domain.product.exception.ProductNotOnSaleException;
import com.example.commerce.application.domain.shared.Money;
import lombok.Getter;
import org.springframework.data.relational.core.mapping.Table;
import org.springframework.util.Assert;

@Getter
@Table("products")
public final class Product extends StatefulEntity {
    private String name;
    private Money price;
    private int stockQuantity;
    private SaleStatus saleStatus;

    private Product(Long id, String name, Money price, int stockQuantity, SaleStatus saleStatus) {
        super(id);
        validateInfo(name, price);
        Assert.isTrue(stockQuantity >= 0, "상품 재고 수량은 0 이상이어야 합니다.");
        Assert.notNull(saleStatus, "상품 판매 상태는 필수입니다.");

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

    /** @return 판매 중이던 상품을 중지했으면 {@code true}, 이미 중지됐으면 {@code false} */
    public boolean stopSale() {
        return changeSaleStatus(SaleStatus.STOPPED);
    }

    /** @return 중지됐던 상품을 다시 판매하면 {@code true}, 이미 판매 중이면 {@code false} */
    public boolean resumeSale() {
        return changeSaleStatus(SaleStatus.ON_SALE);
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

    /** 취소된 주문의 수량만큼 재고를 되돌린다. 판매 중지되거나 삭제된 상품도 복원한다. */
    public void increaseStock(int quantity) {
        Assert.isTrue(quantity > 0, "복원 수량은 1 이상이어야 합니다.");

        stockQuantity = Math.addExact(stockQuantity, quantity);
    }

    private boolean changeSaleStatus(SaleStatus saleStatus) {
        var changed = this.saleStatus != saleStatus;
        this.saleStatus = saleStatus;

        return changed;
    }

    private static void validateInfo(String name, Money price) {
        Assert.hasText(name, "상품 이름은 필수입니다.");
        Assert.notNull(price, "상품 가격은 필수입니다.");
    }
}
