package com.ecommerce.user.service;

import com.ecommerce.user.model.User;
import com.ecommerce.user.model.VerificationCode;
import com.ecommerce.user.model.dto.LoginRequest;
import com.ecommerce.user.model.dto.RegisterRequest;
import com.ecommerce.user.model.dto.AuthResponse;
import com.ecommerce.user.repository.UserRepository;
import com.ecommerce.user.repository.VerificationCodeRepository;
import com.ecommerce.user.util.JwtTokenUtil;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.Optional;

@Slf4j
@Service
@RequiredArgsConstructor
public class AuthService {

    // Custom business exception class
    public static class BusinessException extends RuntimeException {
        public BusinessException(String message) {
            super(message);
        }
    }

    // Alipay user information class
    public static class AlipayUserInfo {
        private String alipayUserId;
        private String name;
        private String phone;
        private String avatarUrl;

        public AlipayUserInfo(String alipayUserId, String name, String phone, String avatarUrl) {
            this.alipayUserId = alipayUserId;
            this.name = name;
            this.phone = phone;
            this.avatarUrl = avatarUrl;
        }

        // Getters
        public String getAlipayUserId() {
            return alipayUserId;
        }

        public String getName() {
            return name;
        }

        public String getPhone() {
            return phone;
        }

        public String getAvatarUrl() {
            return avatarUrl;
        }
    }

    // Alipay configuration - please replace with your actual configuration
    private static final String ALIPAY_GATEWAY = "https://openapi.alipay.com/gateway.do";
    private static final String APP_ID = "2021006103655907"; // Your APP_ID
    private static final String PRIVATE_KEY = "MIIEvgIBADANBgkqhkiG9w0BAQEFAASCBKgwggSkAgEAAoIBAQDIj6uW9cZSMOb3uhxYTf0pf/J0IfFSUW6a2y+nQL8ZmuFHRIHJasVVH+/27ulzYlxlMp5+9SfmAWeeDkSb1ctgoslFJI32sKKs5Qw7uH6LMhoJHR6shIk40FKBLn1VvgeFggo+p6ODN1vm82JMNZYYUXTuHplPzRiCAPmYgJWoIWyDDPtC55rCo3PSUVtNHkjR9kzG+pODixlAdQ3pnfAaUVbs6zNgLotKDHDm0m6TjnWvvToxtA08r1YOtq6WAsXEr+bBQMFvhqMsDLEvF9g0iQwk3IQmma52DiJIqLQo9n7JZQeq1HYJqo8MG6D5GEeUSOVDWcINzoDylew8rDIrAgMBAAECggEAZpFzA2T145q2xAId9NsNmWehqtqg+6RBmFh36mUmVgXrJ/NVHJjKClqm8fYE1cl7zxUwEWV23h3hy+coFzojJGyb2gxzvbFfwGPy+afEr5MT1Y1a3od5VeDUENShrHPejNyQOLKq4LQy/82Ae9D7zbv6vLxRU4pj+jhdbSx1XOGydhZZikxWYxZAOQT+c4qyoy8l5TUw6CDZZ4a6K0Q58a30PXBhzDUHwVRRQ4K9oBPVU1CNZSdATlx/xGxaPbTNay3dJDyfCUcJWpsJ3zuyQ1VLEtAqjsXTDTcE8mGFhxR7Yy7jnHBltvlWlprCOiHvhZX+J2h1XKsWCDNiF+JPAQKBgQD2Vr6yyIedQt/B8ZeQRBUfpcoOL0Z+etLT9abQmMfsfY3bczZbUSGJrOSwPDcN9Swix/onJcPFRpAA9JV392TVmTvCB1QKMnaCG1GxIq/yCQeq/h4r/yiVH/0YT4pH0zCNdggapBKxjtTOqLZZPlikm8DhyWw7+RJklfqDoXjXIQKBgQDQbVDCvpWio99pSl4EaK/mbm1/He2JEAn8sklDA4zcrH+7jH3TGtKPPNKNXrbdtb7jLlrLBW0L8aAA7DVTwEM7+Ics3iWEwE0PusCmFZcXZcXEsNjSrZCN3vzEHobiFH9gwOBnHp5PYGoKsUtdgbSn1RQpA8LV/3d/6FArsKU7ywKBgApRXdFtNsjueSLNdLS1NVFLB2iKsGAx0szP+Dm6fH06UQvFCpzOjCIRHM8I5qFuCHg4ehDTsxx7NSLlG7GXqiCMN4WL+wgmTvJqJITP2CDCIhEWbbsYB+IfIeG3yynw/ZKfQ/2hq6rGOcGiLWkVhG74mx6Z6i+k4hFWetSymbYhAoGBAI1rDpgEXl0rGWREfEQ7j9Ym6Q6ODOSpyEz33zOkDgiQ1l43tgvtsB5WI3qeYC9QqMNWaW5FMTcga/MUUh6QXk4rk/RCimxnWiIpEZvfHFRYznZlk8hm0aUhPpoHKHfvdnn8hIYTRVEQVwMIRt2cKyqRLguiLKmsm7ViuDrcsVA/AoGBAOCRccO4LYdKpqOP4DuAMxXjxn9q3hXCSjsWqXyABhLJM63r6x7z8xgzRZ+RvxOShbZIZDwug0g6d3plGGR5uPIk7fTlqXtTyqRlmzmDwGVXvaztU4mszMpRQ8pT0a2Z7VLW+yJLK/36nSJFtLgzZbdmr3xm1JzRoqdKwV21Vwsv";
    private static final String ALIPAY_PUBLIC_KEY = "MIIBIjANBgkqhkiG9w0BAQEFAAOCAQ8AMIIBCgKCAQEAjZZrsTprAIrdZySGkFUOoWLvTWutG3PntcvssBZ1u5rm4l16maevIvicDR6u9fPyFDJjrpLVijcw8rZR10ET3xltP4vkz0EMQfM/trLu7wb1/pTI1t8pC6Lf10+JZ9sxx5qGtYk7QX9BGQHf1ACd17OQ+2xKPjqxKQxy6svoT4gyBEAI5Ist0MqgjvQwP/FDkUv9I+5UWBx9a05reMd5Gdul2ToS8fqo/zeoxQJ1p/3pPY4Ve1xsj3Gv2iNLYLNa7QjLhgi0zxjNloWUUqO0Yd9dJzYJeCict+BKHf5HuIdOn90mt6HXbIZYG0ALaAg+kZcDOlLLSQ1RGJ6/kqlaowIDAQAB";
    private static final String CHARSET = "UTF-8";
    private static final String SIGN_TYPE = "RSA2";
    private static final String FORMAT = "json";

