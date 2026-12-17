package com.eventinvite.api.event;

import com.eventinvite.api.auth.BackgroundMail;
import com.eventinvite.api.auth.VerificationMailer;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.Limit;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Duration;
import java.time.Instant;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;

/**
 * 参加する人へ、開始の24時間前にお知らせのメールを送る。
 * 先に「送った」と記録してから送る。途中で失敗したら届かないことはあるが、同じメールが何通も届くことは無い
 */
@Component
public class ReminderMails {

    static final Duration BEFORE = Duration.ofHours(24);
    // Gmail から1日に送れるのは500通ほど。1回に送りすぎないようにする
    static final int BATCH = 100;
    private static final DateTimeFormatter WHEN = DateTimeFormatter.ofPattern("M月d日（E）HH:mm", Locale.JAPANESE)
            .withZone(EventSearch.JAPAN);

    private record Mail(String to, String title, String text) {
    }

    private final ParticipationRepository participations;
    private final VerificationMailer mailer;
    private final BackgroundMail background;
    private final TransactionTemplate transaction;
    private final String publicUrl;

    public ReminderMails(ParticipationRepository participations, VerificationMailer mailer, BackgroundMail background,
                         TransactionTemplate transaction, @Value("${app.public-url}") String publicUrl) {
        this.participations = participations;
        this.mailer = mailer;
        this.background = background;
        this.transaction = transaction;
        this.publicUrl = publicUrl;
    }

    @Scheduled(fixedDelay = 600_000, initialDelay = 120_000)
    public void sendDue() {
        Instant now = Instant.now();
        List<Mail> mails = transaction.execute(status -> participations
                .findToRemind(now, now.plus(BEFORE), Limit.of(BATCH)).stream()
                // アプリが2つ動いている間(デプロイ中)でも、記録できた方だけが送る
                .filter(p -> participations.markReminded(p.getId(), now) == 1)
                .filter(p -> p.getUser().isReminderMail())
                .map(p -> mail(p.getUser().getEmail(), p.getEvent()))
                .toList());
        for (Mail mail : mails) {
            background.run(() -> mailer.sendReminder(mail.to(), mail.title(), mail.text()));
        }
    }

    private Mail mail(String to, Event event) {
        String place = event.isOnline() ? "オンライン " + event.getOnlineUrl() : event.getPrefecture() + " " + event.getPlace();
        return new Mail(to, event.getTitle(), """
                参加するイベントの開始が近づいています。

                %s
                日時: %s から
                場所: %s

                詳しく見る・参加を取り消す:
                %s/events/%d

                このお知らせは、設定画面で止められます。
                %s/settings
                """.formatted(event.getTitle(), WHEN.format(event.getStartsAt()), place, publicUrl, event.getId(), publicUrl));
    }
}
