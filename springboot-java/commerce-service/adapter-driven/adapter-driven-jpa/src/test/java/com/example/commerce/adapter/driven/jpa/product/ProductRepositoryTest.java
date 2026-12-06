package com.example.commerce.adapter.driven.jpa.product;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

import com.example.commerce.application.domain.product.Product;
import com.example.commerce.application.domain.product.RegisterProductCommand;
import com.example.commerce.application.domain.product.SaleStatus;
import com.example.commerce.application.domain.shared.Money;
import com.example.commerce.application.port.driven.product.ProductRepository;
import com.example.commerce.testsupport.MySqlContainerTest;
import java.math.BigDecimal;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@DataJpaTest(properties = "spring.jpa.hibernate.ddl-auto=validate")
@ContextConfiguration(classes = JpaAdapterConfiguration.class)
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@DisplayName("상품 저장 포트")
class ProductRepositoryTest extends MySqlContainerTest {
    @Autowired
    private ProductRepository repository;

    @Autowired
    private ProductJpaRepository jpaRepository;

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

        var reloaded = jpaRepository.findById(saved.getId()).orElseThrow().toDomain();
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
        var countBefore = jpaRepository.count();

        assertThatIllegalArgumentException().isThrownBy(() -> repository.save(product));
        assertThat(jpaRepository.count()).isEqualTo(countBefore);
    }

    private Product productWithPrice(String price) {
        return Product.register(new RegisterProductCommand("텀블러", Money.of(new BigDecimal(price)), 20));
    }
}
