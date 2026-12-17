package com.eventinvite.api.user;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.time.Instant;
import java.util.List;

public class UserDtos {

    private UserDtos() {
    }

    public record RegisterRequest(
            @NotBlank @Email @Size(max = 255, message = "メールアドレスは255文字以内で入力してください") String email,
            // BCrypt only accepts up to 72 bytes; multi-byte passwords are additionally checked in PasswordEncoderConfig
            @NotBlank @Size(min = 8, max = 72, message = "パスワードは8〜72文字で入力してください") String password,
            @NotBlank(message = "表示名を入力してください")
            @Size(max = User.DISPLAY_NAME_MAX, message = "表示名は50文字以内で入力してください")
            String displayName
    ) {
    }

    public record UpdateRequest(
            @Schema(description = "新しいメールアドレス。変えないなら省く")
            @Email @Size(max = 255, message = "メールアドレスは255文字以内で入力してください") String email,
            @NotBlank String currentPassword,
            @Schema(description = "新しいパスワード。変えないなら省く")
            @Size(min = 8, max = 72, message = "パスワードは8〜72文字で入力してください") String newPassword
    ) {
    }

    public record DeleteAccountRequest(
            @NotBlank(message = "パスワードを入力してください")
            @Size(max = 72, message = "パスワードは72文字以内で入力してください") String password
    ) {
    }

    /** 送った項目だけ変える。自己紹介の200字は見た目の1文字で数えるので MeController で検証する */
    public record ProfileUpdateRequest(
            @Size(max = User.DISPLAY_NAME_MAX, message = "表示名は50文字以内で入力してください")
            String displayName,
            @Schema(description = "自己紹介。200字まで(絵文字も1字と数える)。空にすると消える") String bio,
            @Schema(description = "参加するイベントの前日に、お知らせのメールを受け取るか") Boolean reminderMail
    ) {
    }

    /** ログインしている本人に返す。メールアドレスを含む */
    public record UserResponse(String id, String email, String displayName,
                               @Schema(types = {"string", "null"}, format = "date-time", description = "アイコンを変えた時刻。アイコンが無ければ null") Instant iconUpdatedAt,
                               @Schema(types = {"string", "null"}, description = "自己紹介。無ければ null") String bio, Instant createdAt,
                               @Schema(description = "参加するイベントの前日に、お知らせのメールを受け取るか") boolean reminderMail) {
        public static UserResponse from(User user) {
            return new UserResponse(user.getId(), user.getEmail(), user.getDisplayName(), user.getIconUpdatedAt(),
                    user.getBio(), user.getCreatedAt(), user.isReminderMail());
        }
    }

    /** ほかの人にも見せるユーザーの情報。メールアドレスは入れない */
    public record PublicUser(String id, String displayName,
                             @Schema(types = {"string", "null"}, format = "date-time") Instant iconUpdatedAt,
                             @Schema(types = {"string", "null"}) String bio) {
        public static PublicUser from(User user) {
            return new PublicUser(user.getId(), user.getDisplayName(), user.getIconUpdatedAt(), user.getBio());
        }
    }

    public record Restrictions(List<PublicUser> blocked, List<PublicUser> muted) {
    }
}
