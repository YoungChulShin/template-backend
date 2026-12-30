# Go·Java·Rust 성능 비교

같은 k6 시나리오로 측정했다. Go와 Java의 코드는 베이스 커밋 기준이다. Rust는 같은 베이스의 작업 브랜치에서 빌드했다.

- 머신은 Apple M4 Pro, CPU 14개. 별도 Colima의 Docker는 CPU 8개, 메모리 16GB.
- 앱 컨테이너마다 CPU 2개, 메모리 1GiB. 앱은 한 구현씩 실행했다.
- 구현별로 빈 MySQL 8.4와 Redis 8을 사용했다. MySQL은 메모리 파일시스템을 사용했다. 앱 로그는 2MB 파일 하나로 제한했다.
- 예열 30초, 항목마다 15초씩 3회. 최대 처리량은 가상 사용자 50명, 고정 부하는 초당 300건.
- 세 구현 모두 이 측정을 위해 이미지를 다시 빌드했다. 기존 개발 인프라와 앱은 실행 중이었다.
- 원시 결과의 작업 트리 변경 표시는 측정용 Compose 설정을 포함한다.
- 로컬 개발 머신에서 한 비교다. 회원 API의 처리량은 이번 시나리오에 포함하지 않았다.

## 처리량

| 시나리오 | Go 요청/초 | Java 요청/초 | Rust 요청/초 |
|---|---:|---:|---:|
| 상품 상세 조회 | 22,251 | 16,191 | 25,047 |
| 상품 목록 조회 | 7,509 | 3,594 | 8,337 |
| 주문 | 4,350 | 2,045 | 5,389 |
| 혼합 (조회 90%, 주문 10%) | 10,440 | 5,132 | 11,569 |

## 초당 300건에서 응답 시간과 리소스

p95는 요청의 95%가 해당 시간 이내에 끝났다는 뜻이다. CPU와 최대 메모리는 상품·주문 앱의 수치다.

| 구현 | p95 (ms) | 앱 CPU (코어) | 앱 최대 메모리 (MiB) | MySQL CPU (코어) | Redis CPU (코어) |
|---|---:|---:|---:|---:|---:|
| Go | 3.7 | 0.16 | 21.4 | 0.09 | 0.02 |
| Java | 4.3 | 0.26 | 831.8 | 0.09 | 0.01 |
| Rust | 3.5 | 0.09 | 11.9 | 0.09 | 0.02 |

## 시작 시간과 유휴 메모리

| 구현 | 회원 시작 (초) | 상품·주문 시작 (초) | 회원 유휴 메모리 (MiB) | 상품·주문 유휴 메모리 (MiB) |
|---|---:|---:|---:|---:|
| Go | 0.28 | 0.26 | 3.5 | 3.8 |
| Java | 2.29 | 2.93 | 237.5 | 273.8 |
| Rust | 0.25 | 0.34 | 0.9 | 1.0 |

## 요청 결과

| 구현 | 측정 요청 수 | 실패 | 고정 부하 누락 | 예열 실패율 | 원시 결과 |
|---|---:|---:|---:|---:|---|
| Go | 2,014,224 | 0 | 0 | 0.00% | [Go JSON](gin-go.json) · [Go 전체 결과](gin-go.md) |
| Java | 1,216,947 | 0 | 0 | 0.00% | [Java JSON](springboot-java.json) · [Java 전체 결과](springboot-java.md) |
| Rust | 2,270,106 | 0 | 0 | 0.00% | [Rust JSON](axum-rust.json) · [Rust 전체 결과](axum-rust.md) |

## 이미지

| 이미지 | ID |
|---|---|
| `template-backend/member-service:gin-go` | `sha256:6d1ee6bc13b6c53f87e96def360dd57a8efaea514171a99448577ef18a431c45` |
| `template-backend/commerce-service:gin-go` | `sha256:78b731d68e4ad9c287adec7eac29b3d18cac7bf2a7542af501b0e5b098fedda9` |
| `template-backend/member-service:springboot-java` | `sha256:e90f38504e1bd9e1696e9746cac1ecf72b0584569fa42ada85e668124045cedd` |
| `template-backend/commerce-service:springboot-java` | `sha256:74e7ba5b90b1a1a8d0e78fa09be155d3c31b4cf2802bf93f7a7029a9ac8e62a4` |
| `template-backend/member-service:axum-rust` | `sha256:fcffade9a75f258d30714f4fda0c5109467020eadbdbbf1b71a86c046c3281c5` |
| `template-backend/commerce-service:axum-rust` | `sha256:759f9537ae903cb0731f4322a737bd74ab1e7a11730d280f21cdb701c7ac0edc` |
