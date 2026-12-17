package com.eventinvite.api.image;

import com.eventinvite.api.common.ApiException;
import com.eventinvite.api.common.ImageFiles;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;

/**
 * 送られてきた画像を確かめたもの。JPEG か PNG(ファイルの先頭のバイトで判定)、5MB まで、
 * 縦・横それぞれ 8192px まで。合わなければ 400(大きすぎれば 413)
 */
public record UploadedImage(byte[] data, String contentType, int width, int height) {

    public static UploadedImage read(MultipartFile file) throws IOException {
        if (file.isEmpty()) {
            throw ApiException.badRequest("画像を選んでください");
        }
        if (file.getSize() > StoredImage.MAX_BYTES) {
            throw ApiException.payloadTooLarge("画像は5MBまでです");
        }
        byte[] data = file.getBytes();
        String contentType = ImageFiles.detectType(data);
        if (contentType == null) {
            throw ApiException.badRequest("画像は JPEG か PNG にしてください");
        }
        ImageFiles.Size size = ImageFiles.readSize(data);
        if (size == null) {
            throw ApiException.badRequest("画像を読み込めませんでした。別の画像でお試しください");
        }
        if (size.width() > StoredImage.MAX_SIDE || size.height() > StoredImage.MAX_SIDE) {
            throw ApiException.badRequest("画像が大きすぎます(縦・横それぞれ" + StoredImage.MAX_SIDE + "ピクセルまで)");
        }
        return new UploadedImage(data, contentType, size.width(), size.height());
    }

    /** 置き場所での名前を付けて、DB に入れる形にする */
    public StoredImage toStoredImage(String key) {
        return new StoredImage(key, contentType, width, height);
    }
}
