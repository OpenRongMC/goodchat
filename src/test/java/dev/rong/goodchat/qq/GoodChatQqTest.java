package dev.rong.goodchat.qq;

import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

class GoodChatQqTest {
    @Test
    void parsesCqCodesAndEntities() {
        String raw = "[CQ:at,qq=123456] hello [CQ:image,file=abc.png] &#91;ok&#93; &amp; [CQ:face,id=1]";
        assertEquals("@123456 hello [图片] [ok] & [表情]", QqMessageCodec.parseCqText(raw));
    }

    @Test
    void parsesOneBotArraySegments() {
        String json = """
                {
                  "post_type": "message",
                  "message_type": "group",
                  "message": [
                    {"type": "at", "data": {"qq": "all"}},
                    {"type": "text", "data": {"text": "开服啦"}},
                    {"type": "image", "data": {"file": "x.png"}}
                  ]
                }
                """;
        assertEquals("@全体成员 开服啦[图片]", QqMessageCodec.fromOneBotEvent(JsonParser.parseString(json).getAsJsonObject()));
    }

    @Test
    void stripsMiniMessageAndShowTagForQq() {
        assertEquals("快看 [展示物品] 真帅", QqMessageCodec.toPlainForQq("<yellow>快看 <show>hand</show> <bold>真帅</bold>"));
    }

    @Test
    void sealsAndVerifiesTokenWithCachedKey(@TempDir Path tempDir) throws Exception {
        QqTokenCodec codec = new QqTokenCodec(tempDir.toFile());
        String key = "0123456789abcdef_secret_key";
        String fp = "main\nglobal\n123456789\nopenid_xyz\napp1";
        String token = codec.seal(key, fp);
        assertTrue(codec.matches(key, token, fp));
        assertFalse(codec.matches("wrong-key-0123456789", token, fp));
        assertFalse(codec.matches(key, token, fp + "_tampered"));
    }
}
