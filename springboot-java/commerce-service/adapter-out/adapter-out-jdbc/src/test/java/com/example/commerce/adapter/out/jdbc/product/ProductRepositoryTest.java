package com.example.commerce.adapter.out.jdbc.product;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

import com.example.commerce.adapter.out.jdbc.config.auditing.JdbcAuditingConfiguration;
import com.example.commerce.adapter.out.jdbc.support.conversion.JdbcConversionsConfiguration;
import com.example.commerce.application.domain.product.Product;
import com.example.commerce.application.domain.product.ProductSearch;
import com.example.commerce.application.domain.product.RegisterProductCommand;
import com.example.commerce.application.domain.product.SaleStatus;
import com.example.commerce.application.domain.product.UpdateProductCommand;
import com.example.commerce.application.domain.product.exception.ProductNotFoundException;
import com.example.commerce.application.domain.shared.Money;
import com.example.commerce.application.port.in.product.AdminProductManager;
import com.example.commerce.application.port.out.product.ProductRepository;
import com.example.commerce.application.service.product.AdminProductModifyService;
import com.example.commerce.application.service.product.ProductQueryService;
import com.example.commerce.testsupport.MySqlContainerTest;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Optional;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jdbc.test.autoconfigure.DataJdbcTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@DataJdbcTest
@ContextConfiguration(
        classes = {JdbcAuditingConfiguration.class, JdbcConversionsConfiguration.class, ProductJdbcConfiguration.class})
@Import({AdminProductModifyService.class, ProductQueryService.class})
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@DisplayName("상품 저장 포트")
class ProductRepositoryTest extends MySqlContainerTest {
    @Autowired
    private ProductRepository repository;

    @Autowired
    private ProductJdbcRepository jdbcRepository;

    @Autowired
    private AdminProductManager productManager;

    @ParameterizedTest
    @ValueSource(strings = {"12500.500", "0", "99999999999999999.99"})
    @DisplayName("상품을 저장하면 ID가 발급되고 가격과 재고를 그대로 다시 읽을 수 있다")
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void savesProductAndReturnsAssignedId(String price) {
        var product = productWithPrice(price);

        var saved = repository.save(product);

        assertThat(saved.getId()).isPositive();
        assertThat(saved.getName()).isEqualTo("텀블러");
        assertThat(saved.getPrice()).isEqualTo(product.getPrice());
        assertThat(saved.getStockQuantity()).isEqualTo(20);
        assertThat(saved.getSaleStatus()).isEqualTo(SaleStatus.ON_SALE);

        var reloaded = jdbcRepository.findById(saved.getId()).orElseThrow();
        assertThat(reloaded.getId()).isEqualTo(saved.getId());
        assertThat(reloaded.getName()).isEqualTo(saved.getName());
        assertThat(reloaded.getPrice().getAmount()).isEqualByComparingTo(new BigDecimal(price));
        assertThat(reloaded.getStockQuantity()).isEqualTo(saved.getStockQuantity());
        assertThat(reloaded.getSaleStatus()).isEqualTo(saved.getSaleStatus());
    }

    @ParameterizedTest
    @ValueSource(strings = {"0.001", "100000000000000000.00"})
    @DisplayName("금액을 정확히 저장할 수 없으면 상품을 저장하지 않는다")
    void rejectsPriceOutsideStoragePrecision(String price) {
        var product = productWithPrice(price);
        var countBefore = jdbcRepository.count();

        assertThatIllegalArgumentException().isThrownBy(() -> repository.save(product));
        assertThat(jdbcRepository.count()).isEqualTo(countBefore);
    }

    @Test
    @DisplayName("수정 서비스가 이름과 가격을 갱신하고 기존 ID, 재고와 판매 상태를 보존한다")
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void updatesProductWithinTransaction() {
        var saved = repository.save(productWithPrice("12500.50"));
        var newPrice = Money.of(new BigDecimal("11000.00"));

        var updated = productManager.updateInfo(saved.getId(), new UpdateProductCommand("보온 텀블러", newPrice));

        assertThat(updated.getId()).isEqualTo(saved.getId());
        var reloaded = jdbcRepository.findById(saved.getId()).orElseThrow();
        assertThat(reloaded.getName()).isEqualTo("보온 텀블러");
        assertThat(reloaded.getPrice()).isEqualTo(newPrice);
        assertThat(reloaded.getStockQuantity()).isEqualTo(saved.getStockQuantity());
        assertThat(reloaded.getSaleStatus()).isEqualTo(saved.getSaleStatus());
    }

