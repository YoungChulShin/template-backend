package com.example.commerce.adapter.in.web.api.order;

import com.example.commerce.adapter.in.web.api.order.dto.FindAdminOrderResponse;
import com.example.commerce.adapter.in.web.api.order.dto.ListAdminOrdersResponse;
import com.example.commerce.adapter.in.web.api.support.error.ApiErrors;
import com.example.commerce.adapter.in.web.api.support.response.ApiResponse;
import com.example.commerce.adapter.in.web.api.support.response.SliceResponse;
import com.example.commerce.application.domain.order.AdminOrderSearch;
import com.example.commerce.application.domain.order.OrderStatus;
import com.example.commerce.application.port.in.order.AdminOrderManager;
import com.example.commerce.application.support.error.ErrorCode;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping(path = "/api/v1/admin/orders", produces = MediaType.APPLICATION_JSON_VALUE)
@RequiredArgsConstructor
@Tag(name = "주문")
public class AdminOrderController {
    private final AdminOrderManager adminOrderManager;

    @GetMapping
    @Operation(
            summary = "운영자 주문 목록 조회",
            operationId = "listAdminOrders",
            description = "모든 회원의 주문을 최신순으로 조회한다. hasNext가 true면 마지막으로 받은 주문의 ID를 lastOrderId로 보내 이어서 조회한다.")
    @ApiErrors(ErrorCode.INVALID_REQUEST)
    ApiResponse<SliceResponse<ListAdminOrdersResponse>> list(
            @Parameter(description = "주문 상태를 지정하면 해당 상태만 조회한다") @RequestParam(name = "status", required = false)
                    OrderStatus status,
            @Parameter(description = "마지막으로 받은 주문의 ID. 그보다 먼저 받은 주문부터 조회하며, 처음 조회할 때는 보내지 않는다", example = "86")
                    @RequestParam(name = "lastOrderId", required = false)
                    @Min(value = 1, message = "마지막 주문 ID는 1 이상이어야 합니다.")
                    Long lastOrderId,
            @Parameter(description = "조회할 주문 수")
                    @RequestParam(name = "size", defaultValue = "20")
                    @Min(value = 1, message = "조회 개수는 1 이상이어야 합니다.")
                    @Max(value = AdminOrderSearch.MAX_SIZE, message = "조회 개수는 100 이하여야 합니다.")
                    int size) {
        var search = new AdminOrderSearch(Optional.ofNullable(status), Optional.ofNullable(lastOrderId), size);

        return ApiResponse.ok(SliceResponse.of(adminOrderManager.findAll(search), ListAdminOrdersResponse::from));
    }

    @GetMapping("/{orderId}")
    @Operation(summary = "운영자 주문 상세 조회", operationId = "findAdminOrder", description = "주문자와 관계없이 조회한다.")
    @ApiErrors({ErrorCode.INVALID_REQUEST, ErrorCode.ORDER_NOT_FOUND})
    ApiResponse<FindAdminOrderResponse> find(
            @Parameter(description = "주문 ID", example = "86")
                    @Min(value = 1, message = "주문 ID는 1 이상이어야 합니다.")
                    @PathVariable("orderId")
                    long orderId) {
        return ApiResponse.ok(FindAdminOrderResponse.from(adminOrderManager.find(orderId)));
    }

    @PostMapping("/{orderId}/ship")
    @Operation(
            summary = "주문 발송 처리",
            operationId = "shipOrder",
            description = "운영자가 주문 완료 상태의 주문을 배송 중으로 바꾼다. 커밋 후 주문자에게 발송 알림톡을 보내며, 알림 실패는 처리 결과에 영향을 주지 않는다.")
    @ApiErrors({
        ErrorCode.INVALID_REQUEST,
        ErrorCode.ORDER_NOT_FOUND,
        ErrorCode.ORDER_STATUS_NOT_ALLOWED,
        ErrorCode.ORDER_CONCURRENT_MODIFICATION
    })
    ApiResponse<Void> ship(
            @Parameter(description = "주문 ID", example = "86")
                    @Min(value = 1, message = "주문 ID는 1 이상이어야 합니다.")
                    @PathVariable("orderId")
                    long orderId) {
        adminOrderManager.ship(orderId);

        return ApiResponse.ok();
    }

    @PostMapping("/{orderId}/deliver")
    @Operation(summary = "주문 배송 완료 처리", operationId = "deliverOrder", description = "운영자가 배송 중 상태의 주문을 배송 완료로 바꾼다.")
    @ApiErrors({
        ErrorCode.INVALID_REQUEST,
        ErrorCode.ORDER_NOT_FOUND,
        ErrorCode.ORDER_STATUS_NOT_ALLOWED,
        ErrorCode.ORDER_CONCURRENT_MODIFICATION
    })
    ApiResponse<Void> deliver(
            @Parameter(description = "주문 ID", example = "86")
                    @Min(value = 1, message = "주문 ID는 1 이상이어야 합니다.")
                    @PathVariable("orderId")
                    long orderId) {
        adminOrderManager.deliver(orderId);

        return ApiResponse.ok();
    }
}
