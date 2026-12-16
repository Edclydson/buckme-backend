package com.buckme.auth;

import com.buckme.account.Account;
import com.buckme.account.AccountRepository;
import com.buckme.card.VirtualCard;
import com.buckme.card.VirtualCardRepository;
import com.buckme.common.BuckMeException;
import com.buckme.transaction.Transaction;
import com.buckme.transaction.TransactionDirection;
import com.buckme.transaction.TransactionRepository;
import com.buckme.transaction.TransactionType;
import com.buckme.user.User;
import com.buckme.user.UserRepository;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.security.SecureRandom;
import java.time.Instant;
import java.time.Year;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

@Service
public class AuthService {

    private static final BigDecimal WELCOME_CHECKING = new BigDecimal("2500.00");
    private static final BigDecimal WELCOME_POCKET = new BigDecimal("1500.00");
    private static final List<String> AVATAR_COLORS = List.of("#00F5A0", "#FF2E93", "#FF8A00", "#00D9F5", "#A855F7");
    private static final SecureRandom RANDOM = new SecureRandom();

    private final UserRepository userRepository;
    private final AccountRepository accountRepository;
    private final VirtualCardRepository cardRepository;
    private final TransactionRepository transactionRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;

    public AuthService(
            UserRepository userRepository,
            AccountRepository accountRepository,
            VirtualCardRepository cardRepository,
            TransactionRepository transactionRepository,
            PasswordEncoder passwordEncoder,
            JwtService jwtService
    ) {
        this.userRepository = userRepository;
        this.accountRepository = accountRepository;
        this.cardRepository = cardRepository;
        this.transactionRepository = transactionRepository;
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
    }

    @Transactional
    public AuthDtos.AuthResponse register(AuthDtos.RegisterRequest request) {
        String normalizedEmail = request.email().trim().toLowerCase(Locale.ROOT);
        String normalizedTag = sanitizeTag(request.buckTag());

        if (userRepository.existsByEmailIgnoreCase(normalizedEmail)) {
            throw new BuckMeException(HttpStatus.CONFLICT, "EMAIL_IN_USE", "That email is already registered on BuckMe.");
        }
        if (userRepository.existsByBuckTagIgnoreCase(normalizedTag)) {
            throw new BuckMeException(HttpStatus.CONFLICT, "BUCKTAG_TAKEN", "@" + normalizedTag + " is already taken. Try a fresher Leonida handle.");
        }

        Instant now = Instant.now();
        String color = AVATAR_COLORS.get(RANDOM.nextInt(AVATAR_COLORS.size()));
        User user = new User(
                UUID.randomUUID(),
                request.fullName().trim(),
                normalizedEmail,
                normalizedTag,
                passwordEncoder.encode(request.password()),
                color,
                now
        );
        user = userRepository.save(user);

        Account account = new Account(
                UUID.randomUUID(),
                user,
                generateAccountNumber(),
                WELCOME_CHECKING,
                BigDecimal.ZERO.setScale(2),
                WELCOME_POCKET,
                true,
                now
        );
        account = accountRepository.save(account);

        VirtualCard card = new VirtualCard(
                UUID.randomUUID(),
                account,
                user.getFullName().toUpperCase(Locale.ROOT),
                generateCardNumber(),
                String.format("%03d", RANDOM.nextInt(1000)),
                1 + RANDOM.nextInt(12),
                Year.now().getValue() + 5,
                new BigDecimal("5000.00"),
                false,
                now
        );
        cardRepository.save(card);

        Transaction bonus = new Transaction(
                UUID.randomUUID(),
                "welcome-" + user.getId(),
                account,
                null,
                "buckme.hq",
                "BuckMe Welcome Perk",
                TransactionType.WELCOME_BONUS,
                TransactionDirection.CREDIT,
                WELCOME_CHECKING,
                WELCOME_CHECKING,
                "Fleeca rejected you. We didn't. Welcome to BuckMe!",
                now
        );
        transactionRepository.save(bonus);

        return toAuthResponse(user);
    }

    @Transactional(readOnly = true)
    public AuthDtos.AuthResponse login(AuthDtos.LoginRequest request) {
        String id = request.identifier().trim();
        String cleanedTag = sanitizeTag(id);
        User user = userRepository.findByEmailIgnoreCase(id)
                .or(() -> userRepository.findByBuckTagIgnoreCase(cleanedTag))
                .orElseThrow(() -> new BadCredentialsException("Invalid credentials"));

        if (!passwordEncoder.matches(request.password(), user.getPasswordHash())) {
            throw new BadCredentialsException("Invalid credentials");
        }
        return toAuthResponse(user);
    }

    private AuthDtos.AuthResponse toAuthResponse(User user) {
        String token = jwtService.generateToken(user);
        return new AuthDtos.AuthResponse(
                token,
                new AuthDtos.UserProfileResponse(
                        user.getId(),
                        user.getFullName(),
                        user.getEmail(),
                        user.getBuckTag(),
                        user.getAvatarColor()
                )
        );
    }

    public static String sanitizeTag(String raw) {
        String s = raw == null ? "" : raw.trim().toLowerCase(Locale.ROOT);
        while (s.startsWith("@")) {
            s = s.substring(1);
        }
        return s;
    }

    public static String generateAccountNumber() {
        return "BM-" + (100000 + RANDOM.nextInt(900000)) + "-" + RANDOM.nextInt(10);
    }

    public static String generateCardNumber() {
        return String.format(
                "4690 %04d %04d %04d",
                RANDOM.nextInt(10000),
                RANDOM.nextInt(10000),
                RANDOM.nextInt(10000)
        );
    }
}
