package com.eventinvite.api.event;

import com.eventinvite.api.common.ApiException;
import com.eventinvite.api.event.EventDtos.EventRequest;

import java.net.URI;
import java.net.URISyntaxException;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;

/** 入力の項目どうしの関係を確かめて、保存する形にそろえる */
final class EventInput {

    /** 何年も先の打ち間違いを止める */
    static final Duration LATEST = Duration.ofDays(3 * 365);

    private EventInput() {
    }

    /** current は編集するイベント。投稿のときは null */
    static Event.Details check(EventRequest request, Event current, Instant now) {
        // 画面は分までしか入力できない。端数があると、続きの読み込みの目印(秒)とずれる
        Instant startsAt = request.startsAt().truncatedTo(ChronoUnit.MINUTES);
        Instant endsAt = request.endsAt().truncatedTo(ChronoUnit.MINUTES);
        // 始まったあとでも説明などは直せるように、開始を変えないなら過去でもよい
        boolean startChanged = current == null || !current.getStartsAt().equals(startsAt);
        if (startChanged && !startsAt.isAfter(now)) {
            throw ApiException.badRequest("開始はこれからの日時にしてください");
        }
        if (!endsAt.isAfter(startsAt)) {
            throw ApiException.badRequest("終了は開始より後にしてください");
        }
        if (!endsAt.isAfter(now)) {
            throw ApiException.badRequest("終了はこれからの日時にしてください");
        }
        if (endsAt.isAfter(now.plus(LATEST))) {
            throw ApiException.badRequest("日時は3年以内にしてください");
        }
        boolean online = request.online();
        if (online && !isWebUrl(request.onlineUrl())) {
            throw ApiException.badRequest("参加URLは https:// から始まるURLを入力してください");
        }
        if (!online && !Prefectures.contains(request.prefecture())) {
            throw ApiException.badRequest("都道府県を選んでください");
        }
        if (!online && (request.place() == null || request.place().isBlank())) {
            throw ApiException.badRequest("住所か会場名を入力してください");
        }
        return new Event.Details(request.title().strip(), request.description().strip(), request.category(),
                startsAt, endsAt, online,
                online ? null : request.prefecture(),
                online ? null : request.place().strip(),
                online ? request.onlineUrl().strip() : null,
                request.capacity(), request.inviteOnly());
    }

    /** 画面でリンクにするので、http と https だけを通す(javascript: などを入れさせない) */
    private static boolean isWebUrl(String url) {
        if (url == null) {
            return false;
        }
        try {
            URI uri = new URI(url.strip());
            return ("https".equalsIgnoreCase(uri.getScheme()) || "http".equalsIgnoreCase(uri.getScheme()))
                    && uri.getHost() != null;
        } catch (URISyntaxException e) {
            return false;
        }
    }
}