    private final UserRepository userRepository;
    private final VerificationCodeRepository verificationCodeRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtTokenUtil jwtTokenUtil;
    private final RedisService redisService;

    @Transactional
    public AuthResponse login(LoginRequest request) {
        log.info("User login request: countryCode={}, phone={}, loginType={}",
                request.getCountryCode(), request.getPhone(), request.getLoginType());

        // Data sanitization and validation
        request.sanitize();
        if (!request.isValid()) {
            throw new BusinessException("Incomplete login request parameters");
        }

        // Validate based on login type
        if (request.isVerificationLogin()) {
            // Verification code login
            return handleVerificationLogin(request);
        } else if (request.isPasswordLogin()) {
            // Password login
            return handlePasswordLogin(request);
        } else if (request.isThirdPartyLogin()) {
            // Third-party login
            return handleThirdPartyLogin(request);
        } else {
            throw new BusinessException("Unsupported login type");
        }
    }

    @Transactional
    public AuthResponse handleVerificationLogin(LoginRequest request) {
        log.info("Processing verification code login: countryCode={}, phone={}", request.getCountryCode(),
                request.getPhone());

        try {
            // 1. First validate verification code
            validateVerificationCodeForLogin(request.getCountryCode(), request.getPhone(),
                    request.getVerificationCode());

            // 2. Find user, create automatically if not exists
            User user = userRepository.findByCountryCodeAndPhone(request.getCountryCode(), request.getPhone())
                    .orElseGet(() -> {
                        log.info("User does not exist, creating user automatically: countryCode={}, phone={}",
                                request.getCountryCode(), request.getPhone());
                        String defaultName = generateDefaultName(request.getPhone());
                        String tempPassword = passwordEncoder.encode("temp_" + System.currentTimeMillis());
                        User newUser = User.createPhoneUser(request.getCountryCode(), request.getPhone(), tempPassword,
                                defaultName);
                        User savedUser = userRepository.save(newUser);
                        log.info("User created successfully: ID={}, fullPhone={}", savedUser.getId(),
                                savedUser.getFullPhone());
                        return savedUser;
                    });

            // 3. Check user status
            if (!user.isActive()) {
                log.warn("Login failed: user {} status is {}", user.getFullPhone(), user.getStatus());
                throw new BusinessException("User account is unavailable");
            }

            // 4. Update login information
            user.updateLoginInfo(getClientIp());
            userRepository.save(user);

            // 5. Generate token - using JwtTokenUtil
            String token = jwtTokenUtil.generateToken(user);

            log.info("Verification code login successful: ID={}, fullPhone={}", user.getId(), user.getFullPhone());

            return buildAuthResponse(token, user);

        } catch (BusinessException e) {
            throw e;
        } catch (Exception e) {
            log.error("Unknown error occurred during verification code login", e);
            throw new BusinessException("Login failed, please try again");
        }
    }

