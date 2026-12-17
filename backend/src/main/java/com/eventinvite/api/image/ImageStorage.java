package com.eventinvite.api.image;

import org.slf4j.LoggerFactory;

import java.io.IOException;

/**
 * イベントの画像の置き場所。ローカルはディスク(LocalImageStorage)、AWS は S3(S3ImageStorage)。
 * どちらを使うかは ImageStorageConfig が設定で決める
 */
public interface ImageStorage {

    void put(String key, byte[] data, String contentType) throws IOException;

    /** 無ければ null */
    byte[] get(String key) throws IOException;

    /** 無くてもエラーにしない */
    void delete(String key) throws IOException;

    /** もう使わない画像を消す。消せなくても、利用者の操作は成功しているので記録だけする */
    default void deleteQuietly(String key) {
        try {
            delete(key);
        } catch (IOException | RuntimeException e) {
            LoggerFactory.getLogger(ImageStorage.class).warn("画像を消せませんでした: {}", key, e);
        }
    }
}
