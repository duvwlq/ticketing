package com.stageflow.ticketing.feature.reservation;

import com.stageflow.ticketing.common.error.ApiException;
import com.stageflow.ticketing.common.error.ErrorCode;
import com.stageflow.ticketing.feature.member.MemberEligibilityPolicy;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

@Service
public class ReservationQueryService {

    private final ReservationDetailRepository reservationDetailRepository;
    private final MemberEligibilityPolicy eligibility;

    @Autowired
    public ReservationQueryService(
            ReservationDetailRepository reservationDetailRepository,
            MemberEligibilityPolicy eligibility
    ) {
        this.reservationDetailRepository = reservationDetailRepository;
        this.eligibility = eligibility;
    }

    public ReservationQueryService(ReservationDetailRepository reservationDetailRepository) {
        this.reservationDetailRepository = reservationDetailRepository;
        this.eligibility = MemberEligibilityPolicy.unrestricted();
    }

    public ReservationDetail findById(long reservationId, long actorUserId) {
        eligibility.requireReadable(actorUserId);
        ReservationDetail detail = reservationDetailRepository.findById(reservationId)
                .orElseThrow(() -> new ApiException(ErrorCode.RESERVATION_NOT_FOUND));
        if (detail.reservation().userId() != actorUserId) {
            throw new ApiException(ErrorCode.RESERVATION_NOT_FOUND);
        }
        return detail;
    }
}
