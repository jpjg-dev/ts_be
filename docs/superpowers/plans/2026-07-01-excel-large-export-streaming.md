# 대용량 엑셀(CSV) 전체 다운로드 스트리밍 (문제1 / B-8) Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** 자산현황(memberassetdetails)·자산내역(memberaccount) 그리드의 "미선택 전체 다운로드"가 (a) **현재 검색 필터를 무시하고 DB 전체를 긁는 버그**를 고치고, (b) 3만 건 하드캡을 없애며, (c) 100만+ 규모에서도 브라우저/서버 메모리를 상수로 유지하고, (d) 누가 받든 엑셀로 열리도록(≤104만행/파일 고정행수 분할 + zip) 만든다.

**Architecture:** 기존에 검증된 검색 WHERE절과 DTO 매퍼를 그대로 재사용하되, export 전용 **키셋(커서) 페이징** sibling 쿼리를 추가해 깊은 OFFSET 스캔을 피한다. 백엔드는 배치 단위로 순회하며 `StreamingResponseBody`로 CSV를 흘려보낸다(메모리 O(배치)). 총건수가 파일당 한계(100만)를 넘으면 `ZipOutputStream`으로 `part_1.csv, part_2.csv...`를 스트리밍 압축한다. 프론트는 axios `responseType:'blob'`로 바이트만 받아 그대로 저장한다(SheetJS로 워크북을 메모리에 구성하지 않는다).

**Tech Stack:** Spring Boot 3.4(`StreamingResponseBody`), 순수 CSV(UTF-8 BOM) + `java.util.zip.ZipOutputStream` — **신규 백엔드 의존성 0개**. 프론트는 기존 axios + 브라우저 네이티브 `Blob`/`URL.createObjectURL`. 테스트는 JUnit5(`spring-boot-starter-test`, 이미 있음) + curl.

## 포맷/설계 결정 요약 (면접 방어카드 = 코드보다 중요)

이 결정들의 근거는 세션 논의에서 나왔다. Task 마지막에 `docs/hardening-change-history.md`로 옮긴다.

- **CSV(≠xlsx/POI):** 1M+ 안전 다운로드의 본질은 "스트리밍"이지 "셀 서식"이 아니다. 프로젝트에 POI 의존성 없음, `taekjun` 모듈도 이미 CSV 패턴. CSV는 신규 의존성 0 + 스트리밍 자연스러움 + 행 한계 없음. 서식이 진짜 필요해지면 `CsvExportWriter`를 SXSSF 구현으로 교체(인터페이스 유지).
- **고정행수 분할(≠년도 분할):** "엑셀 뷰어 104만행 한계"는 시스템이 아니라 사용자가 부딪히는 벽이고, 개발자가 풀어야 한다. 년도 분할은 바쁜 구간이 한계를 또 넘어 **보장이 안 됨(분포 의존)**. 고정행수(≤100만/파일)는 **분포 독립적으로 무조건 각 파일이 열림** + group-by 없어 단순 + 날짜 없는 현황에도 적용됨.
- **동기 스트리밍(≠비동기 export job):** 진짜 초대용량 운영이면 비동기 job + 오브젝트스토리지 + presigned URL이 정석이지만, 포트폴리오/사내툴엔 YAGNI. 동기 스트리밍으로 견고성을 확보하고 비동기는 "확장 경로"로 문서화한다(아래 Task 6). AWS S3 SDK가 이미 build.gradle에 있어 확장 시 재활용 가능.
- **키셋 페이징(export 전용):** OFFSET은 깊은 페이지에서 앞 행을 다 스캔해 버려 100만째가 느리다("오래 걸림"의 원인). export는 처음→끝 순차라 키셋이 딱 맞고 페이지당 상수시간. **그리드 UI는 임의 페이지 점프가 필요해 OFFSET 유지**(키셋으로 갈아엎지 않는다).

## Global Constraints

- 로컬 테스트 전용 자격증명(운영 값 아님): JWT secret `local-test-secret-key-local-test-secret-key`, MySQL `tesseris`/`a123456789`(docker port 33006), 앱 포트 19091, 테스트 로그인 `perfuser00002@test.local`/`Test1234!`(로그인 필드는 `username`).
- **신규 백엔드 의존성 추가 금지**(CSV+zip은 JDK 표준으로 충분).
- **검색 필터 로직 중복 구현 금지** — 기존 검색 WHERE절/DTO 매퍼를 재사용한다. export 쿼리는 기존 쿼리를 미러링한 **sibling**으로 추가하되 필터 조건은 동일하게 유지하고 키셋 조건 1줄 + ORDER BY만 더한다.
- **상수:** `CsvExportWriter`/`ExcelDownloadService`에 `MAX_ROWS_PER_FILE = 1_000_000`(엑셀 한계 1,048,576 아래 안전 마진), `EXPORT_BATCH_SIZE = 5000`(키셋 배치).
- **그리드(OFFSET 페이징) 코드는 건드리지 않는다.** export 경로만 신규.
- 이 기능 영역에 기존 JUnit 없음 → **evidence-first(curl 재현→개선→재검증)**. 단, `CsvExportWriter`의 순수 로직(escaping/청크 경계/zip 엔트리 수)은 Spring 없이 돌아가는 JUnit 1개를 남긴다(비자명 로직엔 러너블 체크 필수).
- 진행 기록은 마지막 Task에서 `docs/hardening-change-history.md`(Decision Log 포맷)에 추가.

---

## Phase A: 재사용 엔진 (키셋 쿼리 + export 조회 메서드 + CsvExportWriter)

### Task A1: 재사용 CSV/ZIP 라이터 + 순수 로직 테스트

**Files:**
- Create: `src/main/java/com/jakdang/labs/api/jihun/common/util/CsvExportWriter.java`
- Test: `src/test/java/com/jakdang/labs/api/jihun/common/util/CsvExportWriterTest.java`

**Interfaces:**
- Produces:
  - `static <T> void CsvExportWriter.writeCsv(OutputStream out, List<String> headers, Supplier<List<T>> nextBatch, Function<T,List<Object>> toRow) throws IOException` — 단일 CSV. `nextBatch`는 빈 리스트 반환 시 종료(커서는 호출자 클로저가 관리).
  - `static <T> void CsvExportWriter.writeZippedCsv(OutputStream out, List<String> headers, Supplier<List<T>> nextBatch, Function<T,List<Object>> toRow, int maxRowsPerFile, String baseFileName) throws IOException` — `baseFileName_1.csv, _2.csv...`를 zip 엔트리로.

- [ ] **Step 1: 실패 테스트 작성**

