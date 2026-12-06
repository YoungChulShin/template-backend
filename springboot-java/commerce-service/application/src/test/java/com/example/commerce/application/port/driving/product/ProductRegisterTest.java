package com.example.commerce.application.port.driving.product;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.commerce.application.domain.product.Product;
import com.example.commerce.application.domain.product.RegisterProductCommand;
import com.example.commerce.application.domain.product.SaleStatus;
import com.example.commerce.application.domain.shared.Money;
import com.example.commerce.application.port.driven.product.FakeProductRepository;
import com.example.commerce.application.service.product.ProductRegisterService;
import java.math.BigDecimal;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@DisplayName("상품 등록 포트")
class ProductRegisterTest {
    @Test
    @DisplayName("판매 중으로 생성한 상품을 저장하고 저장소가 반환한 상품을 돌려준다")
    void savesNewProductAndReturnsRepositoryResult() {
        var command = new RegisterProductCommand("텀블러", Money.of(new BigDecimal("12500.50")), 20);
        var savedProduct = Product.register(command);
        var repository = new FakeProductRepository(savedProduct);
        ProductRegister productRegister = new ProductRegisterService(repository);

        var result = productRegister.register(command);

        assertThat(repository.saveRequests()).singleElement().satisfies(product -> {
            assertThat(product.getName()).isEqualTo(command.name());
            assertThat(product.getPrice()).isEqualTo(command.price());
            assertThat(product.getStockQuantity()).isEqualTo(command.stockQuantity());
            assertThat(product.getSaleStatus()).isEqualTo(SaleStatus.ON_SALE);
        });
        assertThat(result).isSameAs(savedProduct);
    }
}
