package com.eventinvite.api.event;

import com.eventinvite.api.image.StoredImage;
import com.eventinvite.api.user.UserDtos.PublicUser;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.Instant;
import java.util.List;

public class EventDtos {

    private EventDtos() {
    }

    /** 投稿と編集で共通。項目どうしの関係(終了は開始より後、など)は EventInput が確かめる */
    public record EventRequest(
            @NotBlank(message = "タイトルを入力してください")
            @Size(max = Event.TITLE_MAX, message = "タイトルは100文字以内で入力してください") String title,
            @NotBlank(message = "説明を入力してください")
            @Size(max = Event.DESCRIPTION_MAX, message = "説明は2000文字以内で入力してください") String description,
            @NotNull(message = "カテゴリを選んでください") Category category,
            @NotNull(message = "開始日時を入力してください") Instant startsAt,
            @NotNull(message = "終了日時を入力してください") Instant endsAt,
            @Schema(description = "true ならオンライン(onlineUrl が要る)、false なら会場(prefecture と place が要る)")
            @NotNull(message = "開催形式を選んでください") Boolean online,
            String prefecture,
            @Size(max = Event.PLACE_MAX, message = "住所・会場名は200文字以内で入力してください") String place,
            @Size(max = Event.URL_MAX, message = "参加URLは500文字以内で入力してください") String onlineUrl,
            @Schema(description = "定員。決めないなら省く")
            @Min(value = 1, message = "定員は1〜1000人で入力してください")
            @Max(value = Event.CAPACITY_MAX, message = "定員は1〜1000人で入力してください") Integer capacity,
            @Schema(description = "true なら、招待リンクを開いた人だけに見せる")
            @NotNull(message = "公開範囲を選んでください") Boolean inviteOnly
    ) {
    }

    private static String urlOf(StoredImage image) {
        return image == null ? null : "/api/event-images/" + image.key();
    }

    /** 招待制のイベントに、招待リンクから参加するときだけ inviteCode を入れる */
    public record JoinRequest(String inviteCode) {
    }

    /** イベントそのものには入っていない、数えたものと、見ている人との関係 */
    record ViewerState(long participantCount, boolean joined, boolean waiting, boolean bookmarked) {
    }

    /** 一覧の1件 */
    public record EventSummary(String id, String title, Category category, Instant startsAt, Instant endsAt, boolean online,
                               @Schema(types = {"string", "null"}) String prefecture,
                               @Schema(types = {"string", "null"}) String place,
                               @Schema(types = {"integer", "null"}, description = "定員。決めていなければ null") Integer capacity,
                               @Schema(description = "参加人数。主催者は数えない") long participantCount,
                               boolean inviteOnly, boolean cancelled,
                               @Schema(description = "自分が主催しているか") boolean hosting,
                               @Schema(description = "自分が参加しているか") boolean joined,
                               @Schema(description = "自分がキャンセル待ちをしているか") boolean waiting,
                               @Schema(description = "「気になる」に入れているか") boolean bookmarked,
                               @Schema(types = {"string", "null"}, description = "画像の URL。無ければ null") String imageUrl) {
        static EventSummary from(Event e, String viewerId, ViewerState state) {
            return new EventSummary(e.getId().toString(), e.getTitle(), e.getCategory(), e.getStartsAt(), e.getEndsAt(),
                    e.isOnline(), e.getPrefecture(), e.getPlace(), e.getCapacity(), state.participantCount(), e.isInviteOnly(),
                    e.isCancelled(), e.isHostedBy(viewerId), state.joined(), state.waiting(), state.bookmarked(), urlOf(e.getImage()));
        }
    }

    public record EventPage(List<EventSummary> events,
                            @Schema(types = {"string", "null"}, description = "次のページを読むときに cursor に渡す値。続きが無ければ null")
                            String nextCursor,
                            @Schema(description = "条件に合うイベントの全部の数") long total) {
    }

    public record EventResponse(String id, String title, String description, Category category, Instant startsAt,
                                Instant endsAt, boolean online,
                                @Schema(types = {"string", "null"}) String prefecture,
                                @Schema(types = {"string", "null"}) String place,
                                @Schema(types = {"string", "null"}, description = "オンラインの参加URL。主催者と参加している人以外には null")
                                String onlineUrl,
                                @Schema(types = {"integer", "null"}, description = "定員。決めていなければ null") Integer capacity,
                                @Schema(description = "参加人数。主催者は数えない") long participantCount,
                                boolean inviteOnly,
                                @Schema(types = {"string", "null"}, description = "招待リンク(/invite/コード)のコード。主催者以外には null")
                                String inviteCode,
                                boolean cancelled,
                                @Schema(description = "自分が主催しているか") boolean hosting,
                                @Schema(description = "自分が参加しているか") boolean joined,
                                @Schema(description = "自分がキャンセル待ちをしているか") boolean waiting,
                                @Schema(description = "「気になる」に入れているか") boolean bookmarked,
                                @Schema(description = "キャンセル待ちの人数") long waitlistCount,
                                @Schema(types = {"integer", "null"}, description = "自分のキャンセル待ちの順番(1から)。待っていなければ null")
                                Long waitlistPosition,
                                @Schema(description = "管理者が非表示にしているか。主催者と管理者だけが見られる") boolean hidden,
                                PublicUser host,
                                @Schema(types = {"string", "null"}, description = "画像の URL。無ければ null") String imageUrl) {
        static EventResponse from(Event e, String viewerId, ViewerState state, long waitlistCount, long waitlistPosition) {
            boolean hosting = e.isHostedBy(viewerId);
            return new EventResponse(e.getId().toString(), e.getTitle(), e.getDescription(), e.getCategory(),
                    e.getStartsAt(), e.getEndsAt(), e.isOnline(), e.getPrefecture(), e.getPlace(),
                    hosting || state.joined() ? e.getOnlineUrl() : null, e.getCapacity(), state.participantCount(), e.isInviteOnly(),
                    hosting && e.isInviteOnly() ? e.getInviteCode() : null, e.isCancelled(), hosting, state.joined(), state.waiting(),
                    state.bookmarked(),
                    waitlistCount, waitlistPosition == 0 ? null : waitlistPosition, e.isHidden(),
                    PublicUser.from(e.getHost()), urlOf(e.getImage()));
        }
    }
}