```java
package com.jakdang.labs.api.jihun.common.util;

import org.junit.jupiter.api.Test;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import static org.junit.jupiter.api.Assertions.*;

class CsvExportWriterTest {

    // 배치 공급자: 미리 나눠둔 배치들을 순서대로, 소진되면 빈 리스트.
    private static Supplier<List<String>> batches(List<List<String>> data) {
        AtomicInteger i = new AtomicInteger(0);
        return () -> {
            int idx = i.getAndIncrement();
            return idx < data.size() ? data.get(idx) : List.of();
        };
    }

    @Test
    void writeCsv_hasBomHeaderAndEscapesSpecialChars() throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        CsvExportWriter.writeCsv(
            out,
            List.of("a", "b"),
            batches(List.of(List.of("x", "y,z"))),   // 2번째 배치는 없음 → 종료
            s -> List.of(s.split("\\|", -1)[0], s.contains("|") ? s.split("\\|", -1)[1] : "")
        );
        String csv = out.toString(StandardCharsets.UTF_8);
        assertTrue(csv.startsWith("﻿"), "BOM으로 시작해야 함");
        assertTrue(csv.contains("a,b\r\n"), "헤더 행");
        // "y,z"는 콤마 포함이므로 따옴표로 감싸져야 함
        assertTrue(csv.contains("\"y,z\""), "콤마 포함 값은 quoting: " + csv);
    }

    @Test
    void writeZippedCsv_splitsByMaxRowsIntoSeparateEntries() throws IOException {
        // 5행, maxRowsPerFile=2 → 3개 파일(2,2,1)
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        CsvExportWriter.writeZippedCsv(
            out,
            List.of("n"),
            batches(List.of(List.of("1", "2", "3"), List.of("4", "5"))), // 배치가 청크 경계를 가로지름
            s -> List.of(s),
            2,
            "part"
        );

        Map<String, Integer> dataRowsPerEntry = new LinkedHashMap<>();
        try (ZipInputStream zis = new ZipInputStream(new ByteArrayInputStream(out.toByteArray()))) {
            ZipEntry e;
            while ((e = zis.getNextEntry()) != null) {
                String content = new String(zis.readAllBytes(), StandardCharsets.UTF_8);
                // 헤더 1행 + BOM 제외, 데이터 행 수 = 전체 개행 수 - 1(헤더)
                long lines = content.chars().filter(c -> c == '\n').count();
                dataRowsPerEntry.put(e.getName(), (int) (lines - 1));
            }
        }
        assertEquals(3, dataRowsPerEntry.size(), "3개 엔트리: " + dataRowsPerEntry);
        assertEquals(List.of("part_1.csv", "part_2.csv", "part_3.csv"),
            new ArrayList<>(dataRowsPerEntry.keySet()));
        assertEquals(List.of(2, 2, 1), new ArrayList<>(dataRowsPerEntry.values()));
    }
}
```

- [ ] **Step 2: 테스트 실패 확인**

Run: `./gradlew test --tests "com.jakdang.labs.api.jihun.common.util.CsvExportWriterTest"`
Expected: FAIL — `CsvExportWriter` 클래스 없음(compile error).

- [ ] **Step 3: 최소 구현**

```java
package com.jakdang.labs.api.jihun.common.util;

import java.io.BufferedWriter;
import java.io.IOException;
import java.io.OutputStream;
import java.io.OutputStreamWriter;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.function.Function;
import java.util.function.Supplier;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/**
 * 페이지 단위로 공급되는 행을 CSV로 스트리밍한다.
 * SRP: CSV 쓰기만 안다(DB/페이징/도메인 모름). 커서는 nextBatch 클로저(호출자)가 관리.
 * OCP: 새 export = headers/nextBatch/toRow 람다 3개만 주면 됨(이 클래스 수정 0).
 */
public final class CsvExportWriter {

    private static final String BOM = "﻿";

    private CsvExportWriter() {}

    /** 단일 CSV 스트리밍. */
    public static <T> void writeCsv(OutputStream out, List<String> headers,
            Supplier<List<T>> nextBatch, Function<T, List<Object>> toRow) throws IOException {
        Writer w = new BufferedWriter(new OutputStreamWriter(out, StandardCharsets.UTF_8));
        w.write(BOM);
        writeRow(w, headers.toArray());
        List<T> batch;
        while (!(batch = nextBatch.get()).isEmpty()) {
            for (T row : batch) writeRow(w, toRow.apply(row).toArray());
            w.flush(); // 배치마다 흘려보냄 → 메모리 O(배치)
        }
        w.flush(); // Writer는 여기서 close하지 않는다(zip/응답 스트림 수명은 호출자 소유)
    }

    /** 고정행수 분할 + zip 스트리밍. 각 엔트리 baseFileName_N.csv (각자 BOM+헤더). */
    public static <T> void writeZippedCsv(OutputStream out, List<String> headers,
            Supplier<List<T>> nextBatch, Function<T, List<Object>> toRow,
            int maxRowsPerFile, String baseFileName) throws IOException {
        ZipOutputStream zos = new ZipOutputStream(out, StandardCharsets.UTF_8);
        int fileNo = 0;
        int rowsInFile = 0;
        Writer w = null;
        List<T> batch;
        while (!(batch = nextBatch.get()).isEmpty()) {
            for (T row : batch) {
                if (w == null || rowsInFile >= maxRowsPerFile) {
                    if (w != null) { w.flush(); zos.closeEntry(); }
                    fileNo++;
                    zos.putNextEntry(new ZipEntry(baseFileName + "_" + fileNo + ".csv"));
                    w = new BufferedWriter(new OutputStreamWriter(zos, StandardCharsets.UTF_8));
                    w.write(BOM);
                    writeRow(w, headers.toArray());
                    rowsInFile = 0;
                }
                writeRow(w, toRow.apply(row).toArray());
                rowsInFile++;
            }
        }
        if (w != null) { w.flush(); zos.closeEntry(); }
        else {
            // 데이터가 0건이어도 빈 파일 하나는 남긴다(사용자가 "결과 없음"을 파일로 확인).
            zos.putNextEntry(new ZipEntry(baseFileName + "_1.csv"));
            Writer ew = new BufferedWriter(new OutputStreamWriter(zos, StandardCharsets.UTF_8));
            ew.write(BOM); writeRow(ew, headers.toArray()); ew.flush();
            zos.closeEntry();
        }
        zos.finish();
    }

    private static void writeRow(Writer w, Object[] values) throws IOException {
        for (int i = 0; i < values.length; i++) {
            if (i > 0) w.write(',');
            w.write(escape(values[i]));
        }
        w.write("\r\n");
    }

    private static String escape(Object value) {
        String s = value == null ? "" : String.valueOf(value);
        if (s.indexOf(',') >= 0 || s.indexOf('"') >= 0 || s.indexOf('\n') >= 0 || s.indexOf('\r') >= 0) {
            return '"' + s.replace("\"", "\"\"") + '"';
        }
        return s;
    }
}
```

- [ ] **Step 4: 테스트 통과 확인**

Run: `./gradlew test --tests "com.jakdang.labs.api.jihun.common.util.CsvExportWriterTest"`
Expected: PASS (2 tests).

- [ ] **Step 5: Commit**

```bash
git add src/main/java/com/jakdang/labs/api/jihun/common/util/CsvExportWriter.java \
        src/test/java/com/jakdang/labs/api/jihun/common/util/CsvExportWriterTest.java
git commit -m "feat: 재사용 CSV/ZIP 스트리밍 라이터 추가 (고정행수 분할)"
```

---

### Task A2: 현황 — 키셋 export 쿼리 + 서비스 조회 메서드

**Files:**
- Modify: `src/main/java/com/jakdang/labs/api/jihun/memberassetdetails/repository/AjgMemberAssetDetailsRepository.java`
- Modify: `src/main/java/com/jakdang/labs/api/jihun/memberassetdetails/service/AjgMemberAssetDetailsService.java`

**Interfaces:**
- Consumes: 기존 `mapToDto(Object[])`(private, 18컬럼), `normalizeSearchKeyword(String)`(private), `AjgMemberAssetDetailsCountRepository.countMemberAssetDetails(email,name,phone,roleIndex)`(기존).
- Produces:
  - `List<Object[]> AjgMemberAssetDetailsRepository.findMemberAssetDetailsForExport(String userEmail, String userName, String userPhone, Integer userRoleIndex, Integer lastUserIndex, Pageable pageable)` — 기존 `findMemberAssetDetails`와 동일 SELECT(18컬럼) + `AND (:lastUserIndex IS NULL OR u.user_index < :lastUserIndex)` + `ORDER BY u.user_index DESC`.
  - `List<MemberAssetDetailsResponseDto> AjgMemberAssetDetailsService.findForExport(String userEmail, String userName, String userPhone, Integer userRoleIndex, Integer lastUserIndex, int limit)`
  - `long AjgMemberAssetDetailsService.countForExport(String userEmail, String userName, String userPhone, Integer userRoleIndex)`

