package com.stageflow.ticketing.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.stageflow.ticketing.domain.Event;
import com.stageflow.ticketing.domain.Schedule;
import com.stageflow.ticketing.domain.Seat;
import com.stageflow.ticketing.domain.SeatStatus;
import com.stageflow.ticketing.dto.SeatResponse;
import com.stageflow.ticketing.repository.ScheduleRepository;
import com.stageflow.ticketing.repository.SeatRepository;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mockito;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.cache.CacheManager;
import org.springframework.cache.annotation.EnableCaching;
import org.springframework.cache.concurrent.ConcurrentMapCacheManager;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.context.junit.jupiter.SpringExtension;
import org.springframework.test.util.ReflectionTestUtils;

@ExtendWith(SpringExtension.class)
@ContextConfiguration(classes = SeatServiceCacheTest.TestConfig.class)
class SeatServiceCacheTest {

    @Autowired
    private SeatService seatService;

    @Autowired
    private ScheduleRepository scheduleRepository;

    @Autowired
    private SeatRepository seatRepository;

    @Autowired
    private CacheManager cacheManager;

    private Schedule schedule;

    @BeforeEach
    void setUp() {
        Event event = new Event("StageFlow Concert", "Blue Square Hall", "Seat cache test event");
        ReflectionTestUtils.setField(event, "id", 10L);

        schedule = new Schedule(event, LocalDateTime.of(2026, 4, 10, 19, 0));
        ReflectionTestUtils.setField(schedule, "id", 20L);

        Seat seat = new Seat(schedule, "A-01", BigDecimal.valueOf(120000), SeatStatus.AVAILABLE);
        ReflectionTestUtils.setField(seat, "id", 30L);

        when(scheduleRepository.findById(20L)).thenReturn(Optional.of(schedule));
        when(seatRepository.findByScheduleIdOrderBySeatNumberAsc(20L)).thenReturn(List.of(seat));
        cacheManager.getCache("scheduleSeats").clear();
    }

    @Test
    void repeatedSeatQueriesUseCacheForSameScheduleId() {
        // The first call loads from repository, the second call should reuse cached data.
        List<SeatResponse> firstResponse = seatService.getSeatsByScheduleId(20L);
        List<SeatResponse> secondResponse = seatService.getSeatsByScheduleId(20L);

        assertThat(firstResponse).hasSize(1);
        assertThat(secondResponse).hasSize(1);
        assertThat(firstResponse.get(0).seatId()).isEqualTo(30L);
        assertThat(secondResponse.get(0).seatId()).isEqualTo(30L);

        verify(scheduleRepository, times(1)).findById(20L);
        verify(seatRepository, times(1)).findByScheduleIdOrderBySeatNumberAsc(20L);
        assertThat(cacheManager.getCache("scheduleSeats").get(20L)).isNotNull();
    }

    @Configuration
    @EnableCaching
    static class TestConfig {

        @Bean
        CacheManager cacheManager() {
            return new ConcurrentMapCacheManager("scheduleSeats");
        }

        @Bean
        ScheduleRepository scheduleRepository() {
            return Mockito.mock(ScheduleRepository.class);
        }

        @Bean
        SeatRepository seatRepository() {
            return Mockito.mock(SeatRepository.class);
        }

        @Bean
        SeatService seatService(ScheduleRepository scheduleRepository, SeatRepository seatRepository) {
            return new SeatService(scheduleRepository, seatRepository);
        }
    }
}
