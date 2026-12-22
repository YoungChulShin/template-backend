package com.example.commerce.application.domain.product;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

import com.example.commerce.application.domain.product.exception.InsufficientStockException;
import com.example.commerce.application.domain.product.exception.ProductNotOnSaleException;
import com.example.commerce.application.domain.shared.Money;
import com.example.commerce.application.support.error.ErrorCode;
import java.math.BigDecimal;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

@DisplayName("상품")
class ProductTest {
    @ParameterizedTest
    @CsvSource({"2, 3", "5, 0"})
    @DisplayName("판매 중인 상품의 재고를 주문 수량만큼 차감한다")
    void decreasesStock(int quantity, int remainingStock) {
        var product = Product.of(42L, "텀블러", Money.of(BigDecimal.TEN), 5, SaleStatus.ON_SALE);

        product.decreaseStock(quantity);

        assertThat(product.getStockQuantity()).isEqualTo(remainingStock);
    }

    @Test
    @DisplayName("판매 중지 상품의 재고 차감을 거부하고 기존 재고를 유지한다")
    void rejectsStockDecreaseForStoppedProduct() {
        var product = Product.of(42L, "텀블러", Money.of(BigDecimal.TEN), 5, SaleStatus.STOPPED);

        assertThatExceptionOfType(ProductNotOnSaleException.class)
                .isThrownBy(() -> product.decreaseStock(1))
                .satisfies(exception -> assertThat(exception.getErrorCode()).isEqualTo(ErrorCode.PRODUCT_NOT_ON_SALE));
        assertThat(product.getStockQuantity()).isEqualTo(5);
    }

    @Test
    @DisplayName("주문 수량이 재고보다 많으면 차감을 거부하고 기존 재고를 유지한다")
    void rejectsStockDecreaseForInsufficientStock() {
        var product = Product.of(42L, "텀블러", Money.of(BigDecimal.TEN), 5, SaleStatus.ON_SALE);

        assertThatExceptionOfType(InsufficientStockException.class)
                .isThrownBy(() -> product.decreaseStock(6))
                .satisfies(exception -> assertThat(exception.getErrorCode()).isEqualTo(ErrorCode.INSUFFICIENT_STOCK));
        assertThat(product.getStockQuantity()).isEqualTo(5);
    }

    @ParameterizedTest
    @ValueSource(ints = {0, -1})
    @DisplayName("주문 수량이 1보다 작으면 차감을 거부하고 기존 재고를 유지한다")
    void rejectsStockDecreaseForNonPositiveQuantity(int quantity) {
        var product = Product.of(42L, "텀블러", Money.of(BigDecimal.TEN), 5, SaleStatus.ON_SALE);

        assertThatIllegalArgumentException()
                .isThrownBy(() -> product.decreaseStock(quantity))
                .withMessage("주문 수량은 1 이상이어야 합니다.");
        assertThat(product.getStockQuantity()).isEqualTo(5);
    }

    @Test
    @DisplayName("상품의 판매를 중지한 뒤 재개하면 판매 중으로 돌아간다")
    void stopsAndResumesSale() {
        var product = Product.register(new RegisterProductCommand("텀블러", Money.of(BigDecimal.TEN), 5));

        product.stopSale();
        assertThat(product.getSaleStatus()).isEqualTo(SaleStatus.STOPPED);

        product.resumeSale();
        assertThat(product.getSaleStatus()).isEqualTo(SaleStatus.ON_SALE);
    }

    @ParameterizedTest
    @CsvSource({"12500.50, 20", "0, 0"})
    @DisplayName("등록한 상품은 이름, 가격, 재고를 보관하고 판매 중으로 시작한다")
    void registersProductOnSale(BigDecimal price, int stockQuantity) {
        var money = Money.of(price);
        var command = new RegisterProductCommand("텀블러", money, stockQuantity);

        var product = Product.register(command);

        assertThat(product.getId()).isNull();
        assertThat(product.getName()).isEqualTo("텀블러");
        assertThat(product.getPrice()).isEqualTo(money);
        assertThat(product.getStockQuantity()).isEqualTo(stockQuantity);
        assertThat(product.getSaleStatus()).isEqualTo(SaleStatus.ON_SALE);
    }

    @Test
    @DisplayName("상품 등록 명령은 필수다")
    void rejectsMissingCommand() {
        assertThatIllegalArgumentException()
                .isThrownBy(() -> Product.register(null))
                .withMessage("상품 등록 명령은 필수입니다.");
    }

