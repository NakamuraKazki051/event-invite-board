package com.eventinvite.api.user;

import com.eventinvite.api.auth.BackgroundMail;
import com.eventinvite.api.auth.CurrentUser;
import com.eventinvite.api.auth.EmailVerificationService;
import com.eventinvite.api.common.ApiErrors;
import com.eventinvite.api.common.ApiException;
import com.eventinvite.api.common.OpenApiConfig;
import com.eventinvite.api.common.PublicApi;
import com.eventinvite.api.common.RateLimiter;
import com.eventinvite.api.user.UserDtos.UpdateRequest;
import com.eventinvite.api.user.UserDtos.UserResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.Duration;

/** アイコン画像と、メールアドレス・パスワードの変更 */
@RestController
@RequestMapping("/api/users")
@Tag(name = OpenApiConfig.TAG_USER)
public class UserController {

    private static final int EMAIL_CHANGES = 3;
    private static final Duration EMAIL_CHANGE_WINDOW = Duration.ofHours(1);

    private final UserRepository userRepository;
    private final UserIconRepository userIconRepository;
    private final PasswordEncoder passwordEncoder;
    private final CurrentUser currentUser;
    private final EmailVerificationService emailVerification;
    private final RateLimiter rateLimiter;
    private final BackgroundMail backgroundMail;

    public UserController(UserRepository userRepository, UserIconRepository userIconRepository,
                          PasswordEncoder passwordEncoder, CurrentUser currentUser,
                          EmailVerificationService emailVerification, RateLimiter rateLimiter,
                          BackgroundMail backgroundMail) {
        this.backgroundMail = backgroundMail;
        this.userRepository = userRepository;
        this.userIconRepository = userIconRepository;
        this.passwordEncoder = passwordEncoder;
        this.currentUser = currentUser;
        this.emailVerification = emailVerification;
        this.rateLimiter = rateLimiter;
    }

    @Operation(operationId = "getIcon", summary = "アイコン画像",
            description = "公開イベントの主催者のアイコンを、ログインしていない人にも見せるので、ログインは要らない")
    @ApiResponse(responseCode = "200", description = "画像", content = {
            @Content(mediaType = "image/jpeg", schema = @Schema(type = "string", format = "binary")),
            @Content(mediaType = "image/png", schema = @Schema(type = "string", format = "binary"))})
    @PublicApi
    @ApiErrors(404)
    @GetMapping("/{id}/icon")
    public ResponseEntity<byte[]> icon(@PathVariable String id) {
        UserIcon icon = userIconRepository.findById(id)
                .orElseThrow(() -> ApiException.notFound("アイコンが設定されていません"));
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(icon.getContentType()))
                .cacheControl(CacheControl.maxAge(Duration.ofDays(365)).cachePrivate())
                .header("X-Content-Type-Options", "nosniff")
                .body(icon.getData());
    }

    @Operation(operationId = "updateAccount", summary = "メールアドレスとパスワードを変える",
            description = "現在のパスワードが要る。パスワードを変えると、他の端末はログアウトされる(次の操作で 401)。"
                    + "メールアドレスは、新しいアドレスに届く確認メールのリンクを開くまで変わらない(1時間に3回まで)。"
                    + "確認メールは応答のあとに送るので、送れなくても 200 を返す")
    @ApiErrors({400, 409, 429})
    @PutMapping("/me")
    public UserResponse updateMe(@Valid @RequestBody UpdateRequest request, HttpServletRequest httpRequest,
                                 HttpServletResponse httpResponse) {
        String userId = currentUser.require(httpRequest);
        User user = userRepository.findById(userId)
                .orElseThrow(() -> ApiException.unauthorized("ログインしていません"));

        if (!passwordEncoder.matches(request.currentPassword(), user.getPasswordHash())) {
            throw ApiException.badRequest("現在のパスワードが正しくありません");
        }

        String emailToVerify = null;
        if (request.email() != null && !request.email().isBlank()) {
            String email = request.email().trim().toLowerCase();
            if (!email.equals(user.getEmail())) {
                if (userRepository.existsByEmail(email)) {
                    throw ApiException.conflict("このメールアドレスは既に登録されています: " + email);
                }
                if (emailVerification.isRequired()) {
                    // 他人のアドレスに確認メールを送り続けられないように数える
                    if (!rateLimiter.tryAcquire("email-change:" + userId, EMAIL_CHANGES, EMAIL_CHANGE_WINDOW)) {
                        throw ApiException.tooManyRequests("メールアドレスの変更の回数が多すぎます。1時間ほど待ってからもう一度お試しください");
                    }
                    emailToVerify = email;
                } else {
                    user.setEmail(email);
                }
            }
        }

        boolean passwordChanged = request.newPassword() != null && !request.newPassword().isBlank();
        if (passwordChanged) {
            user.setPasswordHash(passwordEncoder.encode(request.newPassword()));
            // 古いパスワードで入っていた端末(パスワードを盗んだ人かもしれない)を、すべて締め出す
            user.revokeAllTokens();
        }

        User saved;
        try {
            saved = userRepository.saveAndFlush(user);
        } catch (DataIntegrityViolationException e) {
            throw ApiException.conflict("このメールアドレスは既に登録されています: " + user.getEmail());
        }
        if (emailToVerify != null) {
            // Gmail とのやり取りに数秒かかることがあるので、待たずに応答する。届かなければ、もう一度変更すれば送り直せる
            String to = emailToVerify;
            backgroundMail.run(() -> emailVerification.send(saved, to));
        }
        if (passwordChanged) {
            // 世代が進んで今の JWT も使えなくなったので、変更した本人にだけ新しい世代の JWT を渡す
            currentUser.signIn(httpRequest, httpResponse, saved);
        }
        return UserResponse.from(saved);
    }
}