    @Transactional
    public AuthResponse handlePasswordLogin(LoginRequest request) {
        log.info("Processing password login: countryCode={}, phone={}", request.getCountryCode(), request.getPhone());

        try {
            // Find user
            User user = userRepository.findByCountryCodeAndPhone(request.getCountryCode(), request.getPhone())
                    .orElseThrow(() -> {
                        log.warn("Login failed: phone {} does not exist", request.getFullPhone());
                        return new BusinessException("User does not exist");
                    });

            // Check user status
            if (!user.isActive()) {
                log.warn("Login failed: user {} status is {}", user.getFullPhone(), user.getStatus());
                throw new BusinessException("User account is unavailable");
            }

            // Validate password
            if (user.getPassword() == null || user.getPassword().isEmpty()) {
                log.warn("Password login failed: user {} has not set password", user.getFullPhone());
                throw new BusinessException("Please set password first or use verification code login");
            }
            if (!passwordEncoder.matches(request.getPassword(), user.getPassword())) {
                log.warn("Password login failed: fullPhone={}", request.getFullPhone());
                throw new BusinessException("Incorrect password");
            }

            // Update login information
            user.updateLoginInfo(getClientIp());
            userRepository.save(user);

            // Generate token - using JwtTokenUtil
            String token = jwtTokenUtil.generateToken(user);

            log.info("Password login successful: ID={}, fullPhone={}", user.getId(), user.getFullPhone());

            return buildAuthResponse(token, user);

        } catch (BusinessException e) {
            throw e;
        } catch (Exception e) {
            log.error("Unknown error occurred during password login", e);
            throw new BusinessException("Login failed, please try again");
        }
    }

    @Transactional
    public AuthResponse handleThirdPartyLogin(LoginRequest request) {
        log.info("Processing third-party login: type={}, thirdPartyUserId={}", request.getLoginType(),
                request.getThirdPartyUserId());

        if ("alipay".equalsIgnoreCase(request.getLoginType())) {
            return handleAlipayLogin(request);
        } else if ("taobao".equalsIgnoreCase(request.getLoginType())) {
            return handleTaobaoLogin(request);
        } else {
            throw new BusinessException("Unsupported third-party login type");
        }
    }

