package com.jakdang.labs.api.jihun.memberaccount.service;

import org.junit.jupiter.api.Test;

import java.lang.reflect.Method;
import java.time.LocalDateTime;

import static org.junit.jupiter.api.Assertions.*;

/**
 * parseStartDateTime/parseEndDateTime (내부적으로 parseDateTime(String, boolean))의
 * "yyyy-MM-dd HH:mm:ss"와 date-only "yyyy-MM-dd" 파싱 검증.
 * 생성자 의존성(Repository)은 이 로직에서 쓰이지 않으므로 전부 null로 인스턴스화하고
 * private 메서드는 reflection으로 호출한다. (참고: ExcelDownloadServiceTest 패턴)
 */
class UserCmLogServiceTest {

    private final UserCmLogService service = new UserCmLogService(null, null, null, null, null, null);

    private LocalDateTime invokeStart(String dateString) throws Exception {
        Method m = UserCmLogService.class.getDeclaredMethod("parseStartDateTime", String.class);
        m.setAccessible(true);
        return (LocalDateTime) m.invoke(service, dateString);
    }

    private LocalDateTime invokeEnd(String dateString) throws Exception {
        Method m = UserCmLogService.class.getDeclaredMethod("parseEndDateTime", String.class);
        m.setAccessible(true);
        return (LocalDateTime) m.invoke(service, dateString);
    }

    @Test
    void fullDateTime_parsesExactly_forBothStartAndEnd() throws Exception {
        assertEquals(LocalDateTime.of(2026, 7, 1, 12, 30, 0), invokeStart("2026-07-01 12:30:00"));
        assertEquals(LocalDateTime.of(2026, 7, 1, 12, 30, 0), invokeEnd("2026-07-01 12:30:00"));
    }

    @Test
    void dateOnly_start_yieldsStartOfDay() throws Exception {
        assertEquals(LocalDateTime.of(2026, 7, 1, 0, 0, 0), invokeStart("2026-07-01"));
    }

    @Test
    void dateOnly_end_yieldsEndOfDay() throws Exception {
        // 독립 오라클: 구현의 LocalTime.MAX 표현을 재사용하지 않고 마지막 나노초를 명시.
        assertEquals(LocalDateTime.of(2026, 7, 1, 23, 59, 59, 999_999_999), invokeEnd("2026-07-01"));
    }

    @Test
    void nullOrBlank_returnsNull() throws Exception {
        assertNull(invokeStart(null));
        assertNull(invokeStart(""));
        assertNull(invokeStart("   "));
        assertNull(invokeEnd(null));
        assertNull(invokeEnd(""));
    }

    @Test
    void garbage_returnsNull() throws Exception {
        assertNull(invokeStart("not-a-date"));
        assertNull(invokeEnd("2026/07/01"));
    }
}
