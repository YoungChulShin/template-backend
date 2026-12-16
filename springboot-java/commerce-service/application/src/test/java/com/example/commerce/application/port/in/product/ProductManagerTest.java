package com.example.commerce.application.port.in.product;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;

import com.example.commerce.application.domain.error.ErrorCode;
import com.example.commerce.application.domain.product.Product;
import com.example.commerce.application.domain.product.ProductCatalogChanged;
import com.example.commerce.application.domain.product.ProductNotFoundException;
import com.example.commerce.application.domain.product.RegisterProductCommand;
import com.example.commerce.application.domain.product.SaleStatus;
import com.example.commerce.application.domain.product.UpdateProductCommand;
import com.example.commerce.application.domain.shared.Money;
import com.example.commerce.application.port.out.product.FakeProductRepository;
import com.example.commerce.application.port.out.product.ProductSnapshot;
import com.example.commerce.application.service.product.ProductManagerService;
import com.example.commerce.application.service.product.ProductQueryService;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Optional;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@DisplayName("상품 관리 포트")
class ProductManagerTest {
    @Test
    @DisplayName("판매 중으로 생성한 상품을 저장하고 저장소가 반환한 상품을 돌려준다")
    void savesNewProductAndReturnsRepositoryResult() {
        var command = new RegisterProductCommand("텀블러", Money.of(new BigDecimal("12500.50")), 20);
        var savedProduct = Product.register(command);
        var repository = new FakeProductRepository(savedProduct);
        var events = new ArrayList<Object>();
        var productFinder = new ProductQueryService(repository, Optional.empty());
        ProductManager productManager = new ProductManagerService(repository, productFinder, events::add);

        var result = productManager.register(command);

        assertThat(repository.saveRequests()).singleElement().satisfies(product -> {
            assertThat(product.getName()).isEqualTo(command.name());
            assertThat(product.getPrice()).isEqualTo(command.price());
            assertThat(product.getStockQuantity()).isEqualTo(command.stockQuantity());
            assertThat(product.getSaleStatus()).isEqualTo(SaleStatus.ON_SALE);
        });
        assertThat(result).isSameAs(savedProduct);
        assertThat(events).containsExactly(new ProductCatalogChanged());
    }

    @Test
    @DisplayName("기존 상품의 이름과 가격을 수정해 저장하고 저장소의 결과를 반환한다")
    void updatesProductInfo() {
        var product = Product.of(42L, "텀블러", Money.of(BigDecimal.TEN), 20, SaleStatus.STOPPED);
        var repository = new FakeProductRepository(product, product);
        var events = new ArrayList<Object>();
        var productFinder = new ProductQueryService(repository, Optional.empty());
        ProductManager productManager = new ProductManagerService(repository, productFinder, events::add);
        var newPrice = Money.of(new BigDecimal("11000.00"));

        var result = productManager.updateInfo(42L, new UpdateProductCommand("보온 텀블러", newPrice));

        assertThat(repository.updateRequests()).containsExactly(new ProductSnapshot(product, 0L));
        assertThat(result).isSameAs(product);
        assertThat(result.getName()).isEqualTo("보온 텀블러");
        assertThat(result.getPrice()).isEqualTo(newPrice);
        assertThat(result.getStockQuantity()).isEqualTo(20);
        assertThat(result.getSaleStatus()).isEqualTo(SaleStatus.STOPPED);
        assertThat(events).containsExactly(new ProductCatalogChanged());
    }

    @Test
    @DisplayName("없는 상품은 상품 없음 오류를 반환하고 저장하지 않는다")
    void rejectsMissingProduct() {
        var product = Product.of(42L, "텀블러", Money.of(BigDecimal.TEN), 20, SaleStatus.ON_SALE);
        var repository = new FakeProductRepository(product);
        var events = new ArrayList<Object>();
        var productFinder = new ProductQueryService(repository, Optional.empty());
        ProductManager productManager = new ProductManagerService(repository, productFinder, events::add);
        var command = new UpdateProductCommand("보온 텀블러", Money.of(BigDecimal.ONE));

        assertThatExceptionOfType(ProductNotFoundException.class)
                .isThrownBy(() -> productManager.updateInfo(42L, command))
                .satisfies(exception -> assertThat(exception.getErrorCode()).isEqualTo(ErrorCode.PRODUCT_NOT_FOUND));
        assertThat(repository.saveRequests()).isEmpty();
        assertThat(repository.updateRequests()).isEmpty();
        assertThat(events).isEmpty();
    }
}
