package com.stageflow.ticketing.feature.seat;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import org.springframework.stereotype.Repository;
import org.springframework.context.annotation.Profile;

@Repository
@Profile("memory")
public class InMemorySeatRepository implements SeatRepository {

    private final Map<Long, Seat> seats = IntStream.rangeClosed(1, 10)
            .mapToObj(number -> new Seat(
                    300L + number,
                    101L,
                    "A-%02d".formatted(number),
                    "VIP",
                    120_000L,
                    SeatStatus.AVAILABLE
            ))
            .collect(Collectors.toMap(
                    Seat::id,
                    Function.identity(),
                    (left, right) -> left,
                    LinkedHashMap::new
            ));

    @Override
    public synchronized List<Seat> findByScheduleId(long scheduleId) {
        return seats.values().stream().filter(seat -> seat.scheduleId() == scheduleId).toList();
    }

    @Override
    public synchronized Optional<Seat> findById(long seatId) {
        return Optional.ofNullable(seats.get(seatId));
    }

    @Override
    public synchronized Optional<Seat> findByIdForUpdate(long seatId) {
        return findById(seatId);
    }

    @Override
    public synchronized Optional<Seat> changeStatus(long seatId, SeatStatus expected, SeatStatus target) {
        Seat current = seats.get(seatId);
        if (current == null || current.status() != expected) {
            return Optional.empty();
        }
        Seat updated = current.withStatus(target);
        seats.put(seatId, updated);
        return Optional.of(updated);
    }
}
