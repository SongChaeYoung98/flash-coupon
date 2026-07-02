# flash-coupon

`flash-coupon`은 선착순 타임딜 쿠폰 발급 시스템을 주제로 한 Kotlin + Spring Boot 프로젝트입니다. 단순히 쿠폰을 발급하는 API를 만드는 데서 끝나는 것이 아니라, 대량 트래픽 상황에서 정합성을 어떻게 지키고, 병목을 어떻게 줄이며, 그 개선 과정을 어떻게 증명할 것인지까지 포함해 설계한 프로젝트입니다.

이 프로젝트가 다루는 핵심 질문은 아래와 같습니다.

- 정각 오픈 시 짧은 시간에 수천~수만 건의 요청이 몰리면 서버는 어떻게 버텨야 하는가
- 선착순 100장 쿠폰을 여러 서버 인스턴스 환경에서도 정확히 100명에게만 발급할 수 있는가
- 같은 사용자가 동시에 여러 번 요청해도 중복 발급을 막을 수 있는가
- Redis, Kafka, 분산 락을 왜 도입했고, 도입 전후 무엇이 개선되었는가

## 프로젝트 목표

이 프로젝트는 아래 시나리오를 기준으로 구성되어 있습니다.

- 정각에 오픈되는 선착순 100명 한정 쿠폰 발급 API 제공
- 동일 사용자 중복 발급 방지
- 단일 인스턴스 환경에서의 정합성 보장
- 멀티 인스턴스 환경에서의 분산 락 검증
- Redis를 이용한 앞단 트래픽 절단
- Kafka를 이용한 비동기 발급 처리
- 부하 테스트와 모니터링을 통한 개선 근거 확보

## 현재 구현 범위

현재 코드베이스에는 다음 내용이 포함되어 있습니다.

- 쿠폰 발급 REST API
- 사용자별 중복 발급 방지
- RDB 비관적 락 기반 재고 차감
- Redis `DECR` 기반 재고 게이트 확장 포인트
- Redisson 기반 분산 락 확장 포인트
- Kafka 기반 비동기 처리 확장 포인트
- Spring Actuator + Prometheus 메트릭 노출
- 동시성 테스트 코드
- 로컬 실행용 `docker-compose.yml`

즉, 지금 상태에서도 `RDB 기반 동기 발급 모델`은 바로 실행할 수 있고, 이후 Redis, Kafka, 분산 락을 붙일 수 있도록 구조를 분리해 둔 상태입니다.

## 전체 구조

기본 처리 흐름은 아래와 같습니다.

1. 클라이언트가 쿠폰 발급 API를 호출합니다.
2. `InventoryGate`가 앞단에서 요청을 빠르게 걸러냅니다.
3. `IssueLockManager`가 요청 단위 락 전략을 적용합니다.
4. `CouponIssueFacade`가 동기 처리 또는 비동기 처리 전략을 선택합니다.
5. `CouponIssueProcessorService`가 실제 발급 정합성을 보장합니다.
6. 결과는 RDB에 반영되며, 비동기 모드에서는 Kafka 소비자가 후속 처리를 담당합니다.

이 구조의 핵심 의도는 아래와 같습니다.

- 앞단에서는 가능한 빨리 불필요한 요청을 줄입니다.
- 뒷단에서는 반드시 RDB 기준으로 최종 정합성을 보장합니다.
- 동기/비동기, 로컬 락/분산 락, RDB-only/Redis 게이트를 전략으로 분리해 단계적으로 교체할 수 있게 합니다.

## 패키지 구조

```text
src/main/kotlin/com/flashcoupon/coupon
├─ api          # Controller, request/response, exception handler
├─ application  # facade, use case, properties, port
├─ domain       # entity, repository, enum
└─ infra        # redis, redisson, kafka, config, bootstrap
```

각 레이어의 역할은 다음과 같습니다.

