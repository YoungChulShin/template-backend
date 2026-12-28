package com.example.commerce.adapter.in.web.api.product;

import com.example.commerce.adapter.in.web.api.product.dto.FindProductResponse;
import com.example.commerce.adapter.in.web.api.product.dto.ListProductsResponse;
import com.example.commerce.adapter.in.web.api.product.dto.RegisterProductRequest;
import com.example.commerce.adapter.in.web.api.product.dto.RegisterProductResponse;
import com.example.commerce.adapter.in.web.api.product.dto.UpdateProductInfoRequest;
import com.example.commerce.adapter.in.web.api.product.dto.UpdateProductInfoResponse;
import com.example.commerce.adapter.in.web.api.support.error.ApiErrors;
import com.example.commerce.adapter.in.web.api.support.response.ApiResponse;
import com.example.commerce.adapter.in.web.api.support.response.SliceResponse;
import com.example.commerce.application.domain.product.ProductSearch;
import com.example.commerce.application.domain.product.SaleStatus;
import com.example.commerce.application.port.in.product.ProductFinder;
import com.example.commerce.application.port.in.product.ProductManager;
import com.example.commerce.application.support.error.ErrorCode;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping(path = "/api/v1/products", produces = MediaType.APPLICATION_JSON_VALUE)
@RequiredArgsConstructor
@Tag(name = "상품")
public class ProductController {
    private final ProductManager productManager;
    private final ProductFinder productFinder;

    @GetMapping
    @Operation(
            summary = "상품 목록 조회",
            operationId = "listProducts",
            description = "상품 ID 순서로 조회한다. hasNext가 true면 마지막으로 받은 상품의 ID를 lastProductId로 보내 이어서 조회한다.")
    @ApiErrors(ErrorCode.INVALID_REQUEST)
    ApiResponse<SliceResponse<ListProductsResponse>> list(
            @Parameter(description = "판매 상태를 지정하면 해당 상태만 조회한다") @RequestParam(name = "saleStatus", required = false)
                    SaleStatus saleStatus,
            @Parameter(description = "마지막으로 받은 상품의 ID. 그다음 상품부터 조회하며, 처음 조회할 때는 보내지 않는다", example = "42")
                    @RequestParam(name = "lastProductId", required = false)
                    @Min(value = 1, message = "마지막 상품 ID는 1 이상이어야 합니다.")
                    Long lastProductId,
            @Parameter(description = "조회할 상품 수")
                    @RequestParam(name = "size", defaultValue = "20")
                    @Min(value = 1, message = "조회 개수는 1 이상이어야 합니다.")
                    @Max(value = ProductSearch.MAX_SIZE, message = "조회 개수는 100 이하여야 합니다.")
                    int size) {
        var search = new ProductSearch(Optional.ofNullable(saleStatus), Optional.ofNullable(lastProductId), size);

        return ApiResponse.ok(SliceResponse.of(productFinder.findAll(search), ListProductsResponse::from));
    }

    @GetMapping("/{productId}")
    @Operation(summary = "상품 상세 조회", operationId = "findProduct")
    @ApiErrors({ErrorCode.INVALID_REQUEST, ErrorCode.PRODUCT_NOT_FOUND})
    ApiResponse<FindProductResponse> find(
            @Parameter(description = "상품 ID", example = "42")
                    @Min(value = 1, message = "상품 ID는 1 이상이어야 합니다.")
                    @PathVariable("productId")
                    long productId) {
        return ApiResponse.ok(FindProductResponse.from(productFinder.findDetail(productId)));
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "상품 등록", operationId = "registerProduct")
    @ApiErrors(ErrorCode.INVALID_REQUEST)
    ApiResponse<RegisterProductResponse> register(@Valid @RequestBody RegisterProductRequest request) {
        var product = productManager.register(request.toCommand());

        return ApiResponse.ok(RegisterProductResponse.from(product));
    }

    @PatchMapping("/{productId}")
    @Operation(summary = "상품 정보 수정", operationId = "updateProductInfo")
    @ApiErrors({ErrorCode.INVALID_REQUEST, ErrorCode.PRODUCT_NOT_FOUND})
    ApiResponse<UpdateProductInfoResponse> updateInfo(
            @Parameter(description = "상품 ID", example = "42")
                    @Min(value = 1, message = "상품 ID는 1 이상이어야 합니다.")
                    @PathVariable("productId")
                    long productId,
            @Valid @RequestBody UpdateProductInfoRequest request) {
        var product = productManager.updateInfo(productId, request.toCommand());

        return ApiResponse.ok(UpdateProductInfoResponse.from(product));
    }

    @PostMapping("/{productId}/stop-sale")
    @Operation(summary = "상품 판매 중지", operationId = "stopProductSale")
    @ApiErrors({ErrorCode.INVALID_REQUEST, ErrorCode.PRODUCT_NOT_FOUND})
    ApiResponse<Void> stopSale(
            @Parameter(description = "상품 ID", example = "42")
                    @Min(value = 1, message = "상품 ID는 1 이상이어야 합니다.")
                    @PathVariable("productId")
                    long productId) {
        productManager.stopSale(productId);

        return ApiResponse.ok();
    }

    @PostMapping("/{productId}/resume-sale")
    @Operation(summary = "상품 판매 재개", operationId = "resumeProductSale")
    @ApiErrors({ErrorCode.INVALID_REQUEST, ErrorCode.PRODUCT_NOT_FOUND})
    ApiResponse<Void> resumeSale(
            @Parameter(description = "상품 ID", example = "42")
                    @Min(value = 1, message = "상품 ID는 1 이상이어야 합니다.")
                    @PathVariable("productId")
                    long productId) {
        productManager.resumeSale(productId);

        return ApiResponse.ok();
    }

    @DeleteMapping("/{productId}")
    @Operation(summary = "상품 삭제", operationId = "deleteProduct", description = "삭제한 상품은 되살릴 수 없다. 이미 받은 주문에는 영향이 없다.")
    @ApiErrors({ErrorCode.INVALID_REQUEST, ErrorCode.PRODUCT_NOT_FOUND})
    ApiResponse<Void> delete(
            @Parameter(description = "상품 ID", example = "42")
                    @Min(value = 1, message = "상품 ID는 1 이상이어야 합니다.")
                    @PathVariable("productId")
                    long productId) {
        productManager.delete(productId);

        return ApiResponse.ok();
    }
}
