package com.example.commerce.application.domain.product;

import com.example.commerce.application.domain.shared.Money;

public record UpdateProductCommand(String name, Money price) {}
