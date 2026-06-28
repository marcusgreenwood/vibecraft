# 💰 Vibecraft Core - Economy API 연동 가이드 (API Usage Manual)

이 문서는 **Vibecraft Core** 모듈이 제공하는 **가상계좌 및 실물 수표 시스템**을 다른 Fabric 모드나 스크립트 개발자가 손쉽게 연동하여 유저들의 재화 잔액을 조회, 지급, 차감, 또는 송금할 수 있도록 설계된 공식 API 가이드북입니다.

본 모드는 코블몬(Cobblemon)과 무관하게 작동하는 단독 범용 이코노미 모드이므로, 경제 연동이 필요한 어떤 모드와도 안전하게 통합할 수 있습니다.

---

## 🔌 1. 의존성 (Dependency) 설정 방법

타 모드에서 본 API를 안전하게 호출하려면, 모드 빌드 및 배포 설정에 **Vibecraft Core**를 종속성으로 추가해야 합니다.

### A. `fabric.mod.json` 설정
모드가 로드될 때 Vibecraft Core 모드가 먼저 로딩되어 가상계좌 데이터베이스가 기동되도록 설정합니다.
```json
{
  "depends": {
    "fabricloader": ">=0.16.0",
    "minecraft": "~1.21.1",
    "vibecraft": "*"
  }
}
```

### B. `build.gradle` 설정
개발 환경(IDE)에서 API 클래스(`EconomyManager`)를 임포트하여 컴파일할 수 있도록 JAR 파일을 참조시킵니다.
```groovy
repositories {
    flatDir {
        dirs 'libs' // libs 폴더에 core-1.0.0.jar 파일을 넣어둡니다.
    }
}

dependencies {
    // compileOnly 혹은 implementation으로 Vibecraft Core 모드를 참조합니다.
    modImplementation "com.vibecraft:core-1.0.0"
}
```

---

## 🚀 2. 핵심 API 사용 방법

모든 가상계좌 거래와 수표 검증 로직은 `com.vibecraft.rating.EconomyManager` 클래스의 싱글톤 인스턴스를 통해 수행됩니다.

### 1) 싱글톤 인스턴스 획득 (Instance Retrieval)
모든 API 호출은 아래의 싱글톤 메소드를 통해 시작됩니다.
*   **Java**: `EconomyManager economy = EconomyManager.getInstance();`
*   **Kotlin**: `val economy = EconomyManager.getInstance()`

---

### 2) 계좌 잔액 조회 (Get Player Balance)
특정 플레이어의 현재 가상계좌 잔액을 조회합니다. 계좌가 존재하지 않는 신규 유저의 경우 기본값인 `0`이 반환됩니다.
*   **Method**: `public int getBalance(UUID uuid)`
*   **Example (Java)**:
```java
UUID playerUuid = player.getUuid();
int goldAmount = EconomyManager.getInstance().getBalance(playerUuid);
player.sendMessage(Text.literal("내 잔액: " + goldAmount + " 골드"));
```

---

### 3) 계좌 잔액 지급 (Add Balance / Deposit)
플레이어에게 특정 액수만큼의 재화를 안전하게 지급(입금)합니다.
*   **Method**: `public synchronized boolean addBalance(UUID uuid, int amount)`
*   **Parameters**:
    *   `uuid`: 지급 대상 플레이어의 UUID
    *   `amount`: 지급할 골드 금액 (음수 전달 시 무시되며 `false` 반환)
*   **Returns**: 성공 시 `true`, 실패 시 `false`
*   **Example (Java)**:
```java
UUID playerUuid = player.getUuid();
boolean success = EconomyManager.getInstance().addBalance(playerUuid, 500); // 500 골드 지급
if (success) {
    player.sendMessage(Text.literal("💰 500 골드가 입금되었습니다."));
}
```

---

