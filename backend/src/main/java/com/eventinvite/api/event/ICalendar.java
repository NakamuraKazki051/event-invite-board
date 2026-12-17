package com.eventinvite.api.event;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;

/** カレンダーアプリに取り込むファイル(.ics、RFC 5545)を作る */
final class ICalendar {

    private static final DateTimeFormatter UTC = DateTimeFormatter.ofPattern("yyyyMMdd'T'HHmmss'Z'").withZone(ZoneOffset.UTC);
    private static final int LINE_MAX_BYTES = 75;

    private final StringBuilder out = new StringBuilder();

    private ICalendar() {
    }

    /** showOnlineUrl は、見ている人に参加URLを見せてよいか */
    static String of(Event event, String pageUrl, boolean showOnlineUrl, Instant now) {
        ICalendar ics = new ICalendar();
        ics.line("BEGIN:VCALENDAR");
        ics.line("VERSION:2.0");
        ics.line("PRODID:-//event-invite-board//JA");
        ics.line("METHOD:PUBLISH");
        ics.line("BEGIN:VEVENT");
        // 同じ UID なので、取り込み直すと新しい内容に置き換わる
        ics.line("UID:event-" + event.getId() + "@event-invite-board");
        ics.line("DTSTAMP:" + UTC.format(now));
        ics.line("DTSTART:" + UTC.format(event.getStartsAt()));
        ics.line("DTEND:" + UTC.format(event.getEndsAt()));
        ics.line("SUMMARY:" + escape((event.isCancelled() ? "【中止】" : "") + event.getTitle()));
        ics.line("STATUS:" + (event.isCancelled() ? "CANCELLED" : "CONFIRMED"));
        ics.line("LOCATION:" + escape(event.isOnline() ? "オンライン" : event.getPrefecture() + " " + event.getPlace()));
        String description = event.getDescription() + "\n\n" + pageUrl;
        if (showOnlineUrl && event.getOnlineUrl() != null) {
            description = "参加URL: " + event.getOnlineUrl() + "\n\n" + description;
        }
        ics.line("DESCRIPTION:" + escape(description));
        ics.line("URL:" + pageUrl);
        ics.line("END:VEVENT");
        ics.line("END:VCALENDAR");
        return ics.out.toString();
    }

    private static String escape(String text) {
        return text.replace("\\", "\\\\").replace(";", "\\;").replace(",", "\\,")
                .replace("\r\n", "\\n").replace("\n", "\\n").replace("\r", "\\n");
    }

    /** 1行は75バイトまで。長ければ、文字の途中で切れないように折り返す(続きの行は空白で始める) */
    private void line(String text) {
        int bytes = 0;
        for (int i = 0; i < text.length(); ) {
            int codePoint = text.codePointAt(i);
            String character = Character.toString(codePoint);
            int size = character.getBytes(StandardCharsets.UTF_8).length;
            if (bytes + size > LINE_MAX_BYTES) {
                out.append("\r\n ");
                bytes = 1;
            }
            out.append(character);
            bytes += size;
            i += Character.charCount(codePoint);
        }
        out.append("\r\n");
    }
}
