package fault

type Error struct {
	Code    string
	Message string
}

func (e *Error) Error() string { return e.Message }

var (
	Invalid                     = &Error{"INVALID_REQUEST", "요청 내용을 확인해 주세요."}
	Unavailable                 = &Error{"SERVICE_UNAVAILABLE", "지금은 요청을 처리할 수 없습니다. 잠시 후 다시 시도해 주세요."}
	ProductNotFound             = &Error{"PRODUCT_NOT_FOUND", "상품을 찾을 수 없습니다."}
	ProductNotOnSale            = &Error{"PRODUCT_NOT_ON_SALE", "판매 중인 상품만 주문할 수 있습니다."}
	InsufficientStock           = &Error{"INSUFFICIENT_STOCK", "상품 재고가 부족합니다."}
	OrderNotFound               = &Error{"ORDER_NOT_FOUND", "주문을 찾을 수 없습니다."}
	OrderStatusNotAllowed       = &Error{"ORDER_STATUS_NOT_ALLOWED", "현재 주문 상태에서는 처리할 수 없습니다."}
	OrderConcurrentModification = &Error{"ORDER_CONCURRENT_MODIFICATION", "다른 요청이 주문을 먼저 변경했습니다. 다시 시도해 주세요."}
	MemberNotFound              = &Error{"ORDER_MEMBER_NOT_FOUND", "주문할 회원을 찾을 수 없습니다."}
	MemberUnavailable           = &Error{"ORDER_MEMBER_LOOKUP_UNAVAILABLE", "주문자 정보를 확인할 수 없습니다."}
	OrderDuplicated             = &Error{"ORDER_REQUEST_DUPLICATED", "이미 처리했거나 처리 중인 주문 요청입니다."}
	IdempotencyUnavailable      = &Error{"ORDER_IDEMPOTENCY_UNAVAILABLE", "일시적으로 주문할 수 없습니다. 잠시 후 다시 시도해 주세요."}
)
