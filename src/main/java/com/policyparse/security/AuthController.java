package com.policyparse.security;

import com.policyparse.domain.User;
import com.policyparse.repo.UserRepository;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.springframework.http.ResponseEntity;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping("/api/auth")
public class AuthController {

    private final UserRepository users;
    private final PasswordEncoder encoder;
    private final JwtService jwt;

    public AuthController(UserRepository users, PasswordEncoder encoder, JwtService jwt) {
        this.users = users;
        this.encoder = encoder;
        this.jwt = jwt;
    }

    public record AuthRequest(@Email @NotBlank String email, @NotBlank @Size(min = 8) String password) {}

    @PostMapping("/register")
    public ResponseEntity<?> register(@Valid @RequestBody AuthRequest req) {
        if (users.existsByEmail(req.email())) {
            return ResponseEntity.badRequest().body(Map.of("error", "email already registered"));
        }
        User u = User.builder()
                .email(req.email())
                .passwordHash(encoder.encode(req.password()))
                .role("USER")
                .build();
        users.save(u);
        return ResponseEntity.ok(Map.of("token", jwt.issue(u.getId(), u.getEmail(), u.getRole())));
    }

    @PostMapping("/login")
    public ResponseEntity<?> login(@Valid @RequestBody AuthRequest req) {
        User u = users.findByEmail(req.email()).orElse(null);
        if (u == null || !encoder.matches(req.password(), u.getPasswordHash())) {
            return ResponseEntity.status(401).body(Map.of("error", "invalid credentials"));
        }
        return ResponseEntity.ok(Map.of("token", jwt.issue(u.getId(), u.getEmail(), u.getRole())));
    }
}