- [ ] **Step 1: 리포지토리에 키셋 export 쿼리 추가**

`AjgMemberAssetDetailsRepository.java`의 `findMemberAssetDetails` 바로 아래에 추가. **SELECT/JOIN은 기존과 완전히 동일**(18컬럼 순서 그대로여야 `mapToDto` 재사용됨), WHERE에 키셋 조건 1줄 + ORDER BY만 추가:

```java
    @Query(value = """
        SELECT
            u.user_index as userIndex,
            us.id as userId,
            us.name as userName,
            us.phone as userPhone,
            us.email as userEmail,
            r.user_role_kor_nm as userRoleKorNm,
            s.store_name as storeName,
            (c.user_cm_deposit + c.user_cm_withdrawal) as userCmCurrent,
            (c.user_cmp_deposit + c.user_cmp_withdrawal) as userCmpCurrent,
            (c.user_cash_deposit + c.user_cash_withdrawal) as userCashCurrent,
            us.createdAt as userCreateTime,
            t4.user_bank_name as userBankName,
            u.user_bank_number as userBankNumber,
            u.user_bank_holder as userBankHolder,
            u.user_jumin as userJumin,
            t6_us.id as suggestionUserId,
            t6_us.name as suggestionUserName,
            FORMAT(IFNULL(t7.total_cash, 0), '###,###.##') as temporaryStoreCashValue
        FROM user_tesseris u
        LEFT JOIN users us ON u.users_id = us.id
        LEFT JOIN user_cm c ON u.user_index = c.user_cm_index
        LEFT JOIN user_role r ON u.user_role_index = r.user_role_index
        LEFT JOIN store s ON u.user_index = s.user_index
        LEFT JOIN user_bank t4 ON u.user_bank_index = t4.user_bank_index
        LEFT JOIN suggestion_user t5 ON u.user_index = t5.recommendation_user_index
        LEFT JOIN user_tesseris t6 ON t5.suggestion_user_index = t6.user_index
        LEFT JOIN users t6_us ON t6.users_id = t6_us.id
        LEFT JOIN (
            SELECT store_user_index, SUM(temporary_store_cash_value) AS total_cash
            FROM temporary_regular_master
            GROUP BY store_user_index
        ) t7 ON u.user_index = t7.store_user_index
        WHERE (:userEmail IS NULL OR SUBSTRING_INDEX(us.email, '@', 1) LIKE CONCAT('%', :userEmail, '%'))
        AND (:userName IS NULL OR us.name LIKE CONCAT('%', :userName, '%'))
        AND (:userPhone IS NULL OR us.phone LIKE CONCAT('%', :userPhone, '%'))
        AND (:userRoleIndex IS NULL OR u.user_role_index = :userRoleIndex)
        AND (:lastUserIndex IS NULL OR u.user_index < :lastUserIndex)
        ORDER BY u.user_index DESC
        """, nativeQuery = true)
    List<Object[]> findMemberAssetDetailsForExport(
        @Param("userEmail") String userEmail,
        @Param("userName") String userName,
        @Param("userPhone") String userPhone,
        @Param("userRoleIndex") Integer userRoleIndex,
        @Param("lastUserIndex") Integer lastUserIndex,
        Pageable pageable
    );
```

- [ ] **Step 2: 서비스에 export 조회/카운트 메서드 추가**

`AjgMemberAssetDetailsService.java`에 추가(기존 `mapToDto`/`normalizeSearchKeyword`/`countRepository` 재사용). import에 `java.util.List` 등은 이미 있음:

```java
    /** export용 키셋 조회 (lastUserIndex 이후 limit개). 마지막 페이지면 limit 미만 반환. */
    public List<MemberAssetDetailsResponseDto> findForExport(String userEmail, String userName,
            String userPhone, Integer userRoleIndex, Integer lastUserIndex, int limit) {
        List<Object[]> rows = ajgMemberAssetDetailsRepository.findMemberAssetDetailsForExport(
            normalizeSearchKeyword(userEmail), normalizeSearchKeyword(userName),
            normalizeSearchKeyword(userPhone), userRoleIndex, lastUserIndex,
            org.springframework.data.domain.PageRequest.of(0, limit));
        return rows.stream().map(this::mapToDto).collect(Collectors.toList());
    }

    /** export 대상 총건수 (csv vs zip 결정용). 기존 count 쿼리 재사용. */
    public long countForExport(String userEmail, String userName, String userPhone, Integer userRoleIndex) {
        return ajgMemberAssetDetailsCountRepository.countMemberAssetDetails(
            normalizeSearchKeyword(userEmail), normalizeSearchKeyword(userName),
            normalizeSearchKeyword(userPhone), userRoleIndex);
    }
```

- [ ] **Step 3: 컴파일 확인**

Run: `./gradlew compileJava`
Expected: BUILD SUCCESSFUL.

- [ ] **Step 4: Commit**

```bash
git add src/main/java/com/jakdang/labs/api/jihun/memberassetdetails/repository/AjgMemberAssetDetailsRepository.java \
        src/main/java/com/jakdang/labs/api/jihun/memberassetdetails/service/AjgMemberAssetDetailsService.java
git commit -m "feat: 현황 export용 키셋 조회/카운트 추가 (필터 재사용)"
```

---

### Task A3: 내역 — 키셋 export 쿼리 + 서비스 조회 메서드

**Files:**
- Modify: `src/main/java/com/jakdang/labs/api/jihun/memberaccount/repository/AjhUserCmLogRepository.java`
- Modify: `src/main/java/com/jakdang/labs/api/jihun/memberaccount/service/UserCmLogService.java`

**Interfaces:**
- Consumes: 기존 `convertToDto(UserCmLog)`(private), `processLikeParameter(String)`(private), `parseDateTime(String)`(private), `searchUserCmLogs(UserCmLogSearchRequestDto)`(count 재사용용).
- Produces:
  - `List<UserCmLog> AjhUserCmLogRepository.findBySearchCriteriaWithLikeForExport(<findBySearchCriteriaWithLike와 동일 파라미터>, Long lastId, Pageable pageable)`
  - `List<UserCmLogResponseDto> UserCmLogService.findForExport(String eventTriggerUserEmail, String eventPartyUserEmail, String eventPartyUserName, Long userRoleIndex, Long userRoleIndex2, Long userCmLogValueTypeIndex, String startDateStr, String endDateStr, Long userCmLogPaymentIndex, Long userCmLogTransactionTypeIndex, Long lastId, int limit)`
  - `long UserCmLogService.countForExport(UserCmLogSearchRequestDto req)`

- [ ] **Step 1: 리포지토리에 키셋 export 쿼리 추가**

`AjhUserCmLogRepository.java`의 `findBySearchCriteriaWithLike` 아래에 추가. **WHERE 조건은 기존과 동일**, 키셋 1줄만 추가, `Page` 대신 `List` 반환(count 불필요):