### 4) 계좌 잔액 차감 (Subtract Balance / Deduct / Withdraw)
아이템 구매, 퀘스트 참가비 등의 이유로 플레이어의 가상계좌에서 골드를 차감(출금)합니다. 대상의 현재 잔액이 차감하려는 액수보다 작으면 차감이 자동으로 거부되고 `false`를 반환하므로, **잔액 부족 에러를 자연스럽게 예방**해 줍니다.
*   **Method**: `public synchronized boolean subtractBalance(UUID uuid, int amount)`
*   **Parameters**:
    *   `uuid`: 차감 대상 플레이어의 UUID
    *   `amount`: 차감할 골드 금액 (음수 전달 또는 잔액 부족 시 `false` 반환)
*   **Returns**: 차감 성공 시 `true` (잔액 자동 차감 완료), 잔액 부족 또는 실패 시 `false`
*   **Example (Java)**:
```java
UUID playerUuid = player.getUuid();
int price = 1000;

// subtractBalance는 한 번에 잔액 검증(Check)과 차감(Deduct)을 스레드-세이프하게 처리합니다.
boolean purchased = EconomyManager.getInstance().subtractBalance(playerUuid, price);
if (purchased) {
    player.sendMessage(Text.literal("✅ 아이템 구매 성공! 1,000 골드가 차감되었습니다."));
    // 아이템 지급 로직 기재...
} else {
    player.sendMessage(Text.literal("❌ 보유하신 골드가 부족합니다!"));
}
```

---

### 5) 계좌 잔액 강제 고정 (Set Balance)
플레이어의 재화를 강제로 특정 값으로 조정하여 고정시킵니다. (이벤트 보상 초기화 또는 관리자 설정용)
*   **Method**: `public synchronized void setBalance(UUID uuid, int amount)`
*   **Example (Java)**:
```java
EconomyManager.getInstance().setBalance(player.getUuid(), 10000); // 계좌를 10,000 골드로 강제 조정
```

---

### 6) 유저 간 송금 (Transfer Balance)
특정 플레이어의 계좌에서 다른 플레이어의 계좌로 지정한 액수만큼 재화를 스레드-세이프하게 이체합니다.
*   **Method**: `public synchronized boolean transfer(UUID from, UUID to, int amount)`
*   **Returns**: 송신자의 잔액이 충분하여 송금이 성공적으로 처리된 경우 `true`, 실패 시 `false`
*   **Example (Java)**:
```java
UUID sender = playerA.getUuid();
UUID receiver = playerB.getUuid();

boolean sent = EconomyManager.getInstance().transfer(sender, receiver, 300);
if (sent) {
    playerA.sendMessage(Text.literal("이체 완료: " + playerB.getName().getString() + " 님에게 300골드를 보냈습니다."));
}
```

---

### 7) 실물 골드 수표 여부 검증 (Voucher Validation)
플레이어의 손에 들려 있는 마인크래프트 아이템(`ItemStack`)이 본 모드 이코노미에서 합법적으로 발행된 **유효한 수표 지폐 아이템인지 검증**합니다.
*   **Method**: `public static boolean isGoldVoucher(ItemStack stack)`
*   **Example (Java)**:
```java
ItemStack heldItem = player.getMainHandStack();
if (EconomyManager.isGoldVoucher(heldItem)) {
    // 유효한 수표임이 확인되었으므로, nbt에서 금액("voucherAmount")을 추출해 활용할 수 있습니다.
    net.minecraft.component.type.NbtComponent customData = heldItem.get(net.minecraft.component.DataComponentTypes.CUSTOM_DATA);
    if (customData != null) {
        int amount = customData.copyNbt().getInt("voucherAmount");
        player.sendMessage(Text.literal("이 수표는 " + amount + " 골드 상당의 진짜 수표입니다."));
    }
}
```

---

## 🔒 3. 동시성 보장 및 안정성 설계 (Concurrency & Thread-Safety)
*   **Thread-Safe**: `EconomyManager` 내의 모든 재화 변경 API(`addBalance`, `subtractBalance`, `setBalance`, `transfer`)는 자바의 **`synchronized`** 및 **`ConcurrentHashMap`**을 기반으로 설계되어 있습니다.
*   멀티스레드로 동작하는 대형 멀티 서버 환경에서 수십 명의 플레이어가 동시에 거래를 요청하더라도, 데이터가 꼬이거나 계좌 복사 버그가 발생하는 현상이 물리적으로 원천 차단됩니다.
