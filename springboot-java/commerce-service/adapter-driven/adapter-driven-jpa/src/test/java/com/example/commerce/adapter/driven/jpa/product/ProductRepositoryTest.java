package com.example.commerce.adapter.driven.jpa.product;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

import com.example.commerce.application.domain.product.Product;
import com.example.commerce.application.domain.product.RegisterProductCommand;
import com.example.commerce.application.domain.product.SaleStatus;
import com.example.commerce.application.domain.product.UpdateProductCommand;
import com.example.commerce.application.domain.shared.Money;
import com.example.commerce.application.port.driven.product.ProductRepository;
import com.example.commerce.application.port.driving.product.ProductManager;
import com.example.commerce.application.service.product.ProductManagerService;
import com.example.commerce.testsupport.MySqlContainerTest;
import java.math.BigDecimal;
import java.sql.SQLException;
import javax.sql.DataSource;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

@DataJpaTest(properties = "spring.jpa.hibernate.ddl-auto=validate")
@ContextConfiguration(classes = JpaAdapterConfiguration.class)
@Import(ProductManagerService.class)
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@DisplayName("상품 저장 포트")
class ProductRepositoryTest extends MySqlContainerTest {
    private static final int MYSQL_LOCK_NOWAIT_ERROR = 3572;

    @Autowired
    private ProductRepository repository;

    @Autowired
    private ProductJpaRepository jpaRepository;

    @Autowired
    private ProductManager productManager;

    @Autowired
    private PlatformTransactionManager transactionManager;

    @Autowired
    private DataSource dataSource;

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

    @Test
    @DisplayName("수정 서비스가 이름과 가격을 갱신하고 기존 ID, 재고와 판매 상태를 보존한다")
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void updatesProductWithinTransaction() {
        var saved = repository.save(productWithPrice("12500.50"));
        var newPrice = Money.of(new BigDecimal("11000.00"));

        var updated = productManager.updateInfo(saved.getId(), new UpdateProductCommand("보온 텀블러", newPrice));

        assertThat(updated.getId()).isEqualTo(saved.getId());
        var reloaded = jpaRepository.findById(saved.getId()).orElseThrow().toDomain();
        assertThat(reloaded.getName()).isEqualTo("보온 텀블러");
        assertThat(reloaded.getPrice()).isEqualTo(newPrice);
        assertThat(reloaded.getStockQuantity()).isEqualTo(saved.getStockQuantity());
        assertThat(reloaded.getSaleStatus()).isEqualTo(saved.getSaleStatus());
    }

    @Test
    @DisplayName("수정용으로 읽은 상품에는 다른 트랜잭션이 즉시 쓰기 잠금을 잡을 수 없다")
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void locksProductUntilTransactionEnds() {
        var productId = repository.save(productWithPrice("12500.50")).getId();

        new TransactionTemplate(transactionManager).executeWithoutResult(status -> {
            assertThat(repository.findByIdForUpdate(productId)).isPresent();

            assertThatExceptionOfType(SQLException.class)
                    .isThrownBy(() -> lockFromAnotherConnection(productId))
                    .satisfies(exception -> assertThat(exception.getErrorCode()).isEqualTo(MYSQL_LOCK_NOWAIT_ERROR));
        });
    }

    private void lockFromAnotherConnection(long productId) throws SQLException {
        try (var connection = dataSource.getConnection();
                var statement = connection.prepareStatement("SELECT id FROM products WHERE id = ? FOR UPDATE NOWAIT")) {
            connection.setAutoCommit(false);
            statement.setLong(1, productId);
            statement.executeQuery().close();
        }
    }

    private Product productWithPrice(String price) {
        return Product.register(new RegisterProductCommand("텀블러", Money.of(new BigDecimal(price)), 20));
    }
}
