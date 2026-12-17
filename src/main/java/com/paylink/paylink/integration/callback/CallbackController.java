package com.paylink.paylink.integration.callback;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

/**
 * TopUpNet calls this when a top-up is finished (hard case 6).
 * A repeated callback is answered 200 so the biller stops resending it.
 */
@RestController
@RequestMapping("/api/v1/callbacks")
public class CallbackController {

    private final CallbackReceiver receiver;

    public CallbackController(CallbackReceiver receiver) {
        this.receiver = receiver;
    }

    @PostMapping("/topupnet")
    public void receive(@RequestBody CallbackRequest request) {
        if (receiver.handle(request) == CallbackResult.REJECTED) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "invalid signature");
        }
    }
}
