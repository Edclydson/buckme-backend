package com.buckme.card;

import com.buckme.auth.BuckMePrincipal;
import jakarta.validation.Valid;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/card")
public class CardController {

    private final CardService cardService;

    public CardController(CardService cardService) {
        this.cardService = cardService;
    }

    @GetMapping
    public CardDtos.VirtualCardResponse getMyCard(@AuthenticationPrincipal BuckMePrincipal principal) {
        return cardService.getMyCard(principal.userId());
    }

    @PatchMapping("/freeze")
    public CardDtos.VirtualCardResponse setFrozen(
            @AuthenticationPrincipal BuckMePrincipal principal,
            @RequestBody CardDtos.UpdateCardFreezeRequest request
    ) {
        return cardService.setFrozen(principal.userId(), request.frozen());
    }

    @PatchMapping("/limit")
    public CardDtos.VirtualCardResponse updateLimit(
            @AuthenticationPrincipal BuckMePrincipal principal,
            @Valid @RequestBody CardDtos.UpdateCardLimitRequest request
    ) {
        return cardService.updateLimit(principal.userId(), request.spendingLimit());
    }

    @PostMapping("/rotate-cvv")
    public CardDtos.VirtualCardResponse rotateCvv(@AuthenticationPrincipal BuckMePrincipal principal) {
        return cardService.rotateCvv(principal.userId());
    }
}
