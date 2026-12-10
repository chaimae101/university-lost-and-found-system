package edu.university.lostfound.auth;

import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/admin")
public class AdminBootstrapController {

    private final AdminBootstrapService bootstrap;

    public AdminBootstrapController(AdminBootstrapService bootstrap) {
        this.bootstrap = bootstrap;
    }

    @PostMapping("/bootstrap")
    public ResponseEntity<AuthUserResponse> bootstrap(
            @RequestHeader(name = "X-Admin-Bootstrap-Secret", required = false) String secret,
            @Valid @RequestBody AdminBootstrapRequest request) {
        return ResponseEntity.status(201)
                .body(bootstrap.provisionFirstAdministrator(request, secret));
    }
}
