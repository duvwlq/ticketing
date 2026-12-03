package com.stageflow.ticketing.feature.member;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;
import org.springframework.http.HttpStatus;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@Validated
@RequestMapping("/api/admin/members")
public class AdminMemberController {

    private final MemberProvisioningService provisioning;
    private final MemberAccountService accounts;

    public AdminMemberController(MemberProvisioningService provisioning, MemberAccountService accounts) {
        this.provisioning = provisioning;
        this.accounts = accounts;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public MemberResponse provision(@Valid @RequestBody ProvisionMemberRequest request) {
        return MemberResponse.from(provisioning.provision(
                request.subject(), request.name(), request.email()
        ));
    }

    @PostMapping("/{memberId}/suspend")
    public MemberResponse suspend(
            @PathVariable @Positive long memberId,
            @Valid @RequestBody TransitionRequest request
    ) {
        return MemberResponse.from(accounts.suspend(memberId, request.version(), request.reason()));
    }

    @PostMapping("/{memberId}/reactivate")
    public MemberResponse reactivate(
            @PathVariable @Positive long memberId,
            @Valid @RequestBody TransitionRequest request
    ) {
        return MemberResponse.from(accounts.reactivate(memberId, request.version(), request.reason()));
    }

    public record ProvisionMemberRequest(
            @NotBlank @Size(max = 200) String subject,
            @NotBlank @Size(max = 100) String name,
            @NotBlank @Size(min = 3, max = 320) @Email String email
    ) {
        public ProvisionMemberRequest {
            subject = subject == null ? null : subject.trim();
            name = name == null ? null : name.trim();
            email = email == null ? null : email.trim();
        }
    }

    public record TransitionRequest(
            @PositiveOrZero long version,
            @NotBlank @Size(max = 500) String reason
    ) {
        public TransitionRequest {
            reason = reason == null ? null : reason.trim();
        }
    }
}
