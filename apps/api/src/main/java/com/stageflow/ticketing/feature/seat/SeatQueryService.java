package com.stageflow.ticketing.feature.seat;

import com.stageflow.ticketing.common.error.ApiException;
import com.stageflow.ticketing.common.error.ErrorCode;
import com.stageflow.ticketing.feature.event.EventRepository;
import java.util.List;
import org.springframework.stereotype.Service;

@Service
public class SeatQueryService {

    private final EventRepository eventRepository;
    private final SeatRepository seatRepository;

    public SeatQueryService(EventRepository eventRepository, SeatRepository seatRepository) {
        this.eventRepository = eventRepository;
        this.seatRepository = seatRepository;
    }

    public List<Seat> findByScheduleId(long scheduleId) {
        if (!eventRepository.existsScheduleById(scheduleId)) {
            throw new ApiException(ErrorCode.SCHEDULE_NOT_FOUND);
        }
        return seatRepository.findByScheduleId(scheduleId);
    }
}
