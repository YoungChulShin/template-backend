FROM rust:1.101.0-bookworm AS build
WORKDIR /work
COPY axum-rust/ ./axum-rust/
COPY docs/api/ ./docs/api/
WORKDIR /work/axum-rust
RUN --mount=type=cache,target=/usr/local/cargo/registry \
    --mount=type=cache,target=/work/axum-rust/target \
    cargo build --locked --release --workspace && \
    mkdir /opt/services && \
    cp target/release/member-service target/release/commerce-service /opt/services/

FROM debian:bookworm-slim
ARG SERVICE
COPY --from=build /opt/services/${SERVICE} /usr/local/bin/service
USER 65532:65532
EXPOSE 8080
ENTRYPOINT ["/usr/local/bin/service"]
