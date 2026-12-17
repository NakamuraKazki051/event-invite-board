package com.eventinvite.api.event;

import java.security.SecureRandom;

/** 招待リンクのコード。推測できないよう、160ビットの乱数にする */
final class InviteCodes {

    // DB の照合順序は大文字と小文字を区別しないので、小文字だけにする。32種類なので1文字で5ビット
    private static final String ALPHABET = "abcdefghijkmnpqrstuvwxyz23456789";
    static final int LENGTH = 32;
    private static final SecureRandom RANDOM = new SecureRandom();

    private InviteCodes() {
    }

    static String create() {
        StringBuilder code = new StringBuilder(LENGTH);
        for (int i = 0; i < LENGTH; i++) {
            code.append(ALPHABET.charAt(RANDOM.nextInt(ALPHABET.length())));
        }
        return code.toString();
    }
}
