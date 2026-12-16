package com.buckme.account;

import com.buckme.auth.BuckMePrincipal;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/account")
public class AccountController {

    private final AccountService accountService;

    public AccountController(AccountService accountService) {
        this.accountService = accountService;
    }

    @GetMapping("/me")
    public AccountDtos.AccountSummaryResponse getMyAccount(@AuthenticationPrincipal BuckMePrincipal principal) {
        return accountService.getMyAccount(principal.userId());
    }

    @GetMapping("/lookup")
    public AccountDtos.RecipientLookupResponse lookup(@RequestParam("q") String identifier) {
        return accountService.lookupRecipient(identifier);
    }

    @PatchMapping("/savings-lock")
    public AccountDtos.AccountSummaryResponse updateSavingsLock(
            @AuthenticationPrincipal BuckMePrincipal principal,
            @RequestBody AccountDtos.UpdateSavingsLockRequest request
    ) {
        return accountService.updateSavingsLock(principal.userId(), request.locked());
    }
}