```java
        @Query("""
                        SELECT DISTINCT ucl FROM UserCmLog ucl
                        LEFT JOIN FETCH ucl.userIndexEventTrigger etu
                        LEFT JOIN FETCH ucl.userIndexEventParty epu
                        WHERE (:triggerUserEmail IS NULL OR :triggerUserEmail = '' OR 
                               etu.usersId.email LIKE CONCAT('%', :triggerUserEmail, '%') OR 
                               etu.usersId.id LIKE CONCAT('%', :triggerUserEmail, '%'))
                          AND (:partyUserEmail IS NULL OR :partyUserEmail = '' OR 
                               epu.usersId.email LIKE CONCAT('%', :partyUserEmail, '%') OR 
                               epu.usersId.id LIKE CONCAT('%', :partyUserEmail, '%'))
                          AND (:partyUserName IS NULL OR :partyUserName = '' OR 
                               epu.usersId.name LIKE CONCAT('%', :partyUserName, '%'))
                          AND (:triggerRoleIndex IS NULL OR :triggerRoleIndex = 0 OR etu.userRoleIndex = :triggerRoleIndex)
                          AND (:partyRoleIndex IS NULL OR :partyRoleIndex = 0 OR epu.userRoleIndex = :partyRoleIndex)
                          AND (:valueTypeIndex IS NULL OR :valueTypeIndex = 0 OR ucl.userCmLogValueTypeIndex = :valueTypeIndex)
                          AND (:startDate IS NULL OR ucl.userCmLogCreateTime >= :startDate)
                          AND (:endDate IS NULL OR ucl.userCmLogCreateTime <= :endDate)
                          AND (:paymentIndex IS NULL OR :paymentIndex = 0 OR ucl.userCmLogPaymentIndex = :paymentIndex)
                          AND (:transactionTypeIndex IS NULL OR :transactionTypeIndex = 0 OR ucl.userCmLogTransactionTypeIndex = :transactionTypeIndex)
                          AND (:lastId IS NULL OR ucl.userCmLogIndex < :lastId)
                        ORDER BY ucl.userCmLogIndex DESC
                        """)
        List<UserCmLog> findBySearchCriteriaWithLikeForExport(
                        @Param("triggerUserEmail") String triggerUserEmail,
                        @Param("partyUserEmail") String partyUserEmail,
                        @Param("partyUserName") String partyUserName,
                        @Param("triggerRoleIndex") Long triggerRoleIndex,
                        @Param("partyRoleIndex") Long partyRoleIndex,
                        @Param("valueTypeIndex") Long valueTypeIndex,
                        @Param("startDate") LocalDateTime startDate,
                        @Param("endDate") LocalDateTime endDate,
                        @Param("paymentIndex") Long paymentIndex,
                        @Param("transactionTypeIndex") Long transactionTypeIndex,
                        @Param("lastId") Long lastId,
                        Pageable pageable);
```

- [ ] **Step 2: 서비스에 export 조회/카운트 메서드 추가**

`UserCmLogService.java`에 추가. 기존 `searchUserCmLogs`의 파라미터 처리 방식(`processLikeParameter`, `parseDateTime`)을 그대로 따른다:

```java
    /** export용 키셋 조회 (lastId 이후 limit개). */
    public List<UserCmLogResponseDto> findForExport(String eventTriggerUserEmail, String eventPartyUserEmail,
            String eventPartyUserName, Long userRoleIndex, Long userRoleIndex2, Long userCmLogValueTypeIndex,
            String startDateStr, String endDateStr, Long userCmLogPaymentIndex, Long userCmLogTransactionTypeIndex,
            Long lastId, int limit) {
        List<UserCmLog> rows = userCmLogRepository.findBySearchCriteriaWithLikeForExport(
            processLikeParameter(eventTriggerUserEmail),
            processLikeParameter(eventPartyUserEmail),
            processLikeParameter(eventPartyUserName),
            userRoleIndex,       // trigger role
            userRoleIndex2,      // party role
            userCmLogValueTypeIndex,
            parseDateTime(startDateStr),
            parseDateTime(endDateStr),
            userCmLogPaymentIndex,
            userCmLogTransactionTypeIndex,
            lastId,
            PageRequest.of(0, limit));
        return rows.stream().map(this::convertToDto).collect(Collectors.toList());
    }

    /** export 대상 총건수 (csv vs zip 결정용). 기존 검색(size=1)의 totalElements 재사용. */
    public long countForExport(UserCmLogSearchRequestDto req) {
        req.setPage(0);
        req.setSize(1);
        Map<String, Object> r = searchUserCmLogs(req);
        Object total = r.get("totalElements");
        return total instanceof Number ? ((Number) total).longValue() : 0L;
    }
```

> 주의: `findBySearchCriteriaWithLike`의 role 파라미터 순서는 `(triggerRoleIndex, partyRoleIndex)`다. 기존 `searchUserCmLogs`는 `searchRequest.getUserRoleIndex()`(trigger), `getUserRoleIndex2()`(party) 순으로 넘긴다 — 위 `findForExport`도 `userRoleIndex`(trigger)→triggerRoleIndex, `userRoleIndex2`(party)→partyRoleIndex로 동일하게 맞춤.

- [ ] **Step 3: 컴파일 확인**

Run: `./gradlew compileJava`
Expected: BUILD SUCCESSFUL.

- [ ] **Step 4: Commit**

```bash
git add src/main/java/com/jakdang/labs/api/jihun/memberaccount/repository/AjhUserCmLogRepository.java \
        src/main/java/com/jakdang/labs/api/jihun/memberaccount/service/UserCmLogService.java
git commit -m "feat: 내역 export용 키셋 조회/카운트 추가 (필터 재사용)"
```

---

## Phase B: 오케스트레이션 (스트리밍 컨트롤러/서비스, csv↔zip 결정, 버그 수정)

### Task B1: ExcelDownloadService 재작성 (스트리밍 오케스트레이션)

**Files:**
- Modify: `src/main/java/com/jakdang/labs/api/jihun/common/service/ExcelDownloadService.java` (기존 내용 전면 교체)

**Interfaces:**
- Consumes: `AjgMemberAssetDetailsService.findForExport/countForExport`(A2), `UserCmLogService.findForExport/countForExport`(A3), `CsvExportWriter`(A1), `UserCmLogSearchRequestDto`(빌더).
- Produces:
  - `public static final int ExcelDownloadService.MAX_ROWS_PER_FILE = 1_000_000;`
  - `boolean ExcelDownloadService.needsZipMemberAssetDetails(String userEmail, String userName, String userPhone, Integer userRoleIndex)`
  - `void ExcelDownloadService.streamMemberAssetDetails(String userEmail, String userName, String userPhone, Integer userRoleIndex, boolean zip, OutputStream out) throws IOException`
  - `boolean ExcelDownloadService.needsZipMemberAccount(UserCmLogSearchRequestDto filter)`
  - `void ExcelDownloadService.streamMemberAccount(UserCmLogSearchRequestDto filter, boolean zip, OutputStream out) throws IOException`

- [ ] **Step 1: 파일 전면 교체**

기존 `ExcelDownloadService`(옛 `getMemberAccountExcelData`/`getMemberAssetDetailsExcelData` + `ExcelDownloadRepository`/`ExcelDownloadDto` 의존)를 통째로 아래로 교체:

```java
package com.jakdang.labs.api.jihun.common.service;

import com.jakdang.labs.api.jihun.common.util.CsvExportWriter;
import com.jakdang.labs.api.jihun.memberaccount.dto.UserCmLogResponseDto;
import com.jakdang.labs.api.jihun.memberaccount.dto.UserCmLogSearchRequestDto;
import com.jakdang.labs.api.jihun.memberaccount.service.UserCmLogService;
import com.jakdang.labs.api.jihun.memberassetdetails.dto.MemberAssetDetailsResponseDto;
import com.jakdang.labs.api.jihun.memberassetdetails.service.AjgMemberAssetDetailsService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.io.IOException;
import java.io.OutputStream;
import java.util.Arrays;
import java.util.List;
import java.util.function.Function;
import java.util.function.Supplier;

/**
 * 엑셀(CSV) 다운로드 스트리밍 오케스트레이션.
 * 필터/매핑은 각 도메인 서비스(검색과 동일 로직) 재사용, 쓰기는 CsvExportWriter 재사용.
 * 총건수 > MAX_ROWS_PER_FILE 이면 고정행수 분할 zip, 아니면 단일 csv.
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
@Slf4j
public class ExcelDownloadService {

    public static final int MAX_ROWS_PER_FILE = 1_000_000; // 엑셀 한계 1,048,576 아래
    private static final int EXPORT_BATCH_SIZE = 5000;

    private final AjgMemberAssetDetailsService memberAssetDetailsService;
    private final UserCmLogService userCmLogService;

    // ===== 현황 =====

    public boolean needsZipMemberAssetDetails(String userEmail, String userName, String userPhone, Integer userRoleIndex) {
        return memberAssetDetailsService.countForExport(userEmail, userName, userPhone, userRoleIndex) > MAX_ROWS_PER_FILE;
    }

    public void streamMemberAssetDetails(String userEmail, String userName, String userPhone,
            Integer userRoleIndex, boolean zip, OutputStream out) throws IOException {
        List<String> headers = List.of("사용자번호", "사용자ID", "사용자역할", "사용자이름",
            "사용자전화번호", "가맹점명", "TS현재잔액", "CMP현재잔액", "현금현재잔액");

        Integer[] cursor = { null }; // 키셋 커서(마지막 user_index), 클로저에서 갱신
        Supplier<List<MemberAssetDetailsResponseDto>> nextBatch = () -> {
            List<MemberAssetDetailsResponseDto> b = memberAssetDetailsService.findForExport(
                userEmail, userName, userPhone, userRoleIndex, cursor[0], EXPORT_BATCH_SIZE);
            if (!b.isEmpty()) cursor[0] = b.get(b.size() - 1).getUserIndex();
            return b;
        };
        Function<MemberAssetDetailsResponseDto, List<Object>> toRow = d -> Arrays.asList(
            d.getUserIndex(),
            (d.getUserEmail() != null && !d.getUserEmail().isBlank()) ? d.getUserEmail() : d.getUserId(),
            d.getUserRoleKorNm(), d.getUserName(), d.getUserPhone(), d.getStoreName(),
            d.getUserCmCurrent(), d.getUserCmpCurrent(), d.getUserCashCurrent());

        if (zip) CsvExportWriter.writeZippedCsv(out, headers, nextBatch, toRow, MAX_ROWS_PER_FILE, "member_asset_details");
        else CsvExportWriter.writeCsv(out, headers, nextBatch, toRow);
    }

    // ===== 내역 =====

    public boolean needsZipMemberAccount(UserCmLogSearchRequestDto filter) {
        return userCmLogService.countForExport(cloneFilter(filter)) > MAX_ROWS_PER_FILE;
    }

    public void streamMemberAccount(UserCmLogSearchRequestDto f, boolean zip, OutputStream out) throws IOException {
        List<String> headers = List.of("거래번호", "TS", "거래사유", "거래시간", "쿠폰금액",
            "요청자이메일", "요청자역할", "상대방이메일", "상대방이름", "상대방역할", "거래유형");

        Long[] cursor = { null }; // 키셋 커서(마지막 userCmLogIndex)
        Supplier<List<UserCmLogResponseDto>> nextBatch = () -> {
            List<UserCmLogResponseDto> b = userCmLogService.findForExport(
                f.getEventTriggerUserEmail(), f.getEventPartyUserEmail(), f.getEventPartyUserName(),
                f.getUserRoleIndex(), f.getUserRoleIndex2(), f.getUserCmLogValueTypeIndex(),
                f.getUserCmLogCreateTimeStart(), f.getUserCmLogCreateTimeEnd(),
                f.getUserCmLogPaymentIndex(), f.getUserCmLogTransactionTypeIndex(),
                cursor[0], EXPORT_BATCH_SIZE);
            if (!b.isEmpty()) cursor[0] = b.get(b.size() - 1).getUserCmLogIndex();
            return b;
        };
        Function<UserCmLogResponseDto, List<Object>> toRow = d -> Arrays.asList(
            d.getUserCmLogIndex(), d.getUserCmLogValue(), d.getUserCmLogReason(),
            d.getUserCmLogCreateTime(), d.getUserCouponValue(),
            d.getEventTriggerUserEmail(), d.getEventTriggerUserRole(),
            d.getEventPartyUserEmail(), d.getEventPartyUserName(), d.getEventPartyUserRole(),
            d.getTransactionTypeName());

        if (zip) CsvExportWriter.writeZippedCsv(out, headers, nextBatch, toRow, MAX_ROWS_PER_FILE, "member_account");
        else CsvExportWriter.writeCsv(out, headers, nextBatch, toRow);
    }

    // countForExport가 page/size를 변경하므로 원본 필터를 오염시키지 않도록 복제
    private UserCmLogSearchRequestDto cloneFilter(UserCmLogSearchRequestDto s) {
        return UserCmLogSearchRequestDto.builder()
            .eventTriggerUserEmail(s.getEventTriggerUserEmail())
            .eventPartyUserEmail(s.getEventPartyUserEmail())
            .eventPartyUserName(s.getEventPartyUserName())
            .userRoleIndex(s.getUserRoleIndex())
            .userRoleIndex2(s.getUserRoleIndex2())
            .userCmLogValueTypeIndex(s.getUserCmLogValueTypeIndex())
            .userCmLogCreateTimeStart(s.getUserCmLogCreateTimeStart())
            .userCmLogCreateTimeEnd(s.getUserCmLogCreateTimeEnd())
            .userCmLogPaymentIndex(s.getUserCmLogPaymentIndex())
            .userCmLogTransactionTypeIndex(s.getUserCmLogTransactionTypeIndex())
            .build();
    }
}
```

- [ ] **Step 2: 컴파일 확인 (여기서 옛 의존 참조가 드러남)**

Run: `./gradlew compileJava`
Expected: 이 시점엔 `ExcelDownloadController`가 아직 옛 메서드(`getMemberAccountExcelData` 등)를 호출하므로 **컴파일 에러 예상** → B2에서 컨트롤러를 교체하면 해소. (A1~A3만 커밋된 상태에서 B1만 하면 컨트롤러가 깨지는 게 정상. B1+B2를 한 흐름으로 진행.)

- [ ] **Step 3: (B2 완료 후) Commit** — B2와 함께 커밋.

---

### Task B2: ExcelDownloadController 재작성 (StreamingResponseBody)

**Files:**
- Modify: `src/main/java/com/jakdang/labs/api/jihun/common/controller/ExcelDownloadController.java` (전면 교체)

**Interfaces:**
- Consumes: `ExcelDownloadService`(B1), `UserCmLogSearchRequestDto`.
- Produces: `GET /api/common/exceldownload/memberassetdetails`(필터 쿼리파라미터), `GET /api/common/exceldownload/memberaccount`(필터 쿼리파라미터). 응답 = `text/csv` 또는 `application/zip` (총건수 기준 자동).

- [ ] **Step 1: 파일 전면 교체**

