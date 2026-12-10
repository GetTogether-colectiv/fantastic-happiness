package com.gettogether.recap.internal;

import com.gettogether.users.CurrentUserProvider;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
class WrappedController {

    private final WrappedService wrappedService;
    private final CurrentUserProvider currentUserProvider;

    WrappedController(WrappedService wrappedService, CurrentUserProvider currentUserProvider) {
        this.wrappedService = wrappedService;
        this.currentUserProvider = currentUserProvider;
    }

    @PostMapping("/me/wrapped")
    WrappedStatus startMyWrapped(@RequestParam(defaultValue = "false") boolean fresh) {
        return wrappedService.startFor(currentUserProvider.currentUserId(), fresh);
    }

    @GetMapping("/me/wrapped")
    WrappedStatus getMyWrapped() {
        return wrappedService.statusFor(currentUserProvider.currentUserId());
    }
}
