package local.rpgpatrol;

import com.google.gson.Gson;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.zip.GZIPInputStream;
import java.util.zip.GZIPOutputStream;

final class ShareCodeCodec {
    static final int MAX_CODE_LENGTH = 65536;
    private static final int MAX_JSON_BYTES = 1024 * 1024;
    private static final Gson GSON = new Gson();
    private ShareCodeCodec() {}

    static String encode(String prefix, Object value) {
        byte[] json = GSON.toJson(value).getBytes(StandardCharsets.UTF_8);
        if (json.length > MAX_JSON_BYTES) throw new IllegalArgumentException("分享码内容过大");
        try {
            ByteArrayOutputStream bytes = new ByteArrayOutputStream();
            try (GZIPOutputStream gzip = new GZIPOutputStream(bytes)) { gzip.write(json); }
            String code = prefix + Base64.getUrlEncoder().withoutPadding().encodeToString(bytes.toByteArray());
            if (code.length() > MAX_CODE_LENGTH) throw new IllegalArgumentException("内容太长，无法生成分享码");
            return code;
        } catch (IOException e) { throw new IllegalStateException("分享码生成失败", e); }
    }

    static <T> T decode(String prefix, String code, Class<T> type) {
        if (code == null || code.trim().isEmpty()) throw new IllegalArgumentException("请先粘贴分享码");
        code = code.trim();
        if (code.length() > MAX_CODE_LENGTH || !code.startsWith(prefix))
            throw new IllegalArgumentException("分享码类型或格式不正确");
        try {
            byte[] bytes = Base64.getUrlDecoder().decode(code.substring(prefix.length()));
            ByteArrayOutputStream json = new ByteArrayOutputStream();
            try (GZIPInputStream gzip = new GZIPInputStream(new ByteArrayInputStream(bytes))) {
                byte[] buffer = new byte[4096];
                int count;
                while ((count = gzip.read(buffer)) != -1) {
                    if (json.size() + count > MAX_JSON_BYTES) throw new IllegalArgumentException("分享码内容过大");
                    json.write(buffer, 0, count);
                }
            }
            return GSON.fromJson(new String(json.toByteArray(), StandardCharsets.UTF_8), type);
        } catch (IllegalArgumentException e) { throw e; }
        catch (IOException | RuntimeException e) { throw new IllegalArgumentException("无法读取分享码", e); }
    }
}