```java
package com.jakdang.labs.api.jihun.common.controller;

import com.jakdang.labs.api.jihun.common.service.ExcelDownloadService;
import com.jakdang.labs.api.jihun.memberaccount.dto.UserCmLogSearchRequestDto;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.method.annotation.StreamingResponseBody;

@RestController
@RequestMapping("/api/common/exceldownload")
@RequiredArgsConstructor
@Slf4j
public class ExcelDownloadController {

    private final ExcelDownloadService excelDownloadService;

    /** 회원 자산 현황 CSV/ZIP 스트리밍 (검색 필터 반영, 건수 제한 없음). */
    @GetMapping("/memberassetdetails")
    public ResponseEntity<StreamingResponseBody> exportMemberAssetDetails(
            @RequestParam(required = false) String userEmail,
            @RequestParam(required = false) String userName,
            @RequestParam(required = false) String userPhone,
            @RequestParam(required = false) Integer userRoleIndex) {

        boolean zip = excelDownloadService.needsZipMemberAssetDetails(userEmail, userName, userPhone, userRoleIndex);
        StreamingResponseBody body = os ->
            excelDownloadService.streamMemberAssetDetails(userEmail, userName, userPhone, userRoleIndex, zip, os);
        return build(body, zip, "member_asset_details");
    }

    /** 회원 자산 내역 CSV/ZIP 스트리밍 (검색 필터 반영, 건수 제한 없음). */
    @GetMapping("/memberaccount")
    public ResponseEntity<StreamingResponseBody> exportMemberAccount(
            @RequestParam(required = false) String eventTriggerUserEmail,
            @RequestParam(required = false) String eventPartyUserEmail,
            @RequestParam(required = false) String eventPartyUserName,
            @RequestParam(required = false) Long userRoleIndex,
            @RequestParam(required = false) Long userRoleIndex2,
            @RequestParam(required = false) Long userCmLogValueTypeIndex,
            @RequestParam(required = false) String userCmLogCreateTimeStart,
            @RequestParam(required = false) String userCmLogCreateTimeEnd,
            @RequestParam(required = false) Long userCmLogPaymentIndex,
            @RequestParam(required = false) Long userCmLogTransactionTypeIndex) {

        UserCmLogSearchRequestDto filter = UserCmLogSearchRequestDto.builder()
            .eventTriggerUserEmail(eventTriggerUserEmail)
            .eventPartyUserEmail(eventPartyUserEmail)
            .eventPartyUserName(eventPartyUserName)
            .userRoleIndex(userRoleIndex)
            .userRoleIndex2(userRoleIndex2)
            .userCmLogValueTypeIndex(userCmLogValueTypeIndex)
            .userCmLogCreateTimeStart(userCmLogCreateTimeStart)
            .userCmLogCreateTimeEnd(userCmLogCreateTimeEnd)
            .userCmLogPaymentIndex(userCmLogPaymentIndex)
            .userCmLogTransactionTypeIndex(userCmLogTransactionTypeIndex)
            .build();

        boolean zip = excelDownloadService.needsZipMemberAccount(filter);
        StreamingResponseBody body = os -> excelDownloadService.streamMemberAccount(filter, zip, os);
        return build(body, zip, "member_account");
    }

    private ResponseEntity<StreamingResponseBody> build(StreamingResponseBody body, boolean zip, String base) {
        String filename = base + (zip ? ".zip" : ".csv");
        MediaType type = zip ? MediaType.parseMediaType("application/zip")
                             : MediaType.parseMediaType("text/csv; charset=UTF-8");
        return ResponseEntity.ok()
            .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + filename + "\"")
            .contentType(type)
            .body(body);
    }
}
```

- [ ] **Step 2: 컴파일 확인**

Run: `./gradlew compileJava`
Expected: BUILD SUCCESSFUL (B1의 새 서비스 시그니처와 매칭).

- [ ] **Step 3: Commit (B1 + B2 함께)**

```bash
git add src/main/java/com/jakdang/labs/api/jihun/common/service/ExcelDownloadService.java \
        src/main/java/com/jakdang/labs/api/jihun/common/controller/ExcelDownloadController.java
git commit -m "feat: 엑셀 다운로드를 필터 반영 CSV/ZIP 스트리밍으로 교체 (미선택=필터 전체 버그 수정)"
```

---

### Task B3: 죽은 코드 삭제

**Files:**
- Delete: `src/main/java/com/jakdang/labs/api/jihun/common/repository/ExcelDownloadRepository.java`
- Delete: `src/main/java/com/jakdang/labs/api/jihun/common/dto/ExcelDownloadDto.java`

- [ ] **Step 1: 잔여 참조 확인**

Run: `grep -rn "ExcelDownloadRepository\|ExcelDownloadDto" src/main/java --include=*.java`
Expected: 두 파일 자기 선언 외 참조 없음(옛 `ExcelDownloadService` 제거로 유일 사용처 사라짐). `ExcelDownloadConfig`(→`ExcelDownloadProperties`, `taekjun`에서 사용)는 **무관**하므로 건드리지 않는다.

- [ ] **Step 2: 삭제 + 컴파일**

```bash
git rm src/main/java/com/jakdang/labs/api/jihun/common/repository/ExcelDownloadRepository.java \
       src/main/java/com/jakdang/labs/api/jihun/common/dto/ExcelDownloadDto.java
./gradlew compileJava
```
Expected: BUILD SUCCESSFUL.

- [ ] **Step 3: Commit**

```bash
git commit -m "refactor: 죽은 엑셀 최적화 레이어(Repository/Dto) 삭제"
```

---

### Task B4: 백엔드 evidence 검증 (curl, 필터 정합성 = 버그 수정 증명)

**Files:** (없음 — 검증만)

- [ ] **Step 1: 서버 기동 후 토큰 획득**

```bash
TOKEN=$(curl -s -X POST "http://localhost:19091/api/auth/login" \
  -H "Content-Type: application/json" \
  -d '{"username":"perfuser00002@test.local","password":"Test1234!"}' | grep -o '"accessToken":"[^"]*"' | sed 's/.*:"//;s/"//')
echo "$TOKEN" | head -c 20
```
(로그인 응답 구조가 다르면 필드명만 조정.)

- [ ] **Step 2: 현황 — 필터 정합성 (버그 수정 핵심 증거)**

```bash
# /search로 필터 매칭 총건수 확인
curl -s "http://localhost:19091/api/memberassetdetails/search?userName=김&page=0&size=1" \
  -H "Authorization: Bearer $TOKEN" | grep -o '"totalElements":[0-9]*'

# 동일 필터로 export → 헤더 제외 데이터 행 수가 totalElements와 같아야 함
curl -s "http://localhost:19091/api/common/exceldownload/memberassetdetails?userName=%EA%B9%80" \
  -H "Authorization: Bearer $TOKEN" -o /tmp/ad_filtered.csv
echo "csv 데이터행: $(($(wc -l < /tmp/ad_filtered.csv) - 1))"
```
Expected: `csv 데이터행 == totalElements`. (이전 버그: 필터 무시하고 전체가 나왔음.)

- [ ] **Step 3: 내역 — 필터 정합성**

```bash
curl -s -X POST "http://localhost:19091/api/memberaccount/search" \
  -H "Authorization: Bearer $TOKEN" -H "Content-Type: application/json" \
  -d '{"eventTriggerUserEmail":"perfuser","page":0,"size":1}' | grep -o '"totalElements":[0-9]*'

curl -s "http://localhost:19091/api/common/exceldownload/memberaccount?eventTriggerUserEmail=perfuser" \
  -H "Authorization: Bearer $TOKEN" -o /tmp/ma_filtered.csv
echo "csv 데이터행: $(($(wc -l < /tmp/ma_filtered.csv) - 1))"
```
Expected: 일치.