    @Test
    @DisplayName("저장하면 생성 시각과 수정 시각이 같고, 수정하면 수정 시각만 바뀐다")
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void recordsCreatedAndUpdatedAt() {
        var before = Instant.now().truncatedTo(ChronoUnit.MICROS);
        var saved = repository.save(productWithPrice("12500.50"));

        assertThat(saved.getCreatedAt()).isBetween(before, Instant.now());
        assertThat(saved.getUpdatedAt()).isEqualTo(saved.getCreatedAt());

        productManager.stopSale(saved.getId());

        var updated = repository.findById(saved.getId()).orElseThrow();

        assertThat(updated.getCreatedAt()).isEqualTo(saved.getCreatedAt());
        assertThat(updated.getUpdatedAt()).isAfter(saved.getUpdatedAt());
    }

    @Test
    @DisplayName("이미 판매 중지되거나 판매 중인 상품에 같은 요청을 반복하면 수정 시각을 바꾸지 않는다")
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void keepsUpdatedAtWhenSaleStatusIsUnchanged() {
        var productId = repository.save(productWithPrice("12500.50")).getId();

        productManager.resumeSale(productId);
        var onSale = repository.findById(productId).orElseThrow();
        assertThat(onSale.getUpdatedAt()).isEqualTo(onSale.getCreatedAt());

        productManager.stopSale(productId);
        var stopped = repository.findById(productId).orElseThrow();
        productManager.stopSale(productId);
        assertThat(repository.findById(productId).orElseThrow().getUpdatedAt()).isEqualTo(stopped.getUpdatedAt());
    }

    @Test
    @DisplayName("상품을 수정하면 저장된 자릿수의 가격을 반환한다")
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void returnsStoredScaleAfterUpdate() {
        var saved = repository.save(productWithPrice("12500.5"));
        assertThat(saved.getPrice().getAmount()).hasToString("12500.50");

        var updated = productManager.updateInfo(
                saved.getId(), new UpdateProductCommand("보온 텀블러", Money.of(new BigDecimal("11000.5"))));

        assertThat(updated.getPrice().getAmount()).hasToString("11000.50");
    }

    @Test
    @DisplayName("저장되지 않은 상품은 수정할 수 없고 행도 생기지 않는다")
    @Transactional
    void rejectsUpdateOfMissingProduct() {
        var countBefore = jdbcRepository.count();
        var missing = Product.of(Long.MAX_VALUE, "텀블러", Money.ZERO, 1, SaleStatus.ON_SALE);

        assertThatExceptionOfType(ProductNotFoundException.class).isThrownBy(() -> repository.update(missing));
        assertThat(jdbcRepository.count()).isEqualTo(countBefore);
    }

    @Test
    @DisplayName("판매 상태로 거르면 해당 상태의 상품만 반환한다")
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void filtersBySaleStatus() {
        var stoppedSearch =
                new ProductSearch(Optional.of(SaleStatus.STOPPED), Optional.empty(), ProductSearch.MAX_SIZE);
        var stopped = repository.save(productWithPrice("100"));
        var onSale = repository.save(productWithPrice("200"));
        productManager.stopSale(stopped.getId());

        var slice = repository.findAll(stoppedSearch);

        assertThat(slice.items()).extracting(Product::getSaleStatus).containsOnly(SaleStatus.STOPPED);
        assertThat(slice.items())
                .extracting(Product::getId)
                .contains(stopped.getId())
                .doesNotContain(onSale.getId());
    }

    private Product productWithPrice(String price) {
        return Product.register(new RegisterProductCommand("텀블러", Money.of(new BigDecimal(price)), 20));
    }
}