    @Transactional
    public AuthResponse handleAlipayLogin(LoginRequest request) {
        log.info("Alipay login request: authCode={}", request.getAuthCode());

        try {
            // Call Alipay API to get user information
            AlipayUserInfo userInfo = getAlipayUserInfo(request.getAuthCode());

            if (userInfo == null || userInfo.getAlipayUserId() == null) {
                throw new BusinessException("Failed to get Alipay user information");
            }

            log.info("Retrieved Alipay user information: userId={}, name={}, phone={}",
                    userInfo.getAlipayUserId(), userInfo.getName(), userInfo.getPhone());

            // Find or create user
            User user = userRepository.findByAlipayUserId(userInfo.getAlipayUserId())
                    .orElseGet(() -> {
                        // Create new user, set default password
                        String tempPassword = passwordEncoder.encode("temp_" + System.currentTimeMillis());

                        // Use real phone number from Alipay
                        String phone = userInfo.getPhone();
                        if (phone != null && phone.startsWith("+86")) {
                            phone = phone.substring(3); // Remove +86 prefix
                        }

                        // If Alipay didn't return phone number, use virtual phone number to avoid
                        // constraint conflicts
                        if (phone == null || phone.trim().isEmpty()) {
                            phone = "alipay_" + System.currentTimeMillis();
                            log.warn("Alipay did not return phone number, using virtual phone: {}", phone);
                        }

                        log.info("Creating new Alipay user: alipayUserId={}, phone={}",
                                userInfo.getAlipayUserId(), phone);

                        User newUser = User.createAlipayUser(
                                userInfo.getAlipayUserId(),
                                userInfo.getName() != null ? userInfo.getName() : "Alipay User",
                                userInfo.getAvatarUrl() != null ? userInfo.getAvatarUrl() : "",
                                "+86",
                                phone);
                        return userRepository.save(newUser);
                    });

            // Update login information
            user.updateLoginInfo(getClientIp());
            userRepository.save(user);

            // Generate token - using JwtTokenUtil
            String token = jwtTokenUtil.generateToken(user);

            log.info("Alipay login successful: ID={}, alipayUserId={}, phone={}",
                    user.getId(), user.getAlipayUserId(), user.getPhone());

            return buildAuthResponse(token, user);

        } catch (BusinessException e) {
            throw e;
        } catch (Exception e) {
            log.error("Alipay login exception: {}", e.getMessage(), e);
            throw new BusinessException("Alipay login failed: " + e.getMessage());
        }
    }

    @Transactional
    public AuthResponse handleTaobaoLogin(LoginRequest request) {
        log.info("Taobao login request: taobaoUserId={}", request.getThirdPartyUserId());

        try {
            // Safely handle field length
            String safeTaobaoUserId = request.getThirdPartyUserId() != null
                    ? request.getThirdPartyUserId().substring(0, Math.min(18, request.getThirdPartyUserId().length()))
                    : "taobao_unknown";
            String safeName = "Taobao User_" + safeTaobaoUserId.substring(Math.max(0, safeTaobaoUserId.length() - 6));
            String safeAvatarUrl = "";

            // Find or create user
            User user = userRepository.findByTaobaoUserId(safeTaobaoUserId)
                    .orElseGet(() -> {
                        // Create new user
                        User newUser = User.createTaobaoUser(safeTaobaoUserId, safeName, safeAvatarUrl,
                                request.getCountryCode(), request.getPhone());
                        log.info("Creating new Taobao user: taobaoUserId={} (length: {})", safeTaobaoUserId,
                                safeTaobaoUserId.length());
                        return userRepository.save(newUser);
                    });

            // Update login information
            user.updateLoginInfo(getClientIp());
            userRepository.save(user);

            // Generate token - using JwtTokenUtil
            String token = jwtTokenUtil.generateToken(user);

            log.info("Taobao login successful: ID={}, taobaoUserId={}", user.getId(), user.getTaobaoUserId());

            return buildAuthResponse(token, user);

        } catch (Exception e) {
            log.error("Taobao login exception: {}", e.getMessage(), e);
            throw new BusinessException("Taobao login failed: " + e.getMessage());
        }
    }

