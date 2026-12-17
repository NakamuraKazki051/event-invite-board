package com.eventinvite.api.comment;

import com.eventinvite.api.user.UserDtos.PublicUser;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.time.Instant;
import java.util.List;

public class CommentDtos {

    private CommentDtos() {
    }

    /** 招待制のイベントに、招待リンクから書くときだけ inviteCode を入れる */
    public record CommentRequest(
            @NotBlank(message = "コメントを入力してください")
            @Size(max = Comment.BODY_MAX, message = "コメントは500文字以内で入力してください") String body,
            String inviteCode) {
    }

    public record CommentResponse(String id, String body, Instant createdAt, PublicUser user,
                                  @Schema(description = "自分のコメントか") boolean mine,
                                  @Schema(description = "イベントの主催者のコメントか") boolean byHost) {
        static CommentResponse from(Comment c, String hostId, String viewerId) {
            String userId = c.getUser().getId();
            return new CommentResponse(c.getId().toString(), c.getBody(), c.getCreatedAt(), PublicUser.from(c.getUser()),
                    userId.equals(viewerId), userId.equals(hostId));
        }
    }

    public record CommentPage(@Schema(description = "新しい順") List<CommentResponse> comments,
                              @Schema(types = {"string", "null"}, description = "もっと前のコメントを読むときに cursor に渡す値。無ければ null")
                              String nextCursor) {
    }
}
