# flash-coupon

[English](#english) | [한국어](#korean)

## English

`flash-coupon` is a Kotlin + Spring Boot project that explores how to build a first-come, first-served coupon issuance system for flash-sale traffic.

The focus is not just exposing a coupon API. The project is structured to study:

- how to preserve correctness under heavy concurrency
- how to reduce bottlenecks as traffic grows
- how to evolve from a simple RDB-based design to Redis, distributed locks, and Kafka
- how to prove improvements with tests, metrics, and load experiments

## Project Goals

- Provide a coupon issuance API for a campaign limited to the first 100 users
- Prevent duplicate issuance for the same user
- Guarantee correctness in a single-instance setup
- Validate distributed locking in a multi-instance setup
- Add a Redis front gate to cut unnecessary traffic before the database
- Add Kafka-based asynchronous issuance processing
- Support load testing and monitoring for before/after comparison

## Current Implementation Scope

The current codebase already includes:

- a coupon issuance REST API
- duplicate issuance protection per user
- inventory deduction with pessimistic locking in the RDB
- a Redis `DECR`-based inventory gate extension point
- a Redisson-based distributed lock extension point
- a Kafka-based asynchronous processing extension point
- Spring Actuator + Prometheus metrics exposure
- concurrency test coverage
- local infrastructure via `docker-compose.yml`

This means the `RDB-based synchronous issuance model` can run now, while the structure is already separated so Redis, Kafka, and distributed locks can be introduced step by step.

## Processing Flow

1. The client calls the coupon issuance API.
2. `InventoryGate` filters requests as early as possible.
3. `IssueLockManager` applies the configured locking strategy.
4. `CouponIssueFacade` chooses synchronous or asynchronous issuance.
5. `CouponIssueProcessorService` enforces the final issuance correctness.
6. The result is persisted in the RDB, and Kafka consumers handle follow-up processing in async mode.

Design intent:

- reject unnecessary requests early
- keep final correctness anchored in the RDB
- isolate sync/async, local/distributed lock, and RDB/Redis gate strategies so they can be swapped incrementally

## Package Structure

```text
src/main/kotlin/com/flashcoupon/coupon
├─ api          # controller, request/response, exception handler
├─ application  # facade, use case, properties, ports
├─ domain       # entities, repositories, enums
└─ infra        # redis, redisson, kafka, config, bootstrap
```

Layer responsibilities:

- `api`: handles HTTP requests and responses
- `application`: orchestrates the coupon issuance use case
- `domain`: models campaign, inventory, and issuance state
- `infra`: integrates external technologies such as Redis, Kafka, and Redisson

## Key Classes

### `CouponIssueFacade`

[CouponIssueFacade](/C:/Users/sooji/repository/flash-coupon/src/main/kotlin/com/flashcoupon/coupon/application/CouponIssueFacade.kt:12) is the entry point for issuance requests.

Responsibilities:

- apply the front gate
- apply the lock strategy
- choose synchronous or asynchronous issuance

Supported strategies:

- `SYNC_RDB`: process the request through the database in the API request thread
- `ASYNC_QUEUE`: publish to Kafka and let a worker continue processing

### `CouponIssueProcessorService`

[CouponIssueProcessorService](/C:/Users/sooji/repository/flash-coupon/src/main/kotlin/com/flashcoupon/coupon/application/CouponIssueProcessorService.kt:16) is the core service that guarantees correctness.

Current processing order:

1. load the campaign
2. validate the issuance window
3. check duplicate issuance for the user
4. load inventory with a pessimistic lock
5. decrease inventory
6. save issuance history

Even when Redis is used, final correctness is still guaranteed by this service and the RDB.

### `InventoryGate`

`InventoryGate` filters out requests that do not need to reach the database.

Supported strategies:

- `NONE`: forward every request to the database
- `REDIS_DECR`: use Redis atomic decrement to apply a first-come cut before the DB

[RedisInventoryGate](/C:/Users/sooji/repository/flash-coupon/src/main/kotlin/com/flashcoupon/coupon/infra/gate/RedisInventoryGate.kt:7) exists for performance optimization. In production, it will need reconciliation logic because Redis inventory and RDB inventory can temporarily diverge.

### `IssueLockManager`

`IssueLockManager` abstracts the locking implementation.

Supported strategies:

- `LOCAL`: JVM-local lock for a single instance
- `REDISSON`: Redis-based distributed lock for multiple instances

[RedissonIssueLockManager](/C:/Users/sooji/repository/flash-coupon/src/main/kotlin/com/flashcoupon/coupon/infra/lock/RedissonIssueLockManager.kt:7) is the extension point for validating correctness in multi-instance environments.

### Kafka Publisher / Consumer

In async mode, issuance requests are published to Kafka.

- the producer publishes requests to a topic
- the consumer reads requests and executes the actual issuance logic

[CouponIssueKafkaConsumer](/C:/Users/sooji/repository/flash-coupon/src/main/kotlin/com/flashcoupon/coupon/infra/messaging/CouponIssueKafkaConsumer.kt:11) is the current basic consumer. Retry, DLQ, outbox, and duplicate-consumption protections are still future work.

## Domain Model

### `CouponCampaign`

- campaign code
- name
- issuance start time
- issuance end time
- total quantity

### `CouponInventory`

- remaining quantity per campaign
- `version` field reserved for future optimistic locking experiments

### `CouponIssuance`

- campaign ID
- user ID
- issued timestamp

The `campaign_id + user_id` unique constraint prevents duplicate issuance at the database level.

## Current Correctness Strategy

### Duplicate Issuance Prevention

- application-level duplicate check
- final protection with a DB unique constraint

### Overselling Prevention

- read inventory with a pessimistic lock
- validate remaining quantity and decrease it
- save issuance history in the same transaction

This prevents `100 units of stock turning into 101 successful issuances` under a single database.

## Step-by-Step Expansion Strategy

### 1. RDB-Based Synchronous Processing

```yaml
coupon:
  issue:
    strategy: SYNC_RDB
    lock-type: LOCAL
    inventory-gate-type: NONE
```

Strengths:

- simplest model
- easiest to reason about for correctness
- bottlenecks become visible quickly

Limits:

- every request reaches the database
- lock contention and connection contention increase with concurrency

### 2. Redis Front Gate

```yaml
coupon:
  issue:
    strategy: SYNC_RDB
    lock-type: LOCAL
    inventory-gate-type: REDIS_DECR
```

Expected effect:

- fewer requests reach the database
- lower DB pressure
- potentially better response times

Needs extra work:

- Redis/RDB inventory reconciliation
- compensation for failure scenarios

### 3. Multi-Instance + Distributed Lock

```yaml
coupon:
  issue:
    strategy: SYNC_RDB
    lock-type: REDISSON
    inventory-gate-type: REDIS_DECR
```

Validation targets:

- still issue exactly 100 coupons after scaling instances out
- ensure locks are released correctly during failures

### 4. Kafka Asynchronous Processing

```yaml
coupon:
  issue:
    strategy: ASYNC_QUEUE
    lock-type: REDISSON
    inventory-gate-type: REDIS_DECR
```

Expected effect:

- faster API acknowledgment
- queue-based absorption of traffic spikes

Needs extra work:

- duplicate consumption protection
- retry and recovery policy
- consumer lag monitoring

## How to Run

### Start Local Infrastructure

```bash
docker compose up -d
```

Included services:

- MySQL 8.4
- Redis 7.2
- Kafka 7.6
- Zookeeper 7.6

### Start the Application

Linux/macOS:

```bash
./gradlew bootRun
```

Windows:

```powershell
.\gradlew.bat bootRun
```

At startup, one sample campaign is seeded:

- code: `FLASH-100`
- total quantity: `100`

## Configuration

[application.yml](/C:/Users/sooji/repository/flash-coupon/src/main/resources/application.yml:1)

```yaml
coupon:
  issue:
    strategy: SYNC_RDB
    lock-type: LOCAL
    inventory-gate-type: NONE
    topic: coupon-issue-requests
```

- `strategy`: choose synchronous processing or Kafka-based async processing
- `lock-type`: choose local locking or Redis-based distributed locking
- `inventory-gate-type`: choose whether to use the Redis front gate
- `topic`: Kafka topic name for async mode

## API Example

### Request

```http
POST /api/v1/campaigns/1/issue
Content-Type: application/json

{
  "userId": "user-123"
}
```

### Success Response

Synchronous mode:

```json
{
  "campaignId": 1,
  "userId": "user-123",
  "status": "ISSUED",
  "message": "coupon issued"
}
```

Asynchronous mode:

```json
{
  "campaignId": 1,
  "userId": "user-123",
  "status": "ACCEPTED",
  "message": "request accepted"
}
```

### Failure Semantics

- `409 CONFLICT`: already issued for the user
- `410 GONE`: sold out
- `400 BAD REQUEST`: campaign not issuable or invalid request
- `404 NOT FOUND`: campaign does not exist

## Testing Strategy

Current test coverage exists in [CouponIssueFacadeTest](/C:/Users/sooji/repository/flash-coupon/src/test/kotlin/com/flashcoupon/coupon/CouponIssueFacadeTest.kt:27).

Included scenarios:

- block duplicate issuance for the same user
- allow exactly 100 successes out of 200 concurrent requests

Next tests to add:

- Testcontainers-based MySQL, Redis, and Kafka integration tests
- multi-instance Redisson lock validation tests
- Kafka duplicate-consumption and retry tests
- Redis/RDB reconciliation tests
- failure injection tests

## Load Testing Strategy

This project is more valuable when the improvement process is proven with numbers.

Recommended tools:

- `k6`
- `nGrinder`
- `Locust`

Example `k6` script:

```javascript
import http from 'k6/http';
import { check } from 'k6';

export const options = {
  scenarios: {
    flash_sale: {
      executor: 'constant-arrival-rate',
      rate: 5000,
      timeUnit: '1s',
      duration: '30s',
      preAllocatedVUs: 500,
      maxVUs: 3000,
    },
  },
};

export default function () {
  const userId = `user-${__VU}-${__ITER}`;
  const res = http.post('http://localhost:8080/api/v1/campaigns/1/issue', JSON.stringify({ userId }), {
    headers: { 'Content-Type': 'application/json' },
  });
  check(res, { 'status is acceptable': (r) => [202, 409, 410].includes(r.status) });
}
```

Compare at least these stages:

- RDB-only
- Redis gate
- Redis gate + distributed lock
- Redis gate + distributed lock + Kafka async

## Monitoring Points

- RPS, TPS
- response time `p50`, `p95`, `p99`
- HTTP status code distribution
- DB connection pool usage
- DB CPU, row lock wait, query latency
- Redis ops/sec, connected clients, hit ratio
- Kafka consumer lag
- JVM heap, GC pause, thread count
- server CPU, memory, network

Actuator + Prometheus + Grafana is the intended baseline stack.

## Failure and Operations Focus

Failure cases matter more than happy paths in production. Important scenarios to inspect:

- Redis stock decreases but DB persistence fails
- Kafka publish succeeds but consumption is delayed
- the same message is consumed multiple times
- distributed lock holders fail mid-flight
- DB lock waits grow and cause request timeouts

## Recommended Next Steps

1. Introduce Flyway for schema version management.
2. Add Redis inventory initialization and reconciliation policies.
3. Add a Kafka outbox pattern.
4. Add a multi-instance runtime setup.
5. Store `k6` scripts and Grafana dashboards in the repository.

## Korean

`flash-coupon`은 플래시 세일 트래픽 환경에서 선착순 쿠폰 발급 시스템을 어떻게 설계할지 탐구하는 Kotlin + Spring Boot 프로젝트입니다.

이 프로젝트의 초점은 단순히 쿠폰 API를 노출하는 데 있지 않습니다. 아래 내용을 학습하고 검증할 수 있도록 구조를 잡았습니다.

- 높은 동시성 환경에서 정합성을 어떻게 유지할 것인가
- 트래픽이 증가할수록 병목을 어떻게 줄일 것인가
- 단순한 RDB 기반 설계에서 Redis, 분산 락, Kafka로 어떻게 진화시킬 것인가
- 테스트, 메트릭, 부하 실험으로 개선을 어떻게 증명할 것인가

## 프로젝트 목표

- 선착순 100명 한정 캠페인용 쿠폰 발급 API 제공
- 동일 사용자에 대한 중복 발급 방지
- 단일 인스턴스 환경에서 정합성 보장
- 멀티 인스턴스 환경에서 분산 락 검증
- 데이터베이스에 도달하기 전 불필요한 요청을 줄이기 위한 Redis 앞단 게이트 추가
- Kafka 기반 비동기 발급 처리 추가
- 개선 전후 비교를 위한 부하 테스트와 모니터링 지원

## 현재 구현 범위

현재 코드베이스에는 이미 아래 기능이 포함되어 있습니다.

- 쿠폰 발급 REST API
- 사용자별 중복 발급 방지
- RDB 비관적 락 기반 재고 차감
- Redis `DECR` 기반 재고 게이트 확장 포인트
- Redisson 기반 분산 락 확장 포인트
- Kafka 기반 비동기 처리 확장 포인트
- Spring Actuator + Prometheus 메트릭 노출
- 동시성 테스트 커버리지
- `docker-compose.yml` 기반 로컬 인프라

즉, `RDB 기반 동기 발급 모델`은 지금 바로 실행할 수 있고, Redis, Kafka, 분산 락은 단계적으로 붙일 수 있도록 구조를 미리 분리해 둔 상태입니다.

## 처리 흐름

1. 클라이언트가 쿠폰 발급 API를 호출합니다.
2. `InventoryGate`가 가능한 한 이른 시점에 요청을 걸러냅니다.
3. `IssueLockManager`가 설정된 락 전략을 적용합니다.
4. `CouponIssueFacade`가 동기 또는 비동기 발급 방식을 선택합니다.
5. `CouponIssueProcessorService`가 최종 발급 정합성을 보장합니다.
6. 결과는 RDB에 저장되며, 비동기 모드에서는 Kafka consumer가 후속 처리를 담당합니다.

설계 의도:

- 불필요한 요청을 앞단에서 빠르게 거절함
- 최종 정합성은 RDB를 기준으로 유지함
- 동기/비동기, 로컬/분산 락, RDB/Redis 게이트 전략을 분리해 점진적으로 교체 가능하게 함

## 패키지 구조

```text
src/main/kotlin/com/flashcoupon/coupon
├─ api          # controller, request/response, exception handler
├─ application  # facade, use case, properties, ports
├─ domain       # entities, repositories, enums
└─ infra        # redis, redisson, kafka, config, bootstrap
```

레이어 역할:

- `api`: HTTP 요청과 응답을 처리합니다.
- `application`: 쿠폰 발급 유스케이스를 오케스트레이션합니다.
- `domain`: 캠페인, 재고, 발급 상태를 모델링합니다.
- `infra`: Redis, Kafka, Redisson 같은 외부 기술을 연동합니다.

## 핵심 클래스

### `CouponIssueFacade`

[CouponIssueFacade](/C:/Users/sooji/repository/flash-coupon/src/main/kotlin/com/flashcoupon/coupon/application/CouponIssueFacade.kt:12)는 발급 요청의 진입점입니다.

역할:

- 앞단 게이트 적용
- 락 전략 적용
- 동기 또는 비동기 발급 방식 선택

지원 전략:

- `SYNC_RDB`: API 요청 스레드에서 바로 데이터베이스까지 처리
- `ASYNC_QUEUE`: Kafka에 발행하고 워커가 후속 처리

### `CouponIssueProcessorService`

[CouponIssueProcessorService](/C:/Users/sooji/repository/flash-coupon/src/main/kotlin/com/flashcoupon/coupon/application/CouponIssueProcessorService.kt:16)는 정합성을 보장하는 핵심 서비스입니다.

현재 처리 순서:

1. 캠페인 조회
2. 발급 가능 시간 검증
3. 사용자 중복 발급 여부 확인
4. 비관적 락으로 재고 조회
5. 재고 차감
6. 발급 이력 저장

Redis를 사용하더라도 최종 정합성은 이 서비스와 RDB가 보장합니다.

### `InventoryGate`

`InventoryGate`는 데이터베이스까지 갈 필요가 없는 요청을 앞단에서 걸러내는 역할을 합니다.

지원 전략:

- `NONE`: 모든 요청을 데이터베이스로 전달
- `REDIS_DECR`: Redis 원자 감소 연산으로 DB 전에 선착순 컷 적용

[RedisInventoryGate](/C:/Users/sooji/repository/flash-coupon/src/main/kotlin/com/flashcoupon/coupon/infra/gate/RedisInventoryGate.kt:7)는 성능 최적화를 위한 계층입니다. 운영 환경에서는 Redis 재고와 RDB 재고가 일시적으로 어긋날 수 있으므로 보정 로직이 필요합니다.

### `IssueLockManager`

`IssueLockManager`는 락 구현을 추상화한 인터페이스입니다.

지원 전략:

- `LOCAL`: 단일 인스턴스를 위한 JVM 로컬 락
- `REDISSON`: 멀티 인스턴스를 위한 Redis 기반 분산 락

[RedissonIssueLockManager](/C:/Users/sooji/repository/flash-coupon/src/main/kotlin/com/flashcoupon/coupon/infra/lock/RedissonIssueLockManager.kt:7)는 멀티 인스턴스 환경에서 정합성을 검증하기 위한 확장 포인트입니다.

### Kafka Publisher / Consumer

비동기 모드에서는 발급 요청을 Kafka에 발행합니다.

- producer가 요청을 토픽에 발행합니다.
- consumer가 요청을 읽어서 실제 발급 로직을 수행합니다.

[CouponIssueKafkaConsumer](/C:/Users/sooji/repository/flash-coupon/src/main/kotlin/com/flashcoupon/coupon/infra/messaging/CouponIssueKafkaConsumer.kt:11)는 현재 기본 consumer입니다. 재시도, DLQ, outbox, 중복 소비 방지는 앞으로 추가할 작업입니다.

## 도메인 모델

### `CouponCampaign`

- 캠페인 코드
- 이름
- 발급 시작 시각
- 발급 종료 시각
- 총 수량

### `CouponInventory`

- 캠페인별 남은 수량
- 향후 낙관적 락 실험을 위한 `version` 필드

### `CouponIssuance`

- 캠페인 ID
- 사용자 ID
- 발급 시각

`campaign_id + user_id` 유니크 제약으로 DB 차원에서도 중복 발급을 막습니다.

## 현재 정합성 보장 전략

### 중복 발급 방지

- 애플리케이션 레벨 중복 체크
- DB 유니크 제약을 통한 최종 방어

### 초과 발급 방지

- 비관적 락으로 재고 조회
- 남은 수량 검증 후 차감
- 같은 트랜잭션에서 발급 이력 저장

이 구조는 단일 데이터베이스 기준으로 `100개 재고가 101건 발급되는 문제`를 막습니다.

## 단계별 확장 전략

### 1. RDB 기반 동기 처리

```yaml
coupon:
  issue:
    strategy: SYNC_RDB
    lock-type: LOCAL
    inventory-gate-type: NONE
```

장점:

- 가장 단순한 모델
- 정합성 설명이 가장 쉬움
- 병목 지점이 빠르게 드러남

한계:

- 모든 요청이 데이터베이스에 도달함
- 동시성이 높아질수록 락 경합과 커넥션 경합이 커짐

### 2. Redis 앞단 게이트

```yaml
coupon:
  issue:
    strategy: SYNC_RDB
    lock-type: LOCAL
    inventory-gate-type: REDIS_DECR
```

기대 효과:

- 데이터베이스에 도달하는 요청 수 감소
- DB 부하 감소
- 응답 시간 개선 가능성

추가로 필요한 작업:

- Redis/RDB 재고 보정
- 실패 시 보상 처리

### 3. 멀티 인스턴스 + 분산 락

```yaml
coupon:
  issue:
    strategy: SYNC_RDB
    lock-type: REDISSON
    inventory-gate-type: REDIS_DECR
```

검증 포인트:

- 인스턴스를 늘려도 정확히 100건만 발급되는가
- 장애 상황에서 락이 정상적으로 해제되는가

### 4. Kafka 비동기 처리

```yaml
coupon:
  issue:
    strategy: ASYNC_QUEUE
    lock-type: REDISSON
    inventory-gate-type: REDIS_DECR
```

기대 효과:

- API 응답 승인 속도 향상
- 큐를 통한 트래픽 스파이크 흡수

추가로 필요한 작업:

- 중복 소비 방지
- 재시도 및 복구 정책
- consumer lag 모니터링

## 실행 방법

### 로컬 인프라 실행

```bash
docker compose up -d
```

포함 서비스:

- MySQL 8.4
- Redis 7.2
- Kafka 7.6
- Zookeeper 7.6

### 애플리케이션 실행

Linux/macOS:

```bash
./gradlew bootRun
```

Windows:

```powershell
.\gradlew.bat bootRun
```

기본 부팅 시 샘플 캠페인 1건이 생성됩니다.

- code: `FLASH-100`
- total quantity: `100`

## 설정

[application.yml](/C:/Users/sooji/repository/flash-coupon/src/main/resources/application.yml:1)

```yaml
coupon:
  issue:
    strategy: SYNC_RDB
    lock-type: LOCAL
    inventory-gate-type: NONE
    topic: coupon-issue-requests
```

- `strategy`: 동기 처리 또는 Kafka 기반 비동기 처리 선택
- `lock-type`: 로컬 락 또는 Redis 기반 분산 락 선택
- `inventory-gate-type`: Redis 앞단 게이트 사용 여부 선택
- `topic`: 비동기 모드에서 사용할 Kafka 토픽 이름

## API 예시

### 요청

```http
POST /api/v1/campaigns/1/issue
Content-Type: application/json

{
  "userId": "user-123"
}
```

### 성공 응답

동기 모드:

```json
{
  "campaignId": 1,
  "userId": "user-123",
  "status": "ISSUED",
  "message": "coupon issued"
}
```

비동기 모드:

```json
{
  "campaignId": 1,
  "userId": "user-123",
  "status": "ACCEPTED",
  "message": "request accepted"
}
```

### 실패 응답 의미

- `409 CONFLICT`: 이미 발급된 사용자
- `410 GONE`: 품절
- `400 BAD REQUEST`: 발급 불가 상태이거나 잘못된 요청
- `404 NOT FOUND`: 존재하지 않는 캠페인

## 테스트 전략

현재 테스트 커버리지는 [CouponIssueFacadeTest](/C:/Users/sooji/repository/flash-coupon/src/test/kotlin/com/flashcoupon/coupon/CouponIssueFacadeTest.kt:27)에 있습니다.

포함 시나리오:

- 동일 사용자 중복 발급 차단
- 200개 동시 요청 중 정확히 100건 성공

추가할 테스트:

- Testcontainers 기반 MySQL, Redis, Kafka 통합 테스트
- 멀티 인스턴스 Redisson 락 검증 테스트
- Kafka 중복 소비 및 재시도 테스트
- Redis/RDB 재고 보정 테스트
- 장애 주입 테스트

## 부하 테스트 전략

이 프로젝트는 개선 과정을 수치로 증명할 때 더 큰 가치가 있습니다.

권장 도구:

- `k6`
- `nGrinder`
- `Locust`

예시 `k6` 스크립트:

```javascript
import http from 'k6/http';
import { check } from 'k6';

export const options = {
  scenarios: {
    flash_sale: {
      executor: 'constant-arrival-rate',
      rate: 5000,
      timeUnit: '1s',
      duration: '30s',
      preAllocatedVUs: 500,
      maxVUs: 3000,
    },
  },
};

export default function () {
  const userId = `user-${__VU}-${__ITER}`;
  const res = http.post('http://localhost:8080/api/v1/campaigns/1/issue', JSON.stringify({ userId }), {
    headers: { 'Content-Type': 'application/json' },
  });
  check(res, { 'status is acceptable': (r) => [202, 409, 410].includes(r.status) });
}
```

최소한 아래 단계는 비교하는 것이 좋습니다.

- RDB-only
- Redis gate
- Redis gate + distributed lock
- Redis gate + distributed lock + Kafka async

## 모니터링 포인트

- RPS, TPS
- 응답 시간 `p50`, `p95`, `p99`
- HTTP 상태 코드 분포
- DB connection pool 사용량
- DB CPU, row lock wait, query latency
- Redis ops/sec, connected clients, hit ratio
- Kafka consumer lag
- JVM heap, GC pause, thread count
- server CPU, memory, network

기본 모니터링 스택은 Actuator + Prometheus + Grafana를 의도하고 있습니다.

## 장애 및 운영 관점

운영에서는 정상 케이스보다 실패 케이스가 더 중요합니다. 아래 시나리오는 반드시 점검해야 합니다.

- Redis 재고는 줄었지만 DB 저장이 실패한 경우
- Kafka 발행은 성공했지만 소비가 지연되는 경우
- 같은 메시지가 여러 번 소비되는 경우
- 분산 락 보유 프로세스가 중간에 장애나는 경우
- DB 락 대기가 길어져 요청 타임아웃이 늘어나는 경우

## 추천 다음 단계

1. Flyway를 도입해 스키마 버전을 관리합니다.
2. Redis 재고 초기화 및 보정 정책을 추가합니다.
3. Kafka outbox 패턴을 추가합니다.
4. 멀티 인스턴스 실행 구성을 추가합니다.
5. `k6` 스크립트와 Grafana 대시보드를 저장소에 보관합니다.