    @Transactional
    public AuthResponse register(RegisterRequest request) {
        log.info("User registration request: countryCode={}, phone={}", request.getCountryCode(), request.getPhone());

        try {
            // Data sanitization and validation
            request.sanitize();
            if (!request.isValid()) {
                throw new BusinessException("Incomplete registration request parameters");
            }

            // Validate country code format
            if (!request.isValidCountryCode()) {
                throw new BusinessException("Incorrect country code format");
            }

            // Validate phone number format
            if (!request.isValidPhoneFormat()) {
                throw new BusinessException("Incorrect phone number format");
            }

            // Check if phone number already exists
            if (userRepository.existsByCountryCodeAndPhone(request.getCountryCode(), request.getPhone())) {
                log.warn("Registration failed: phone {} already exists", request.getFullPhone());
                throw new BusinessException("Phone number already registered");
            }

            // Validate password strength
            if (!isValidPassword(request.getPassword())) {
                throw new BusinessException("Password must contain letters and numbers, and be 6-20 characters long");
            }

            // Validate verification code
            validateVerificationCode(request.getCountryCode(), request.getPhone(), request.getVerificationCode());

            // Create user
            User user = User.createPhoneUser(
                    request.getCountryCode(),
                    request.getPhone(),
                    passwordEncoder.encode(request.getPassword()),
                    request.generateDefaultName());

            User savedUser = userRepository.save(user);

            // Generate token - using JwtTokenUtil
            String token = jwtTokenUtil.generateToken(savedUser);

            log.info("User registration successful: ID={}, fullPhone={}", savedUser.getId(), savedUser.getFullPhone());

            return buildAuthResponse(token, savedUser);

        } catch (BusinessException e) {
            throw e;
        } catch (Exception e) {
            log.error("Unknown error occurred during user registration", e);
            throw new BusinessException("Registration failed, please try again");
        }
    }

    // Alipay related methods
    private AlipayUserInfo getAlipayUserInfo(String authCode) {
        try {
            log.info("Starting Alipay API call, authCode: {}", authCode);

            // 1. Use auth_code to get access_token
            String accessToken = getAlipayAccessToken(authCode);
            if (accessToken == null) {
                throw new BusinessException("Failed to get Alipay access token");
            }

            log.info("Successfully obtained Alipay access_token: {}", accessToken);

            // 2. Use access_token to get user information
            AlipayUserInfo userInfo = getAlipayUserInfoByToken(accessToken);
            if (userInfo == null) {
                throw new BusinessException("Failed to get Alipay user information");
            }

            log.info("Alipay user information retrieved successfully: userId={}, name={}, phone={}",
                    userInfo.getAlipayUserId(), userInfo.getName(), userInfo.getPhone());

            return userInfo;

        } catch (Exception e) {
            log.error("Failed to get Alipay user information", e);
            throw new BusinessException("Alipay authorization failed: " + e.getMessage());
        }
    }

