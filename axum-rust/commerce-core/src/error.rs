#[derive(Clone, Copy, Debug, PartialEq, Eq)]
pub enum Error {
    Invalid,
    ProductMissing,
    ProductStopped,
    Stock,
    OrderMissing,
    OrderStatus,
    OrderChanged,
    MemberMissing,
    MemberUnavailable,
    DuplicateOrder,
    IdempotencyUnavailable,
    Unavailable,
    CommitUnknown,
    Internal,
}
