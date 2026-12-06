package com.example.commerce.adapter.driving.web.api.product.dto;

import java.math.BigDecimal;

final class ProductRequestConstraints {
    static final int NAME_MAX_LENGTH = 255;
    static final int PRICE_INTEGER_DIGITS = 17;
    static final int PRICE_FRACTION_DIGITS = 2;
    static final String PRICE_MAXIMUM = "99999999999999999.99";
    static final double PRICE_INCREMENT = 0.01;

    private ProductRequestConstraints() {}

    static BigDecimal normalizePrice(BigDecimal price) {
        if (price != null && price.scale() > PRICE_FRACTION_DIGITS) {
            return price.stripTrailingZeros();
        }

        return price;
    }
}
