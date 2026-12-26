package com.example.commerce.adapter.in.web.api.order;

import com.example.commerce.adapter.in.web.api.order.dto.FindOrderResponse;
import com.example.commerce.adapter.in.web.api.order.dto.ListOrdersResponse;
import com.example.commerce.adapter.in.web.api.order.dto.PlaceOrderRequest;
import com.example.commerce.adapter.in.web.api.order.dto.PlaceOrderResponse;
import com.example.commerce.adapter.in.web.api.support.error.ApiErrors;
import com.example.commerce.adapter.in.web.api.support.response.ApiResponse;
import com.example.commerce.adapter.in.web.api.support.response.PageResponse;
import com.example.commerce.application.domain.order.OrderSearch;
import com.example.commerce.application.domain.order.OrderStatus;
import com.example.commerce.application.domain.user.User;
import com.example.commerce.application.port.in.order.OrderCanceler;
import com.example.commerce.application.port.in.order.OrderFinder;
import com.example.commerce.application.port.in.order.OrderManager;
import com.example.commerce.application.port.in.order.OrderPlacer;
import com.example.commerce.application.support.error.ErrorCode;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Pattern;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping(path = "/api/v1/orders", produces = MediaType.APPLICATION_JSON_VALUE)
@RequiredArgsConstructor
@Tag(name = "주문")
public class OrderController {
    private final OrderPlacer orderPlacer;
    private final OrderFinder orderFinder;
    private final OrderManager orderManager;
    private final OrderCanceler orderCanceler;

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(
            summary = "주문하기",
            operationId = "placeOrder",
            description = "주문 단가는 서버가 상품에서 조회해 확정한다. 같은 Idempotency-Key로 다시 요청하면 주문하지 않고 409를 반환한다.")
    @ApiErrors({
        ErrorCode.INVALID_REQUEST,
        ErrorCode.ORDER_MEMBER_NOT_FOUND,
        ErrorCode.PRODUCT_NOT_FOUND,
        ErrorCode.PRODUCT_NOT_ON_SALE,
        ErrorCode.INSUFFICIENT_STOCK,
        ErrorCode.ORDER_REQUEST_DUPLICATED,
        ErrorCode.ORDER_MEMBER_LOOKUP_UNAVAILABLE,
        ErrorCode.ORDER_IDEMPOTENCY_UNAVAILABLE
    })
    ApiResponse<PlaceOrderResponse> place(
            User user,
            @Parameter(
                            description = "중복 주문을 막는 고유한 값. 주문마다 새로 만들고, 같은 주문을 다시 보낼 때는 같은 값을 쓴다. UUID를 권장한다",
                            example = "3f2b8c1e-6d4a-4f0b-9a57-1c2d3e4f5a6b")
                    @RequestHeader("Idempotency-Key")
                    @Pattern(regexp = "[A-Za-z0-9_-]{1,64}", message = "요청 키는 64자 이하의 영문, 숫자, -, _여야 합니다.")
                    String idempotencyKey,
            @Valid @RequestBody PlaceOrderRequest request) {
        var order = orderPlacer.place(user, idempotencyKey, request.toCommand());

        return ApiResponse.ok(PlaceOrderResponse.from(order));
    }

    @GetMapping("/{orderId}")
    @Operation(
            summary = "주문 상세 조회",
            operationId = "findOrder",
            description = "요청한 회원의 주문만 조회한다. 다른 회원의 주문은 없는 주문과 같게 404를 반환한다.")
    @ApiErrors({ErrorCode.INVALID_REQUEST, ErrorCode.ORDER_NOT_FOUND})
    ApiResponse<FindOrderResponse> find(
            User user,
            @Parameter(description = "주문 ID", example = "86")
                    @Min(value = 1, message = "주문 ID는 1 이상이어야 합니다.")
                    @PathVariable("orderId")
                    long orderId) {
        return ApiResponse.ok(FindOrderResponse.from(orderFinder.find(user, orderId)));
    }

    @GetMapping
    @Operation(summary = "내 주문 목록 조회", operationId = "listOrders", description = "요청한 회원의 주문을 최신순으로 조회한다.")
    @ApiErrors(ErrorCode.INVALID_REQUEST)
    ApiResponse<PageResponse<ListOrdersResponse>> list(
            User user,
            @Parameter(description = "주문 상태를 지정하면 해당 상태만 조회한다") @RequestParam(name = "status", required = false)
                    OrderStatus status,
            @Parameter(description = "0부터 시작하는 페이지 번호")
                    @RequestParam(name = "page", defaultValue = "0")
                    @Min(value = 0, message = "페이지 번호는 0 이상이어야 합니다.")
                    @Max(value = OrderSearch.MAX_PAGE, message = "페이지 번호가 허용 범위를 벗어났습니다.")
                    int page,
            @Parameter(description = "페이지당 주문 수")
                    @RequestParam(name = "size", defaultValue = "20")
                    @Min(value = 1, message = "페이지 크기는 1 이상이어야 합니다.")
                    @Max(value = OrderSearch.MAX_SIZE, message = "페이지 크기는 100 이하여야 합니다.")
                    int size) {
        var search = new OrderSearch(Optional.ofNullable(status), page, size);

        return ApiResponse.ok(PageResponse.of(orderFinder.findAll(user, search), ListOrdersResponse::from));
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
        orderManager.ship(orderId);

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
        orderManager.deliver(orderId);

        return ApiResponse.ok();
    }

    @PostMapping("/{orderId}/cancel")
    @Operation(
            summary = "주문 취소",
            operationId = "cancelOrder",
            description =
                    "요청한 회원의 주문 완료 상태 주문을 취소하고 재고를 복원한다. 다른 회원의 주문은 없는 주문과 같게 404를 반환한다. 커밋 후 주문자에게 취소 문자를 보내며, 알림 실패는 처리 결과에 영향을 주지 않는다.")
    @ApiErrors({
        ErrorCode.INVALID_REQUEST,
        ErrorCode.ORDER_NOT_FOUND,
        ErrorCode.ORDER_STATUS_NOT_ALLOWED,
        ErrorCode.ORDER_CONCURRENT_MODIFICATION
    })
    ApiResponse<Void> cancel(
            User user,
            @Parameter(description = "주문 ID", example = "86")
                    @Min(value = 1, message = "주문 ID는 1 이상이어야 합니다.")
                    @PathVariable("orderId")
                    long orderId) {
        orderCanceler.cancel(user, orderId);

        return ApiResponse.ok();
    }
}
