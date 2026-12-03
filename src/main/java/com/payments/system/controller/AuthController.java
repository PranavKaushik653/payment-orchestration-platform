package com.payments.system.controller;

import com.payments.system.dto.LoginRequest;
import com.payments.system.dto.LoginResponse;
import com.payments.system.dto.MeResponse;
import com.payments.system.dto.SignupRequest;
import com.payments.system.exception.PaymentExceptions.TooManyRequestsException;
import com.payments.system.exception.PaymentExceptions.UnauthorizedException;
import com.payments.system.model.ConsoleUser;
import com.payments.system.model.Merchant;
import com.payments.system.repository.ConsoleUserRepository;
import com.payments.system.repository.MerchantRepository;
import com.payments.system.security.AuthFilter;
import com.payments.system.security.ConsoleSessionService;
import com.payments.system.security.RateLimiter;
import com.payments.system.service.AccountService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.bind.annotation.*;

import java.time.Duration;
import java.util.Locale;
import java.util.Optional;

@RestController
@RequestMapping("/api/v1/auth")
public class AuthController {

    private final ConsoleUserRepository users;
    private final MerchantRepository merchants;
    private final PasswordEncoder encoder;
    private final ConsoleSessionService sessions;
    private final RateLimiter limiter;
    private final AccountService accounts;
    /** Compared against when the username is unknown, so response time does not reveal which usernames exist. */
    private final String dummyHash;

    public AuthController(ConsoleUserRepository users, MerchantRepository merchants, PasswordEncoder encoder,
                          ConsoleSessionService sessions, RateLimiter limiter, AccountService accounts) {
        this.users = users;
        this.merchants = merchants;
        this.encoder = encoder;
        this.sessions = sessions;
        this.limiter = limiter;
        this.accounts = accounts;
        this.dummyHash = encoder.encode("not-a-real-password");
    }

    @PostMapping("/signup")
    public ResponseEntity<LoginResponse> signup(@Valid @RequestBody SignupRequest req) {
        ConsoleUser user = accounts.signup(req.username(), req.password(), req.businessName());
        return ResponseEntity.status(HttpStatus.CREATED).body(issue(user));
    }

    @PostMapping("/login")
    public LoginResponse login(@Valid @RequestBody LoginRequest req) {
        String username = req.username().toLowerCase(Locale.ROOT);
        if (!limiter.tryAcquire("login-user", username, 10, Duration.ofMinutes(15))) {
            throw new TooManyRequestsException("Too many login attempts for this account. Try again later.");
        }
        Optional<ConsoleUser> user = users.findByUsername(username);
        boolean ok = encoder.matches(req.password(), user.map(ConsoleUser::getPasswordHash).orElse(dummyHash));
        if (user.isEmpty() || !ok) {
            throw new UnauthorizedException("Invalid username or password.");
        }
        return issue(user.get());
    }

    @PostMapping("/logout")
    public ResponseEntity<Void> logout(HttpServletRequest request) {
        String header = request.getHeader("Authorization");
        String token = header != null && header.startsWith("Bearer ") ? header.substring(7).trim()
                : request.getHeader("X-API-Key");
        if (token != null && token.startsWith("op_")) sessions.revoke(token);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/me")
    public MeResponse me(@RequestAttribute(AuthFilter.ATTR_MERCHANT) Merchant merchant,
                         @RequestAttribute(value = AuthFilter.ATTR_USERNAME, required = false) String username) {
        return new MeResponse(username, merchant.getId(), merchant.getName());
    }

    private LoginResponse issue(ConsoleUser u) {
        String merchantName = merchants.findById(u.getMerchantId()).map(Merchant::getName).orElse("");
        ConsoleSessionService.IssuedToken t =
                sessions.create(new ConsoleSessionService.Session(u.getUsername(), u.getMerchantId()));
        return new LoginResponse(t.token(), t.expiresAt(), u.getUsername(), u.getMerchantId(), merchantName);
    }
}