- `api`: HTTP 요청과 응답을 처리합니다.
- `application`: 발급 유스케이스를 오케스트레이션합니다.
- `domain`: 쿠폰 캠페인, 재고, 발급 이력 같은 핵심 상태를 표현합니다.
- `infra`: Redis, Kafka, Redisson 같은 외부 기술 연동을 담당합니다.

## 핵심 클래스

### `CouponIssueFacade`

[CouponIssueFacade](/C:/Users/sooji/repository/flash-coupon/src/main/kotlin/com/flashcoupon/coupon/application/CouponIssueFacade.kt:12)는 발급 요청의 진입점입니다.

주요 역할:

- 앞단 게이트 적용
- 락 전략 적용
- 동기식 또는 비동기식 발급 전략 선택

현재 지원 전략:

- `SYNC_RDB`: API 요청 스레드에서 바로 DB까지 처리
- `ASYNC_QUEUE`: Kafka에 적재하고 워커가 후처리

### `CouponIssueProcessorService`

[CouponIssueProcessorService](/C:/Users/sooji/repository/flash-coupon/src/main/kotlin/com/flashcoupon/coupon/application/CouponIssueProcessorService.kt:16)는 실제 정합성을 보장하는 핵심 서비스입니다.

현재 처리 순서는 다음과 같습니다.

1. 캠페인 조회
2. 발급 가능 시간 검증
3. 사용자 중복 발급 여부 확인
4. 재고 row를 비관적 락으로 조회
5. 재고 차감
6. 발급 이력 저장

이 서비스는 최종 발급 성공 여부를 결정하는 기준점입니다. Redis를 쓰더라도 최종 정합성은 이 서비스와 RDB가 보장합니다.

### `InventoryGate`

`InventoryGate`는 DB까지 가지 않아도 되는 요청을 앞단에서 미리 걸러내기 위한 계층입니다.

지원 전략:

- `NONE`: 모든 요청을 DB로 전달
- `REDIS_DECR`: Redis 원자 연산으로 남은 수량을 먼저 감소시켜 선착순 컷 적용

[RedisInventoryGate](/C:/Users/sooji/repository/flash-coupon/src/main/kotlin/com/flashcoupon/coupon/infra/gate/RedisInventoryGate.kt:7)는 성능 최적화를 위한 계층입니다. 다만 Redis 수량과 RDB 수량이 일시적으로 어긋날 수 있으므로, 운영 단계에서는 보정 전략이 필요합니다.

### `IssueLockManager`

`IssueLockManager`는 락 구현을 추상화한 포트입니다.

지원 전략:

- `LOCAL`: 단일 인스턴스에서 JVM 내부 락 사용
- `REDISSON`: 멀티 인스턴스에서 Redis 기반 분산 락 사용

[RedissonIssueLockManager](/C:/Users/sooji/repository/flash-coupon/src/main/kotlin/com/flashcoupon/coupon/infra/lock/RedissonIssueLockManager.kt:7)는 멀티 인스턴스 환경에서 정합성을 검증하기 위한 확장 포인트입니다.

### Kafka Publisher / Consumer

비동기 모드에서는 발급 요청을 Kafka에 적재합니다.

- Producer는 요청을 토픽에 발행합니다.
- Consumer는 토픽에서 요청을 읽어 실제 발급 로직을 수행합니다.

[CouponIssueKafkaConsumer](/C:/Users/sooji/repository/flash-coupon/src/main/kotlin/com/flashcoupon/coupon/infra/messaging/CouponIssueKafkaConsumer.kt:11)는 현재 기본 소비자 역할을 합니다. 이후 재시도, DLQ, 아웃박스 패턴, 중복 소비 방지 정책을 추가할 수 있습니다.

## 도메인 모델

### `CouponCampaign`

- 캠페인 코드
- 이름
- 발급 시작 시각
- 발급 종료 시각
- 총 수량

