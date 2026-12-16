package com.example.commerce.adapter.out.jpa.product;

import com.example.commerce.application.domain.product.Product;
import com.example.commerce.application.domain.product.SaleStatus;
import com.example.commerce.application.domain.shared.Money;
import com.example.commerce.application.port.out.product.ProductSnapshot;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.math.BigDecimal;
import org.springframework.util.Assert;

@Entity
@Table(name = "products")
class ProductJpaEntity {
    private static final int PRICE_PRECISION = 19;
    private static final int PRICE_SCALE = 2;
    private static final BigDecimal PRICE_UPPER_BOUND = BigDecimal.TEN.pow(PRICE_PRECISION - PRICE_SCALE);

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private String name;

    @Column(nullable = false, precision = PRICE_PRECISION, scale = PRICE_SCALE)
    private BigDecimal price;

    @Column(name = "stock_quantity", nullable = false)
    private int stockQuantity;

    @Column(name = "sale_status", nullable = false, length = 7)
    private String saleStatus;

    @Version
    @Column(nullable = false)
    private Long version;

    protected ProductJpaEntity() {}

    ProductJpaEntity(Product product, Long version) {
        id = product.getId();
        name = product.getName();
        price = toStoredPrice(product.getPrice());
        stockQuantity = product.getStockQuantity();
        saleStatus = product.getSaleStatus().name();
        this.version = version;
    }

    Product toDomain() {
        return Product.of(id, name, Money.of(price), stockQuantity, SaleStatus.valueOf(saleStatus));
    }

    ProductSnapshot toSnapshot() {
        return new ProductSnapshot(toDomain(), version);
    }

    private static BigDecimal toStoredPrice(Money price) {
        var amount = price.getAmount();
        Assert.isTrue(amount.compareTo(PRICE_UPPER_BOUND) < 0, "상품 가격이 저장 가능한 최대 금액을 초과했습니다.");
        Assert.isTrue(amount.stripTrailingZeros().scale() <= PRICE_SCALE, "상품 가격은 소수 둘째 자리까지 저장할 수 있습니다.");

        return amount.setScale(PRICE_SCALE);
    }
}
