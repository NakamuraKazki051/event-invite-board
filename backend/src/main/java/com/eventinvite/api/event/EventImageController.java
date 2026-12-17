package com.eventinvite.api.event;

import com.eventinvite.api.auth.CurrentUser;
import com.eventinvite.api.common.ApiErrors;
import com.eventinvite.api.common.ApiException;
import com.eventinvite.api.common.OpenApiConfig;
import com.eventinvite.api.common.PublicApi;
import com.eventinvite.api.event.EventDtos.EventResponse;
import com.eventinvite.api.image.ImageStorage;
import com.eventinvite.api.image.StoredImage;
import com.eventinvite.api.image.UploadedImage;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.time.Duration;
import java.util.UUID;

/** イベントの画像。1つのイベントに1枚 */
@RestController
@RequestMapping("/api")
@Tag(name = OpenApiConfig.TAG_EVENT)
public class EventImageController {

    private final EventRepository events;
    private final EventAccess access;
    private final EventViews views;
    private final ImageStorage storage;
    private final CurrentUser currentUser;
    private final TransactionTemplate transaction;

    public EventImageController(EventRepository events, EventAccess access, EventViews views, ImageStorage storage,
                                CurrentUser currentUser, TransactionTemplate transaction) {
        this.events = events;
        this.access = access;
        this.views = views;
        this.storage = storage;
        this.currentUser = currentUser;
        this.transaction = transaction;
    }

    private record Change(EventResponse response, String oldKey) {
    }

    @Operation(operationId = "putEventImage", summary = "イベントの画像を付ける・変える",
            description = "主催者だけ。JPEG か PNG、5MBまで")
    @ApiErrors({400, 403, 404, 409, 413})
    @PutMapping(path = "/events/{id}/image", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public EventResponse put(@PathVariable Long id, @RequestParam("image") MultipartFile file,
                             HttpServletRequest httpRequest) throws IOException {
        String userId = currentUser.require(httpRequest);
        // 主催者でない人のファイルを置かないよう、先に確かめる
        transaction.executeWithoutResult(status -> access.lockForChange(id, userId));
        UploadedImage uploaded = UploadedImage.read(file);
        String key = UUID.randomUUID().toString();
        storage.put(key, uploaded.data(), uploaded.contentType());
        try {
            return change(id, userId, uploaded.toStoredImage(key));
        } catch (RuntimeException e) {
            storage.deleteQuietly(key);
            throw e;
        }
    }

    @Operation(operationId = "deleteEventImage", summary = "イベントの画像を外す", description = "主催者だけ")
    @ApiErrors({403, 404, 409})
    @DeleteMapping("/events/{id}/image")
    public EventResponse delete(@PathVariable Long id, HttpServletRequest httpRequest) {
        return change(id, currentUser.require(httpRequest), null);
    }

    @Operation(operationId = "getEventImage", summary = "イベントの画像",
            description = "URL はイベントの応答に入る。推測できない名前なので、イベントを見られる人だけが開ける")
    @ApiResponse(responseCode = "200", description = "画像", content = {
            @Content(mediaType = "image/jpeg", schema = @Schema(type = "string", format = "binary")),
            @Content(mediaType = "image/png", schema = @Schema(type = "string", format = "binary"))})
    @PublicApi
    @ApiErrors(404)
    @GetMapping("/event-images/{key}")
    public ResponseEntity<byte[]> get(@PathVariable String key, HttpServletRequest httpRequest) throws IOException {
        StoredImage image = events.findByImageKey(key)
                .filter(event -> !event.isHidden() || event.isHostedBy(currentUser.optional(httpRequest)))
                .map(Event::getImage)
                .orElseThrow(() -> ApiException.notFound("画像が見つかりません"));
        byte[] data = storage.get(image.key());
        if (data == null) {
            throw ApiException.notFound("画像が見つかりません");
        }
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(image.contentType()))
                .cacheControl(CacheControl.maxAge(Duration.ofDays(365)).cachePrivate())
                .header("X-Content-Type-Options", "nosniff")
                .body(data);
    }

    /** DB を変え終わってから、前の画像を置き場所から消す(途中で失敗しても、表示中の画像は残る) */
    private EventResponse change(Long id, String userId, StoredImage image) {
        Change change = transaction.execute(status -> {
            Event event = access.lockForChange(id, userId);
            String oldKey = event.getImage() == null ? null : event.getImage().key();
            event.setImage(image);
            return new Change(views.response(event, userId), oldKey);
        });
        if (change.oldKey() != null) {
            storage.deleteQuietly(change.oldKey());
        }
        return change.response();
    }
}
