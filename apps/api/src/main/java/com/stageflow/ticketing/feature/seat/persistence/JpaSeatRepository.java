package com.stageflow.ticketing.feature.seat.persistence;

import com.stageflow.ticketing.feature.seat.Seat;
import com.stageflow.ticketing.feature.seat.SeatRepository;
import com.stageflow.ticketing.feature.seat.SeatStatus;
import java.util.List;
import java.util.Optional;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

@Repository
@Profile("db")
public class JpaSeatRepository implements SeatRepository {

    private final SeatJpaRepository seatJpaRepository;

    public JpaSeatRepository(SeatJpaRepository seatJpaRepository) {
        this.seatJpaRepository = seatJpaRepository;
    }

    @Override
    @Transactional(readOnly = true)
    public List<Seat> findByScheduleId(long scheduleId) {
        return seatJpaRepository.findByScheduleIdOrderByIdAsc(scheduleId).stream()
                .map(this::toDomain)
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<Seat> findById(long seatId) {
        return seatJpaRepository.findById(seatId).map(this::toDomain);
    }

    @Override
    @Transactional
    public Optional<Seat> findByIdForUpdate(long seatId) {
        return seatJpaRepository.findByIdForUpdate(seatId).map(this::toDomain);
    }

    @Override
    @Transactional
    public Optional<Seat> changeStatus(long seatId, SeatStatus expected, SeatStatus target) {
        return seatJpaRepository.findById(seatId)
                .filter(entity -> entity.getStatus() == expected)
                .map(entity -> {
                    entity.changeStatus(target);
                    return toDomain(entity);
                });
    }

    private Seat toDomain(SeatJpaEntity entity) {
        return new Seat(
                entity.getId(),
                entity.getScheduleId(),
                entity.getSeatNumber(),
                entity.getGrade(),
                entity.getPrice(),
                entity.getStatus()
        );
    }
}