    @ParameterizedTest
    @ValueSource(longs = {0L, -1L})
    @DisplayName("상품 ID가 0 이하이면 저장된 상품을 생성할 수 없다")
    void rejectsNonPositiveId(long id) {
        var price = Money.of(BigDecimal.TEN);

        assertThatIllegalArgumentException()
                .isThrownBy(() -> Product.of(id, "텀블러", price, 1, SaleStatus.ON_SALE))
                .withMessage("상품 ID는 0보다 커야 합니다.");
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = "   ")
    @DisplayName("상품 이름이 없거나 공백뿐이면 등록할 수 없다")
    void rejectsBlankName(String name) {
        var command = new RegisterProductCommand(name, Money.of(BigDecimal.TEN), 1);

        assertThatIllegalArgumentException()
                .isThrownBy(() -> Product.register(command))
                .withMessage("상품 이름은 필수입니다.");
    }

    @Test
    @DisplayName("가격이 없으면 상품을 등록할 수 없다")
    void rejectsMissingPrice() {
        var command = new RegisterProductCommand("텀블러", null, 1);

        assertThatIllegalArgumentException()
                .isThrownBy(() -> Product.register(command))
                .withMessage("상품 가격은 필수입니다.");
    }

    @Test
    @DisplayName("재고 수량이 음수이면 상품을 등록할 수 없다")
    void rejectsNegativeStockQuantity() {
        var command = new RegisterProductCommand("텀블러", Money.of(BigDecimal.TEN), -1);

        assertThatIllegalArgumentException()
                .isThrownBy(() -> Product.register(command))
                .withMessage("상품 재고 수량은 0 이상이어야 합니다.");
    }

    @Test
    @DisplayName("상품 정보를 수정하면 이름과 가격만 바뀐다")
    void updatesOnlyProductInfo() {
        var product = Product.of(42L, "텀블러", Money.of(new BigDecimal("12500.50")), 20, SaleStatus.STOPPED);
        var newPrice = Money.of(new BigDecimal("11000.00"));

        product.updateInfo(new UpdateProductCommand("보온 텀블러", newPrice));

        assertThat(product.getName()).isEqualTo("보온 텀블러");
        assertThat(product.getPrice()).isEqualTo(newPrice);
        assertThat(product.getId()).isEqualTo(42L);
        assertThat(product.getStockQuantity()).isEqualTo(20);
        assertThat(product.getSaleStatus()).isEqualTo(SaleStatus.STOPPED);
    }

    @Test
    @DisplayName("수정하려는 이름이 공백이면 기존 이름과 가격을 유지한다")
    void rejectsBlankUpdatedNameWithoutChangingProduct() {
        var originalPrice = Money.of(new BigDecimal("12500.50"));
        var product = Product.of(42L, "텀블러", originalPrice, 20, SaleStatus.ON_SALE);
        var command = new UpdateProductCommand("  ", Money.of(new BigDecimal("11000.00")));

        assertThatIllegalArgumentException()
                .isThrownBy(() -> product.updateInfo(command))
                .withMessage("상품 이름은 필수입니다.");
        assertThat(product.getName()).isEqualTo("텀블러");
        assertThat(product.getPrice()).isEqualTo(originalPrice);
    }

    @Test
    @DisplayName("수정하려는 가격이 없으면 기존 이름과 가격을 유지한다")
    void rejectsMissingUpdatedPriceWithoutChangingProduct() {
        var originalPrice = Money.of(new BigDecimal("12500.50"));
        var product = Product.of(42L, "텀블러", originalPrice, 20, SaleStatus.ON_SALE);
        var command = new UpdateProductCommand("보온 텀블러", null);

        assertThatIllegalArgumentException()
                .isThrownBy(() -> product.updateInfo(command))
                .withMessage("상품 가격은 필수입니다.");
        assertThat(product.getName()).isEqualTo("텀블러");
        assertThat(product.getPrice()).isEqualTo(originalPrice);
    }

    @ParameterizedTest
    @CsvSource({"ON_SALE", "STOPPED"})
    @DisplayName("취소 수량만큼 재고를 복원하며 판매 중지 상품도 복원한다")
    void increasesStock(SaleStatus saleStatus) {
        var product = Product.of(42L, "텀블러", Money.of(BigDecimal.TEN), 5, saleStatus);

        product.increaseStock(3);

        assertThat(product.getStockQuantity()).isEqualTo(8);
    }

    @ParameterizedTest
    @ValueSource(ints = {0, -1})
    @DisplayName("복원 수량이 1보다 작으면 재고를 바꾸지 않는다")
    void rejectsNonPositiveStockIncrease(int quantity) {
        var product = Product.of(42L, "텀블러", Money.of(BigDecimal.TEN), 5, SaleStatus.ON_SALE);

        assertThatIllegalArgumentException().isThrownBy(() -> product.increaseStock(quantity));
        assertThat(product.getStockQuantity()).isEqualTo(5);
    }
}
