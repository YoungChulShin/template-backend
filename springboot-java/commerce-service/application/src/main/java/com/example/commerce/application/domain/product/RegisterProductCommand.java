package com.example.commerce.application.domain.product;

import com.example.commerce.application.domain.shared.Money;

public record RegisterProductCommand(String name, Money price, int stockQuantity) {}