현재 시각 기준으로 발급 가능 여부를 판단합니다.

### `CouponInventory`

- 캠페인별 남은 수량
- `version` 필드 포함

현재는 비관적 락 기반으로 동작하지만, 이후 낙관적 락 실험도 가능하도록 `@Version` 필드를 열어 두었습니다.

### `CouponIssuance`

- 캠페인 ID
- 사용자 ID
- 발급 시각

`campaign_id + user_id` 유니크 제약을 걸어 DB 차원에서도 중복 발급을 막습니다.

## 현재 정합성 보장 방식

현재 구현은 아래 두 축으로 정합성을 지킵니다.

### 중복 발급 방지

- 애플리케이션 레벨 중복 조회
- DB 유니크 제약으로 최종 방어

즉, 애플리케이션 체크를 통과하더라도 경쟁 상태가 생기면 최종적으로 DB가 한 번 더 막아줍니다.

### 초과 발급 방지

- 재고 row를 비관적 락으로 조회
- 남은 수량 검증 후 차감
- 같은 트랜잭션에서 발급 이력 저장

이 구조를 통해 단일 DB 기준으로 `100장 재고가 101장 이상 발급되는 문제`를 막을 수 있습니다.

## 단계별 확장 전략

이 프로젝트는 처음부터 복잡한 구조를 모두 적용하는 대신, 병목을 확인하면서 단계적으로 고도화하는 흐름을 전제로 합니다.

### 1단계: RDB 기반 동기 처리

```yaml
coupon:
  issue:
    strategy: SYNC_RDB
    lock-type: LOCAL
    inventory-gate-type: NONE
```

특징:

- 가장 단순합니다.
- 정합성 설명이 쉽습니다.
- 병목 구간이 명확하게 드러납니다.

한계:

- 모든 요청이 DB까지 들어갑니다.
- 동시 요청이 많아지면 락 경합과 커넥션 경쟁이 커집니다.

### 2단계: Redis 앞단 게이트

```yaml
coupon:
  issue:
    strategy: SYNC_RDB
    lock-type: LOCAL
    inventory-gate-type: REDIS_DECR
```

특징:

- Redis에서 먼저 선착순 컷을 적용합니다.
- DB에 도달하는 요청 수를 줄입니다.

효과:

- DB 부하 감소
- 응답 시간 개선 가능

주의할 점:

- Redis 재고와 RDB 재고 보정 전략 필요
- 실패 시 보상 처리 필요

### 3단계: 멀티 인스턴스 + 분산 락

```yaml
coupon:
  issue:
    strategy: SYNC_RDB
    lock-type: REDISSON
    inventory-gate-type: REDIS_DECR
```

특징:

- 서버를 2대 이상 띄우는 상황을 가정합니다.
- 분산 환경에서도 동일 자원에 대한 동시 접근을 제어합니다.

검증 포인트:

- 인스턴스를 늘려도 정확히 100건만 발급되는가
- 장애 상황에서도 락이 정상적으로 정리되는가

### 4단계: Kafka 비동기 처리

```yaml
coupon:
  issue:
    strategy: ASYNC_QUEUE
    lock-type: REDISSON
    inventory-gate-type: REDIS_DECR
```

특징:

- API는 빠르게 요청을 수락합니다.
- 실제 저장은 워커가 처리합니다.

효과:

- API 응답 지연 감소
- 트래픽 스파이크를 큐로 흡수 가능

주의할 점:

- 중복 소비 방지 필요
- 재처리 정책 필요
- lag 모니터링 필수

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

## 설정값

[application.yml](/C:/Users/sooji/repository/flash-coupon/src/main/resources/application.yml:1)

```yaml
coupon:
  issue:
    strategy: SYNC_RDB
    lock-type: LOCAL
    inventory-gate-type: NONE
    topic: coupon-issue-requests
```

설명:

