package com.stageflow.ticketing.service;

import com.stageflow.ticketing.domain.Schedule;
import com.stageflow.ticketing.dto.SeatResponse;
import com.stageflow.ticketing.exception.ErrorCode;
import com.stageflow.ticketing.exception.StageFlowException;
import com.stageflow.ticketing.repository.ScheduleRepository;
import com.stageflow.ticketing.repository.SeatRepository;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class SeatService {

    private final ScheduleRepository scheduleRepository;
    private final SeatRepository seatRepository;

    @Cacheable(cacheNames = "scheduleSeats", key = "#scheduleId")
    public List<SeatResponse> getSeatsByScheduleId(Long scheduleId) {
        Schedule schedule = scheduleRepository.findById(scheduleId)
                .orElseThrow(() -> new StageFlowException(ErrorCode.SCHEDULE_NOT_FOUND));

        return seatRepository.findByScheduleIdOrderBySeatNumberAsc(schedule.getId()).stream()
                .map(seat -> new SeatResponse(
                        seat.getId(),
                        schedule.getId(),
                        seat.getSeatNumber(),
                        seat.getPrice(),
                        seat.getStatus().name()
                ))
                .toList();
    }
}
