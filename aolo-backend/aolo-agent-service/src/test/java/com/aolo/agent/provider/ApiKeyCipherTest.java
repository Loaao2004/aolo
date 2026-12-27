package com.aolo.agent.provider;

import com.aolo.agent.config.AgentProperties;
import com.aolo.agent.web.BizException;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class ApiKeyCipherTest {

    private static ApiKeyCipher cipher(String secret) {
        AgentProperties properties = new AgentProperties();
        properties.setSecret(secret);
        return new ApiKeyCipher(properties);
    }

    @Test
    void encryptDecryptRoundTripAndRandomIv() {
        ApiKeyCipher cipher = cipher("unit-test-secret");
        String plain = "sk-test-1234567890abcd";
        String first = cipher.encrypt(plain);
        String second = cipher.encrypt(plain);
        assertNotEquals(first, second, "随机 IV 应使两次密文不同");
        assertFalse(first.contains(plain));
        assertEquals(plain, cipher.decrypt(first));
        assertEquals(plain, cipher.decrypt(second));
        assertEquals("abcd", ApiKeyCipher.last4(plain));
    }

    @Test
    void decryptFailsAfterSecretChanged() {
        String stored = cipher("secret-a").encrypt("sk-abc9999");
        ApiKeyCipher changed = cipher("secret-b");
        BizException error = assertThrows(BizException.class, () -> changed.decrypt(stored));
        assertEquals(400, error.getCode());
        assertFalse(error.getMessage().isBlank());
    }

    @Test
    void last4HandlesShortKeys() {
        assertEquals("abc", ApiKeyCipher.last4("abc"));
        assertEquals("", ApiKeyCipher.last4(""));
    }
}