- `strategy`: 동기 처리 또는 Kafka 비동기 처리 선택
- `lock-type`: 로컬 락 또는 Redis 분산 락 선택
- `inventory-gate-type`: Redis 게이트 사용 여부 선택
- `topic`: Kafka 비동기 모드에서 사용할 토픽 이름

## API 예시

### 요청

```http
POST /api/v1/campaigns/1/issue
Content-Type: application/json

{
  "userId": "user-123"
}
```

### 성공 응답 예시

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

### 실패 응답 성격

- `409 CONFLICT`: 이미 발급된 사용자
- `410 GONE`: 재고 소진
- `400 BAD REQUEST`: 발급 가능 시간이 아니거나 잘못된 요청
- `404 NOT FOUND`: 존재하지 않는 캠페인

## 테스트 전략

현재 테스트는 [CouponIssueFacadeTest](/C:/Users/sooji/repository/flash-coupon/src/test/kotlin/com/flashcoupon/coupon/CouponIssueFacadeTest.kt:27)에 포함되어 있습니다.

포함된 시나리오:

- 동일 사용자 중복 발급 차단
- 200개 동시 요청 중 정확히 100건만 성공

검증 결과:

- `./gradlew test`
- `./gradlew.bat test`

이후 추가할 테스트:

- Testcontainers 기반 MySQL, Redis, Kafka 통합 테스트
- 멀티 인스턴스 Redisson 분산 락 검증 테스트
- Kafka 중복 소비 및 재처리 테스트
- Redis 재고와 RDB 재고 보정 테스트
- 장애 주입 테스트

## 부하 테스트 전략

이 프로젝트는 코드 구현 자체보다 `개선 과정을 수치로 증명하는 것`이 더 중요합니다.

권장 도구:

- `k6`
- `nGrinder`
- `Locust`

예시 k6 스크립트:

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

반드시 비교할 구간:

- RDB-only
- Redis 게이트 적용
- Redis 게이트 + 분산 락
- Redis 게이트 + 분산 락 + Kafka 비동기

## 모니터링 포인트

반드시 남겨야 할 지표:

- RPS, TPS
- 응답 시간 `p50`, `p95`, `p99`
- HTTP 상태 코드 분포
- DB connection pool 사용량
- DB CPU, row lock wait, query latency
- Redis ops/sec, connected clients, hit ratio
- Kafka consumer lag
- JVM heap, GC pause, thread 수
- 서버 CPU, memory, network

Actuator + Prometheus + Grafana 조합으로 보는 것을 권장합니다.

## 장애 및 운영 포인트

운영 단계에서는 성공 케이스보다 실패 케이스 분석이 더 중요합니다.

대표적으로 확인해야 할 항목:

- Redis에서 재고를 줄였는데 DB 저장이 실패한 경우
- Kafka 발행은 성공했지만 소비가 지연되는 경우
- 같은 메시지가 중복 소비되는 경우
- 분산 락 홀더 장애 시 락이 정상 정리되는 경우
- DB 락 대기가 길어져 타임아웃이 증가하는 경우

## 다음 작업 추천

1. Flyway 도입으로 스키마 버전 관리 분리
2. Redis 재고 초기화 및 보정 정책 추가
3. Kafka 아웃박스 패턴 추가
4. 멀티 인스턴스 실행 구성 추가
5. k6 스크립트와 Grafana 대시보드 파일 저장

## 커밋용 변경 요약

이번 변경은 아래 범위로 요약할 수 있습니다.

- Spring Boot + Kotlin 기반 프로젝트 스캐폴딩 추가
- 쿠폰 캠페인, 재고, 발급 이력 도메인 및 JPA 저장소 구현
- RDB 비관적 락 기반 동기 발급 로직 구현
- Redis 게이트, Redisson 분산 락, Kafka 비동기 처리 확장 포인트 추가
- 동시성 테스트 및 로컬 실행용 Docker Compose 추가
- README 아키텍처 문서 정리