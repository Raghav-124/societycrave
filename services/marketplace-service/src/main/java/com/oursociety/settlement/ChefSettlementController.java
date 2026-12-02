package com.oursociety.settlement;
import com.oursociety.security.CurrentUserService;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
@RestController @RequestMapping("/api/chefs/me/earnings")
public class ChefSettlementController {
    private final ChefSettlementService settlements; private final CurrentUserService currentUser;
    public ChefSettlementController(ChefSettlementService s,CurrentUserService u){settlements=s;currentUser=u;}
    @GetMapping ChefSettlementService.Earnings get(Authentication auth){return settlements.earnings(currentUser.requireUserId(auth));}
}
