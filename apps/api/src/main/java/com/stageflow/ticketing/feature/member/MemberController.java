package com.stageflow.ticketing.feature.member;

import com.stageflow.ticketing.common.security.TicketingPrincipal;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/members")
public class MemberController {

    private final MemberAccountService accounts;
    private final MemberVerificationService verification;
    private final MemberReauthenticationPolicy reauthentication;

    public MemberController(
            MemberAccountService accounts,
            MemberVerificationService verification,
            MemberReauthenticationPolicy reauthentication
    ) {
        this.accounts = accounts;
        this.verification = verification;
        this.reauthentication = reauthentication;
    }

    @GetMapping("/me")
    public MemberResponse profile(@AuthenticationPrincipal TicketingPrincipal principal) {
        return MemberResponse.from(accounts.profile(principal.userId()));
    }

    @PatchMapping("/me/profile")
    public MemberResponse updateName(
            @AuthenticationPrincipal TicketingPrincipal principal,
            @Valid @RequestBody UpdateNameRequest request
    ) {
        return MemberResponse.from(accounts.updateName(
                principal.userId(), request.version(), request.name()
        ));
    }

    @PostMapping("/me/email-change")
    public MemberResponse changeEmail(
            @AuthenticationPrincipal TicketingPrincipal principal,
            @Valid @RequestBody ChangeEmailRequest request
    ) {
        reauthentication.requireFresh(principal);
        return MemberResponse.from(accounts.changeEmail(
                principal.userId(), request.version(), request.email()
        ));
    }

    @PostMapping("/me/verification/resend")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void resend(@AuthenticationPrincipal TicketingPrincipal principal) {
        verification.resend(principal.userId());
    }

    @DeleteMapping("/me")
    public MemberResponse withdraw(
            @AuthenticationPrincipal TicketingPrincipal principal,
            @Valid @RequestBody VersionRequest request
    ) {
        reauthentication.requireFresh(principal);
        return MemberResponse.from(accounts.withdraw(principal.userId(), request.version()));
    }

    public record UpdateNameRequest(
            @PositiveOrZero long version,
            @NotBlank @Size(max = 100) String name
    ) {
        public UpdateNameRequest {
            name = name == null ? null : name.trim();
        }
    }

    public record ChangeEmailRequest(
            @PositiveOrZero long version,
            @NotBlank @Size(min = 3, max = 320) @Email String email
    ) {
        public ChangeEmailRequest {
            email = email == null ? null : email.trim();
        }
    }

    public record VersionRequest(@PositiveOrZero long version) {
    }
}
