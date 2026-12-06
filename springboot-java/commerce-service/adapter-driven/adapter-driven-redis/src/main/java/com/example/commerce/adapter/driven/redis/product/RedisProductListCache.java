package com.example.commerce.adapter.driven.redis.product;

import com.example.commerce.application.domain.product.Product;
import com.example.commerce.application.domain.product.ProductCatalogChanged;
import com.example.commerce.application.domain.product.ProductPage;
import com.example.commerce.application.domain.product.ProductSearch;
import com.example.commerce.application.domain.product.SaleStatus;
import com.example.commerce.application.domain.shared.Money;
import com.example.commerce.application.port.driven.product.ProductListCache;
import java.math.BigDecimal;
import java.time.Duration;
import java.util.List;
import java.util.UUID;
import java.util.function.Supplier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataAccessException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.transaction.event.TransactionalEventListener;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.json.JsonMapper;

class RedisProductListCache implements ProductListCache {
    private static final Logger log = LoggerFactory.getLogger(RedisProductListCache.class);
    private static final String KEY_PREFIX = "commerce:product-list:v1:";
    private static final String GENERATION_KEY = KEY_PREFIX + "generation";
    private static final Duration PAGE_TTL = Duration.ofSeconds(30);

    private final StringRedisTemplate redis;
    private final JsonMapper mapper;

    RedisProductListCache(StringRedisTemplate redis, JsonMapper mapper) {
        this.redis = redis;
        this.mapper = mapper;
    }

    @Override
    public ProductPage getOrLoad(ProductSearch search, Supplier<ProductPage> loader) {
        String key;
        try {
            key = pageKey(search);
            if (key != null) {
                var cached = redis.opsForValue().get(key);
                if (cached != null) {
                    return mapper.readValue(cached, CachedPage.class).toDomain();
                }
            }
        } catch (DataAccessException | JacksonException | IllegalArgumentException exception) {
            log.debug("상품 목록 캐시를 읽을 수 없어 MySQL에서 조회합니다.", exception);
            return loader.get();
        }

        var page = loader.get();
        if (key != null) {
            try {
                redis.opsForValue().set(key, mapper.writeValueAsString(CachedPage.from(page)), PAGE_TTL);
            } catch (DataAccessException | JacksonException exception) {
                log.debug("상품 목록을 캐시에 저장하지 못했습니다.", exception);
            }
        }

        return page;
    }

    @TransactionalEventListener
    void invalidate(ProductCatalogChanged event) {
        try {
            redis.opsForValue().set(GENERATION_KEY, UUID.randomUUID().toString());
        } catch (DataAccessException exception) {
            log.warn("상품 목록 캐시를 무효화하지 못했습니다. 기존 캐시는 만료될 때까지 남습니다.", exception);
        }
    }

    private String pageKey(ProductSearch search) {
        var generation = redis.opsForValue().get(GENERATION_KEY);
        if (generation == null) {
            var initialGeneration = UUID.randomUUID().toString();
            if (Boolean.TRUE.equals(redis.opsForValue().setIfAbsent(GENERATION_KEY, initialGeneration))) {
                generation = initialGeneration;
            } else {
                generation = redis.opsForValue().get(GENERATION_KEY);
            }
        }
        if (generation == null) {
            return null;
        }

        var saleStatus = search.saleStatus().map(Enum::name).orElse("all");
        return KEY_PREFIX + "page:" + generation + ":" + saleStatus + ":" + search.page() + ":" + search.size();
    }

    private record CachedPage(List<CachedProduct> items, int page, int size, long totalElements) {
        static CachedPage from(ProductPage page) {
            var products = page.items().stream().map(CachedProduct::from).toList();
            return new CachedPage(products, page.page(), page.size(), page.totalElements());
        }

        ProductPage toDomain() {
            var products = items.stream().map(CachedProduct::toDomain).toList();
            return new ProductPage(products, page, size, totalElements);
        }
    }

    private record CachedProduct(long id, String name, BigDecimal price, int stockQuantity, SaleStatus saleStatus) {
        static CachedProduct from(Product product) {
            return new CachedProduct(
                    product.getId(),
                    product.getName(),
                    product.getPrice().getAmount(),
                    product.getStockQuantity(),
                    product.getSaleStatus());
        }

        Product toDomain() {
            return Product.of(id, name, Money.of(price), stockQuantity, saleStatus);
        }
    }
}