    private String getAlipayAccessToken(String authCode) {
        try {
            // Build request parameters
            String bizContent = String.format(
                    "{\"grant_type\":\"authorization_code\",\"code\":\"%s\"}",
                    authCode);

            // Build system parameters
            String systemParams = String.format(
                    "app_id=%s&method=alipay.system.oauth.token&charset=%s&sign_type=%s&timestamp=%s&version=1.0&format=%s",
                    APP_ID, CHARSET, SIGN_TYPE,
                    java.net.URLEncoder.encode(java.time.LocalDateTime.now()
                            .format(java.time.format.DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss")), CHARSET),
                    FORMAT);

            // Build request data
            String requestData = systemParams + "&biz_content=" + java.net.URLEncoder.encode(bizContent, CHARSET);

            // Signature logic needs to be added here, but using simplified version without
            // Alipay SDK
            // In production environment, should use Alipay SDK for signing

            log.info("Calling Alipay oauth.token interface, authCode: {}", authCode);

            // Simplified implementation - should use Alipay SDK in production
            // Returns mock access_token here, should extract from Alipay API response
            return "mock_access_token_" + System.currentTimeMillis();

        } catch (Exception e) {
            log.error("Failed to get Alipay access_token", e);
            return null;
        }
    }

    private AlipayUserInfo getAlipayUserInfoByToken(String accessToken) {
        try {
            log.info("Using access_token to get user information: {}", accessToken);

            // Simplified implementation - should call alipay.user.info.share interface
            // Returns mock data here, should extract real data from Alipay API response

            // Mock user information from Alipay
            String alipayUserId = "2088" + String.format("%016d", System.currentTimeMillis() % 10000000000000000L);
            String name = "Alipay User";
            String phone = "185" + String.format("%08d", Math.abs(alipayUserId.hashCode()) % 100000000);
            String avatarUrl = "";

            log.info("Mock Alipay user information: userId={}, name={}, phone={}", alipayUserId, name, phone);

            return new AlipayUserInfo(alipayUserId, name, phone, avatarUrl);

        } catch (Exception e) {
            log.error("Failed to get Alipay user information", e);
            return null;
        }
    }

    // Verification code related methods
    @Transactional
    public void sendVerificationCode(String countryCode, String phone) {
        log.info("Send verification code request: countryCode={}, phone={}", countryCode, phone);

        try {
            // Clean data
            String cleanCountryCode = cleanCountryCode(countryCode);
            String cleanPhone = cleanPhoneNumber(phone);

            log.info("After cleaning: countryCode={}, phone={}", cleanCountryCode, cleanPhone);

            // Validate country code format
            if (!isValidCountryCode(cleanCountryCode)) {
                throw new BusinessException("Incorrect country code format");
            }

            // Validate phone number format
            if (!isValidPhone(cleanPhone)) {
                throw new BusinessException("Incorrect phone number format");
            }

            // Check sending frequency (prevent abuse)
            LocalDateTime oneMinuteAgo = LocalDateTime.now().minusMinutes(1);
            long recentCount = verificationCodeRepository.countByCountryCodeAndPhoneAndCreatedAtAfter(
                    cleanCountryCode, cleanPhone, oneMinuteAgo);

            if (recentCount >= 3) {
                log.warn("Verification code sent too frequently: fullPhone={}", cleanCountryCode + cleanPhone);
                throw new BusinessException("Verification code sent too frequently, please try again later");
            }

            // Generate 6-digit verification code
            String code = String.valueOf((int) ((Math.random() * 9 + 1) * 100000));

            // Save to database - using create static method
            VerificationCode verificationCode = VerificationCode.create(cleanCountryCode, cleanPhone, code, 5);
            verificationCodeRepository.save(verificationCode);

            // Also store in Redis, set 5 minutes expiration (for quick verification)
            String redisKey = "verification_code:" + cleanCountryCode + "_" + cleanPhone;
            redisService.set(redisKey, code, 300);

            // Print verification code to log in development environment
            log.info("Verification code sent: fullPhone={}, code={} (valid for 5 minutes)",
                    cleanCountryCode + cleanPhone, code);

        } catch (BusinessException e) {
            throw e;
        } catch (Exception e) {
            log.error("Unknown error occurred during verification code sending", e);
            throw new BusinessException("Failed to send verification code, please try again");
        }
    }

    @Transactional
    public void sendVerificationCode(String phone) {
        // Backward compatible method, use default country code
        sendVerificationCode("+86", phone);
    }

    public boolean verifyCode(String countryCode, String phone, String code) {
        try {
            log.info("Verifying verification code: countryCode={}, phone={}", countryCode, phone);

            // Clean data
            String cleanCountryCode = cleanCountryCode(countryCode);
            String cleanPhone = cleanPhoneNumber(phone);

            // Use existing validation logic directly
            validateVerificationCode(cleanCountryCode, cleanPhone, code);

            log.info("Verification code verified successfully: fullPhone={}", cleanCountryCode + cleanPhone);
            return true;

        } catch (BusinessException e) {
            log.warn("Verification code verification failed: fullPhone={}, error={}",
                    countryCode + phone, e.getMessage());
            return false;
        } catch (Exception e) {
            log.warn("Unknown error occurred during verification code verification: fullPhone={}, error={}",
                    countryCode + phone, e.getMessage());
            return false;
        }
    }

    public boolean verifyCode(String phone, String code) {
        // Backward compatible method, use default country code
        return verifyCode("+86", phone, code);
    }

    // Verification code validation method specifically for login
    private void validateVerificationCodeForLogin(String countryCode, String phone, String code) {
        validateVerificationCode(countryCode, phone, code);
    }

    private void validateVerificationCode(String countryCode, String phone, String code) {
        if (code == null || code.trim().isEmpty()) {
            throw new BusinessException("Verification code cannot be empty");
        }

        // Clean data
        String cleanCountryCode = cleanCountryCode(countryCode);
        String cleanPhone = cleanPhoneNumber(phone);

        log.debug("Start verifying verification code - fullPhone: {}, inputCode: {}",
                cleanCountryCode + cleanPhone, code);

        // First check verification code in Redis (quick verification)
        String redisKey = "verification_code:" + cleanCountryCode + "_" + cleanPhone;
        String redisCode = redisService.get(redisKey);
        log.debug("Verification code retrieved from Redis: {}", redisCode);

        if (redisCode != null) {
            // Remove quotes from Redis value (if any)
            String cleanRedisCode = redisCode.replace("\"", "");
            log.debug("Cleaned Redis verification code: {}, inputCode: {}, isEqual: {}",
                    cleanRedisCode, code, code.equals(cleanRedisCode));

            if (code.equals(cleanRedisCode)) {
                // Redis verification successful, but not deleting verification code, waiting
                // for automatic expiration
                log.debug(
                        "Redis verification code verified successfully, but not deleting verification code, waiting for automatic expiration");
                // Mark verification code in database as used
                verificationCodeRepository.markAsUsed(cleanCountryCode, cleanPhone, code);
                return;
            }
        }

        // Redis verification failed, checking database verification code
        log.debug("Redis verification failed, checking database verification code");
        Optional<VerificationCode> verificationCodeOpt = verificationCodeRepository
                .findByCountryCodeAndPhoneAndCodeAndUsedFalseAndExpiresAtAfter(
                        cleanCountryCode, cleanPhone, code, LocalDateTime.now());

        if (verificationCodeOpt.isEmpty()) {
            log.debug("Database verification code verification failed");
            throw new BusinessException("Verification code incorrect or expired");
        }

        // Verification successful, mark as used
        VerificationCode verificationCode = verificationCodeOpt.get();
        verificationCode.markAsUsed();
        verificationCodeRepository.save(verificationCode);
        log.debug("Database verification code verification successful");
    }

    @Transactional
    public void bindPhone(Long userId, String countryCode, String phone, String verificationCode) {
        log.info("Bind phone request: userId={}, countryCode={}, phone={}", userId, countryCode, phone);

        try {
            User user = userRepository.findById(userId)
                    .orElseThrow(() -> new BusinessException("User does not exist"));

            // Validate country code format
            if (!isValidCountryCode(countryCode)) {
                throw new BusinessException("Incorrect country code format");
            }

            // Validate if phone number is already bound by another user
            if (userRepository.existsByCountryCodeAndPhone(countryCode, phone)) {
                throw new BusinessException("Phone number already bound by another user");
            }

            // Validate verification code
            validateVerificationCode(countryCode, phone, verificationCode);

            // Bind phone number
            user.bindPhone(countryCode, phone);
            userRepository.save(user);

            log.info("Phone bound successfully: userId={}, fullPhone={}", userId, countryCode + phone);

        } catch (BusinessException e) {
            throw e;
        } catch (Exception e) {
            log.error("Unknown error occurred during phone binding", e);
            throw new BusinessException("Failed to bind phone, please try again");
        }
    }

    // Helper methods remain unchanged
    /**
     * Generate default username
     */
    private String generateDefaultName(String phone) {
        if (phone != null && phone.length() >= 4) {
            return "User_" + phone.substring(phone.length() - 4);
        }
        return "User";
    }

    private AuthResponse buildAuthResponse(String token, User user) {
        return AuthResponse.builder()
                .token(token)
                .tokenType("Bearer")
                .expiresIn(3600L)
                .user(user)
                .phone(user.getPhone())
                .countryCode(user.getCountryCode())
                .name(user.getName())
                .userId(user.getId())
                .build();
    }

    private String cleanCountryCode(String countryCode) {
        if (countryCode == null)
            return "+86";
        String cleanCode = countryCode.trim();
        if (cleanCode.isEmpty()) {
            return "+86";
        }
        // Ensure starts with +
        if (!cleanCode.startsWith("+")) {
            cleanCode = "+" + cleanCode;
        }
        return cleanCode;
    }

    private String cleanPhoneNumber(String phone) {
        if (phone == null)
            return null;
        // Remove all non-digit characters
        String cleanPhone = phone.replaceAll("[^0-9]", "");
        log.debug("Phone number cleaning: {} -> {}", phone, cleanPhone);
        return cleanPhone;
    }

    private boolean isValidCountryCode(String countryCode) {
        if (countryCode == null)
            return false;
        return countryCode.matches("^\\+[1-9]\\d{0,3}$");
    }

    private boolean isValidPhone(String phone) {
        if (phone == null)
            return false;
        // Basic phone number format validation, can be adjusted according to specific
        // country
        // China phone number: starts with 1, 11 digits
        if (phone.matches("^1[3-9]\\d{9}$")) {
            return true;
        }
        // International phone number: min 6 digits, max 15 digits
        return phone.matches("^[0-9]{6,15}$");
    }

    private boolean isValidPassword(String password) {
        // Password must contain letters and numbers, length 6-20 characters
        return password != null && password.matches("^(?=.*[A-Za-z])(?=.*\\d)[A-Za-z\\d@$!%*#?&]{6,20}$");
    }

    private String getClientIp() {
        // Implement logic to get client IP
        // In actual application, can be obtained from HttpServletRequest
        // Return mock IP here
        return "127.0.0.1";
    }

    // Scheduled task method to clean up expired verification codes
    @Transactional
    public void cleanupExpiredVerificationCodes() {
        log.info("Start cleaning up expired verification codes");
        verificationCodeRepository.deleteExpiredCodes(LocalDateTime.now());
        log.info("Cleanup of expired verification codes completed");
    }

    // Get user statistics
    public UserStats getUserStats() {
        long totalUsers = userRepository.count();
        long phoneUsers = userRepository.countByRegisterSource(User.RegisterSource.PHONE);
        long alipayUsers = userRepository.countByRegisterSource(User.RegisterSource.ALIPAY);
        long taobaoUsers = userRepository.countByRegisterSource(User.RegisterSource.TAOBAO);

        // Manually build UserStats
        UserStats stats = new UserStats();
        stats.setTotalUsers(totalUsers);
        stats.setPhoneUsers(phoneUsers);
        stats.setAlipayUsers(alipayUsers);
        stats.setTaobaoUsers(taobaoUsers);
        return stats;
    }

    // Get user statistics by country code
    public UserStats getUserStatsByCountryCode(String countryCode) {
        long totalUsers = userRepository.countByCountryCode(countryCode);
        long phoneUsers = userRepository.countByCountryCodeAndRegisterSource(countryCode, User.RegisterSource.PHONE);
        long alipayUsers = userRepository.countByCountryCodeAndRegisterSource(countryCode, User.RegisterSource.ALIPAY);
        long taobaoUsers = userRepository.countByCountryCodeAndRegisterSource(countryCode, User.RegisterSource.TAOBAO);

        UserStats stats = new UserStats();
        stats.setTotalUsers(totalUsers);
        stats.setPhoneUsers(phoneUsers);
        stats.setAlipayUsers(alipayUsers);
        stats.setTaobaoUsers(taobaoUsers);
        return stats;
    }

    // User statistics inner class
    public static class UserStats {
        private long totalUsers;
        private long phoneUsers;
        private long alipayUsers;
        private long taobaoUsers;

        // Getters and Setters
        public long getTotalUsers() {
            return totalUsers;
        }

        public void setTotalUsers(long totalUsers) {
            this.totalUsers = totalUsers;
        }

        public long getPhoneUsers() {
            return phoneUsers;
        }

        public void setPhoneUsers(long phoneUsers) {
            this.phoneUsers = phoneUsers;
        }

        public long getAlipayUsers() {
            return alipayUsers;
        }

        public void setAlipayUsers(long alipayUsers) {
            this.alipayUsers = alipayUsers;
        }

        public long getTaobaoUsers() {
            return taobaoUsers;
        }

        public void setTaobaoUsers(long taobaoUsers) {
            this.taobaoUsers = taobaoUsers;
        }
    }
}