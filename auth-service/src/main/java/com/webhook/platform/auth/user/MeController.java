package com.webhook.platform.auth.user;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.webhook.platform.auth.user.dto.MeResponse;

@RestController
@RequestMapping("/api/v1")
public class MeController {

    private final UserQueryService userQueryService;

    public MeController(UserQueryService userQueryService) {
        this.userQueryService = userQueryService;
    }

    @GetMapping("/me")
    public MeResponse me() {
        return userQueryService.me();
    }
}
