package com.eventinvite.api.user;

import com.eventinvite.api.auth.CurrentUser;
import com.eventinvite.api.common.ApiErrors;
import com.eventinvite.api.common.ApiException;
import com.eventinvite.api.common.OpenApiConfig;
import com.eventinvite.api.common.RateLimiter;
import com.eventinvite.api.event.Waitlist;
import com.eventinvite.api.image.ImageStorage;
import com.eventinvite.api.user.UserDtos.DeleteAccountRequest;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.time.Duration;

/** アカウントの削除 */
@RestController
@RequestMapping("/api/users")
@Tag(name = OpenApiConfig.TAG_USER)
public class AccountController {

    // ログインしたまま席を離れた端末で、パスワードを当てられないように数える
    static final int DELETE_ATTEMPTS = 5;
    private static final Duration DELETE_WINDOW = Duration.ofMinutes(5);

    private final UserRepository userRepository;
    private final AccountDeletionService deletion;
    private final PasswordEncoder passwordEncoder;
    private final ImageStorage images;
    private final Waitlist waitlist;
    private final CurrentUser currentUser;
    private final RateLimiter rateLimiter;

    public AccountController(UserRepository userRepository, AccountDeletionService deletion,
                             PasswordEncoder passwordEncoder, ImageStorage images, Waitlist waitlist,
                             CurrentUser currentUser, RateLimiter rateLimiter) {
        this.userRepository = userRepository;
        this.deletion = deletion;
        this.passwordEncoder = passwordEncoder;
        this.images = images;
        this.waitlist = waitlist;
        this.currentUser = currentUser;
        this.rateLimiter = rateLimiter;
    }

    @Operation(operationId = "deleteAccount", summary = "アカウントを削除する",
            description = "今のパスワードが要る。アイコンと主催するイベントも消え、元に戻せない。"
                    + "すべての端末でログアウトになる。5分に5回まで")
    @ApiErrors({400, 429})
    @DeleteMapping("/me")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteMe(@Valid @RequestBody DeleteAccountRequest request, HttpServletRequest httpRequest,
                         HttpServletResponse httpResponse) {
        String userId = currentUser.require(httpRequest);
        if (!rateLimiter.tryAcquire("delete-account:" + userId, DELETE_ATTEMPTS, DELETE_WINDOW)) {
            throw ApiException.tooManyRequests("試行回数が多すぎます。5分ほど待ってからもう一度お試しください");
        }
        User user = userRepository.findById(userId)
                .orElseThrow(() -> ApiException.unauthorized("ログインしていません"));
        if (!passwordEncoder.matches(request.password(), user.getPasswordHash())) {
            throw ApiException.badRequest("パスワードが正しくありません");
        }
        AccountDeletionService.Deleted deleted = deletion.delete(userId);
        deleted.imageKeys().forEach(images::deleteQuietly);
        deleted.freedEventIds().forEach(waitlist::fill);
        // ユーザーがいなくなったので、どの端末の JWT も CurrentUser が断る。この端末の Cookie も消しておく
        currentUser.clearCookie(httpResponse);
    }
}
