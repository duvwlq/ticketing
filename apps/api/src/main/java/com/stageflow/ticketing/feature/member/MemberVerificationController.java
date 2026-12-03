package com.stageflow.ticketing.feature.member;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/members/verifications")
public class MemberVerificationController {

    private final MemberVerificationService verification;

    public MemberVerificationController(MemberVerificationService verification) {
        this.verification = verification;
    }

    @PostMapping("/consume")
    public MemberResponse consume(@Valid @RequestBody ConsumeTokenRequest request) {
        return MemberResponse.from(verification.consume(request.token()));
    }

    public record ConsumeTokenRequest(
            @NotBlank @Size(min = 43, max = 43) String token
    ) {
    }
}