- [ ] **Step 4: BOM/인코딩 + 무필터 전체 확인**

```bash
xxd /tmp/ad_filtered.csv | head -1   # ef bb bf (UTF-8 BOM)로 시작
curl -s "http://localhost:19091/api/common/exceldownload/memberassetdetails" \
  -H "Authorization: Bearer $TOKEN" -o /tmp/ad_all.csv
echo "무필터 전체행: $(($(wc -l < /tmp/ad_all.csv) - 1))"   # 3만 캡 없이 실제 회원수
```
Expected: BOM 확인, 전체행이 3만에서 안 잘림.

> zip 분기(총건수 > 100만)는 Task 6(대량 시드)에서 검증. 이 시점 테스트 DB가 100만 미만이면 항상 단일 csv가 정상.

- [ ] **Step 5: 검증 결과 메모** — 수치를 스크래치에 기록(Task 7 문서화에 사용).

---

## Phase C: 프론트엔드 배선 (미선택 전체 = 필터 관통 스트리밍)

### Task C1: API 정의 교체 (JihunAuth.jsx)

**Files:**
- Modify: `ERP-Tesseris-react-admin/src/api/auth/JihunAuth.jsx:22-23`

**Interfaces:**
- Produces:
  - `exportMemberAccountExcel(params) => Promise<AxiosResponse<Blob>>`
  - `exportMemberAssetDetailsExcel(params) => Promise<AxiosResponse<Blob>>`

- [ ] **Step 1: 라인 22-23 교체**

```js
// 엑셀 다운로드 API (검색 필터 반영, CSV/ZIP 스트리밍 — blob 수신)
export const exportMemberAccountExcel = (params) =>
  api.get("/common/exceldownload/memberaccount", { params, responseType: "blob" });
export const exportMemberAssetDetailsExcel = (params) =>
  api.get("/common/exceldownload/memberassetdetails", { params, responseType: "blob" });
```

- [ ] **Step 2: 공용 blob 저장 헬퍼 추가 (중복 방지)**

`ERP-Tesseris-react-admin/src/components/feature/jihun/common/ExcelCommon.jsx` 하단에 추가(현황/내역 둘 다 씀 → DRY):

```js
/**
 * 서버 스트리밍 응답(blob)을 그대로 파일로 저장.
 * Content-Disposition의 filename을 우선 사용(.csv/.zip 자동), 없으면 fallback.
 */
export const saveBlobResponse = (response, fallbackName) => {
  const cd = response.headers?.['content-disposition'] || '';
  const match = /filename="?([^"]+)"?/.exec(cd);
  const filename = match ? decodeURIComponent(match[1]) : fallbackName;
  const url = URL.createObjectURL(new Blob([response.data]));
  const link = document.createElement('a');
  link.href = url;
  link.download = filename;
  document.body.appendChild(link);
  link.click();
  document.body.removeChild(link);
  URL.revokeObjectURL(url);
};
```

- [ ] **Step 3: Commit**

```bash
git add ERP-Tesseris-react-admin/src/api/auth/JihunAuth.jsx \
        ERP-Tesseris-react-admin/src/components/feature/jihun/common/ExcelCommon.jsx
git commit -m "feat: 엑셀 스트리밍 export API + blob 저장 헬퍼 추가"
```

---

### Task C2: 현황 폼 배선 (MemberAssetDetailsForm.jsx)

**Files:**
- Modify: `ERP-Tesseris-react-admin/src/components/forms/jihun/memberassetdetails/MemberAssetDetailsForm.jsx`

- [ ] **Step 1: import 교체**

`:4-11` 영역:

```js
import {
  ajgMemberAssetDetails,
  ajgMemberAssetDetailsSearch,
  ajgMemberAssetDetailsLookupGrades,
  ajgMemberAssetDetailsPayment,
  ajgMemberAssetDetailsCollection,
  exportMemberAssetDetailsExcel
} from "../../../../api/auth/JihunAuth.jsx"
import { downloadExcel, saveBlobResponse } from "../../../feature/jihun/common/ExcelCommon.jsx"
```

- [ ] **Step 2: `handleExcelDownload`의 else(전체) 분기 교체**

기존 else 블록(`ajgMemberAssetDetails(0, maxRecords)` + 30000 캡 + 청크 루프, 대략 `MemberAssetDetailsForm.jsx:432`~`setLoading(false)`)을 통째로 교체. **여기가 버그 수정 지점: 현재 formData 필터를 파라미터로 넘김:**

```js
      } else {
        console.log('선택 없음 → 현재 필터에 매칭되는 전체 스트리밍 다운로드');
        setLoading(true);
        try {
          const params = {};
          if (formData.id) params.userEmail = formData.id.trim();
          if (formData.name) params.userName = formData.name.trim();
          if (formData.phone) params.userPhone = formData.phone.trim();
          if (formData.grade) params.userRoleIndex = parseInt(formData.grade);
          const response = await exportMemberAssetDetailsExcel(params);
          saveBlobResponse(response, `회원자산현황_전체_${new Date().toISOString().split('T')[0]}.csv`);
        } catch (e) {
          console.error('엑셀 다운로드 오류:', e);
          showToast("error", '엑셀 다운로드 중 오류가 발생했습니다.');
        } finally {
          setLoading(false);
        }
      }
```

- [ ] **Step 3: 미사용 import 정리 확인**

`ajgMemberAssetDetails`가 이 파일에서 그리드 로딩용으로 여전히 쓰이는지 확인(쓰임 — 그대로 둠). 청크 로직 삭제로 더 이상 안 쓰는 변수/함수 없나 ESLint로 확인.

Run: `cd ERP-Tesseris-react-admin && npx eslint src/components/forms/jihun/memberassetdetails/MemberAssetDetailsForm.jsx`
Expected: 0 errors.

- [ ] **Step 4: 브라우저 수동 검증**

`preview_start`(react dev) 후 자산현황 화면:
1. **무선택 + 무필터** → 다운로드 클릭 → `.csv` 저장, `preview_network`로 `/common/exceldownload/memberassetdetails` 요청 확인.
2. **무선택 + 필터(이름 입력 후 검색)** → 다운로드 → CSV 행 수 == 화면 `totalCount`. (버그 수정 확인: 예전엔 전체가 나왔음)
3. **선택 몇 개 체크** → 다운로드 → 기존 "선택항목"(SheetJS) 분기 여전히 정상(회귀).

- [ ] **Step 5: Commit**

```bash
git add ERP-Tesseris-react-admin/src/components/forms/jihun/memberassetdetails/MemberAssetDetailsForm.jsx
git commit -m "fix: 현황 미선택 다운로드가 현재 필터를 반영하도록(전체DB 긁던 버그) + 스트리밍 전환"
```

---

### Task C3: 내역 폼 배선 (MemberAssetSearchForm.jsx)

**Files:**
- Modify: `ERP-Tesseris-react-admin/src/components/forms/jihun/memberaccount/MemberAssetSearchForm.jsx`

- [ ] **Step 1: import 교체**

`:3-10` 영역(기존 `excelDownloadMemberAccount` 제거):

```js
import {
  memberaccountSearch,
  memberaccountGetAll,
  memberaccountLookupRoles,
  memberaccountLookupTransactionTypes,
  exportMemberAccountExcel
} from "../../../../api/auth/JihunAuth.jsx"
import { downloadExcel, saveBlobResponse } from "../../../feature/jihun/common/ExcelCommon.jsx"
```

- [ ] **Step 2: `handleExcelDownload`의 else 분기 교체**

