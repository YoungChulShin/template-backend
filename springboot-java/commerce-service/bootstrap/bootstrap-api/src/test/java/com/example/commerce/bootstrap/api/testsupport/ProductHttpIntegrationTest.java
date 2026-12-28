package com.example.commerce.bootstrap.api.testsupport;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.client.assertj.RestTestClientResponse;

public abstract class ProductHttpIntegrationTest extends HttpIntegrationTest {
    protected long registerProduct() {
        var result = client.post()
                .uri("/api/v1/admin/products")
                .contentType(MediaType.APPLICATION_JSON)
                .body("""
                        {"name":"텀블러","price":12500.50,"stockQuantity":20}
                        """)
                .exchange()
                .returnResult(bodyOf(RegistrationResponse.class));

        assertThat(RestTestClientResponse.from(result)).hasStatus(HttpStatus.CREATED);
        var response = result.getResponseBody().data();
        assertThat(response).isNotNull();
        return response.id();
    }

    protected ProductDetails readProduct(long productId) {
        var result = client.get()
                .uri("/api/v1/products/{productId}", productId)
                .exchange()
                .returnResult(bodyOf(ProductDetails.class));

        assertThat(RestTestClientResponse.from(result))
                .hasStatusOk()
                .hasContentTypeCompatibleWith(MediaType.APPLICATION_JSON);
        var product = result.getResponseBody().data();
        assertThat(product).isNotNull();
        assertThat(product.id()).isEqualTo(productId);
        return product;
    }

    protected record ProductDetails(long id, String name, BigDecimal price, int stockQuantity, String saleStatus) {}

    private record RegistrationResponse(long id) {}
}