기존 else 블록(`excelDownloadMemberAccount` count/청크 루프, 대략 `MemberAssetSearchForm.jsx:340`~`setLoading(false)`)을 통째로 교체. 필터 파라미터를 `performSearch`의 매핑과 동일하게 구성:

```js
      } else {
        setLoading(true);
        try {
          const params = {};
          if (formData.fromId) params.eventTriggerUserEmail = formData.fromId.trim();
          if (formData.toId) params.eventPartyUserEmail = formData.toId.trim();
          if (formData.fromGrade) params.userRoleIndex = parseInt(formData.fromGrade);
          if (formData.toGrade) params.userRoleIndex2 = parseInt(formData.toGrade);
          if (formData.fromDate) params.userCmLogCreateTimeStart = formData.fromDate;
          if (formData.toDate) params.userCmLogCreateTimeEnd = formData.toDate;
          if (formData.transactionType) params.userCmLogTransactionTypeIndex = parseInt(formData.transactionType);
          const response = await exportMemberAccountExcel(params);
          saveBlobResponse(response, `회원자산내역_전체_${new Date().toISOString().split('T')[0]}.csv`);
        } catch (e) {
          console.error('엑셀 다운로드 오류:', e);
          toast.error('엑셀 다운로드 중 오류가 발생했습니다.');
        } finally {
          setLoading(false);
        }
      }
```

- [ ] **Step 3: ESLint 확인**

Run: `cd ERP-Tesseris-react-admin && npx eslint src/components/forms/jihun/memberaccount/MemberAssetSearchForm.jsx`
Expected: 0 errors (제거된 `excelDownloadMemberAccount` 미참조 확인).

- [ ] **Step 4: 브라우저 수동 검증** — C2 Step4와 동일 3시나리오를 자산내역 화면에서 반복.

- [ ] **Step 5: Commit**

```bash
git add ERP-Tesseris-react-admin/src/components/forms/jihun/memberaccount/MemberAssetSearchForm.jsx
git commit -m "fix: 내역 미선택 다운로드가 현재 필터를 반영하도록 + 스트리밍 전환"
```

---

## Phase D: 대량 검증 + 문서화

### Task 6 (선택, 포트폴리오 증거): 대량 시드 → zip 분기 + before/after 실측

**Files:**
- Create: `docs/superpowers/plans/seed-large-user-cm-log.sql` (임시)

- [ ] **Step 1: 로컬 DB에 대량 행 삽입 (100만 초과까지)**

```sql
-- user_cm_log를 배수로 증식(실제 컬럼/제약에 맞게 조정). 100만+ 목표.
INSERT INTO user_cm_log
    (user_cm_log_value, user_cm_log_reason, user_cm_log_create_time,
     user_index_event_trigger, user_index_event_party, user_cm_log_transaction_type_index)
SELECT user_cm_log_value, user_cm_log_reason, NOW(),
       user_index_event_trigger, user_index_event_party, user_cm_log_transaction_type_index
FROM user_cm_log LIMIT 100000;
-- 위를 반복 실행하여 100만 초과. (총건수 확인: SELECT COUNT(*) FROM user_cm_log;)
```

- [ ] **Step 2: zip 분기 검증**

```bash
curl -s "http://localhost:19091/api/common/exceldownload/memberaccount" \
  -H "Authorization: Bearer $TOKEN" -o /tmp/ma_all.zip
file /tmp/ma_all.zip                 # Zip archive
unzip -l /tmp/ma_all.zip             # member_account_1.csv, _2.csv... 각 ≤100만행
```
Expected: 총건수 > 100만이면 응답이 zip, part 파일들로 분할, 각 파일 헤더+데이터.

- [ ] **Step 3: before/after 실측 (방어용 숫자)**

```bash
# after(신버전) 응답시간 + 메모리 관찰
time curl -s "http://localhost:19091/api/common/exceldownload/memberaccount" \
  -H "Authorization: Bearer $TOKEN" -o /tmp/ma_all.zip
```
before(구버전)는 이미 git 히스토리에 있으므로, 필요 시 이전 커밋 체크아웃해 30000 캡/브라우저 크래시를 재현·기록. 서버 힙이 요청 내내 배치(5000행) 수준에서만 오르내리는지 관찰(작업관리자/`jstat`).

- [ ] **Step 4: 시드 원복(선택)** — 시연 후 삽입분 삭제 또는 DB 재시드.

---

### Task 7: 진행 기록 + 확장 경로 문서화

**Files:**
- Modify: `docs/hardening-change-history.md`
- Modify: 메모리 `member-asset-hardening.md`(있으면 섹션 추가)

- [ ] **Step 1: Decision Log 항목 추가**

기존 포맷(내 입력 / AI 출력 / 변경 / 검증 / 최종 판단 / 반영 상태 / 증거)으로 이번 세션(문제1) 기록. 반드시 포함:
- **버그 수정:** 미선택 전체 다운로드가 필터 무시하고 DB 전체 긁던 것 → 필터 관통.
- **설계 결정 근거:** CSV(≠xlsx), 고정행수 분할(≠년도), 동기 스트리밍(≠비동기), 키셋(export)·OFFSET(그리드) 병행 — 각 트레이드오프.
- **증거:** Task B4 필터 정합성 수치, Task 6 실측(했다면).

- [ ] **Step 2: "확장 경로(안 만든 것 + 이유)" 절 추가 — 면접 방어용**

문서 말미에 명시:
- **비동기 export job(사다리6):** 진짜 초대용량 운영 정석(job 상태머신 + S3 presigned + 폴링/알림). AWS S3 SDK 이미 존재해 확장 가능. 지금은 동기 스트리밍으로 견고성 확보 후 YAGNI로 보류.
- **년도별 zip:** 고정행수보다 열림 보장이 약해(분포 의존) 채택 안 함. 내역(시계열)엔 의미 있으나 현황(스냅샷)엔 불가 → 비대칭.
- **XLSX 서식 필요 시:** `CsvExportWriter` 자리에 POI SXSSF 구현 스왑(슬라이딩 윈도우, 시트당 104만 → 멀티시트). 인터페이스 유지.

- [ ] **Step 3: Commit**

```bash
git add docs/hardening-change-history.md
git commit -m "docs: 대용량 엑셀 스트리밍 진행기록 + 확장경로(비동기/년도분할/xlsx) 문서화"
```

---

## Self-Review 체크

- **버그(미선택=필터 무시)**: C2 Step2 / C3 Step2에서 formData→params 전달, B4에서 정합성 검증. ✅
- **OOM/상한**: A1 스트리밍 라이터(O(배치)), B1 키셋 순회, 3만 캡 제거. ✅
- **엑셀 열림(104만)**: A1 `writeZippedCsv` 고정행수 분할, B1/B2 총건수 기준 자동 zip. ✅
- **필터 중복 없음**: A2/A3 sibling 쿼리는 기존 WHERE 미러 + 키셋 1줄, 매퍼 재사용. ✅
- **SOLID/YAGNI**: `CsvExportWriter`(SRP/OCP/DIP, 도메인 무지), 프레임워크化 없음, 비동기/년도분할은 문서로만. ✅
- **죽은 코드**: B3에서 `ExcelDownloadRepository`/`Dto` 삭제(`ExcelDownloadConfig`는 무관하므로 유지). ✅
- **타입 일관성**: 커서 현황=Integer(userIndex)/내역=Long(userCmLogIndex), export 쿼리 SELECT가 `mapToDto`(18컬럼)와 정합, role 파라미터 순서(trigger→party) 유지. ✅
