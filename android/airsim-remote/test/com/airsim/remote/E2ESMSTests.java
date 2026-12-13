package com.airsim.remote;

import org.json.JSONObject;

import java.util.HexFormat;

/** Cross-platform E2E SMS vectors shared with the Android host and Worker tests. */
public final class E2ESMSTests {
    private static final byte[] KEY = range(0x00, 32);
    private static final String SMS_IN =
            "51df33def69dff3879fd25f082b96f4c53edbf4bf66ca06d9c29da22d0bddd59";
    private static final String KID = "3946e215";
    private static final String DELIVERY_ID =
            "android-sms-ff317720dfc84a7be3125b7af8e2f3f5a0351aba73f515b48d111eb126fc0394";
    private static final String NONCE = "oKGio6Slpqeoqaqr";
    private static final String CIPHERTEXT =
            "G1bqIzAQqg49db6t2KX7AlFUmc4-J3ZRnP7zb16Y_jFW4Cr0qQSX_TCq8X4GU6j4XMzwmOC"
            + "jBcJ5K1JRWBhrTEZXOH73vi8utyUL4PvZeT18QcVa6VhqzCsLIG94qPMrIVx_7zyWui8P6JZ2uWzOwJznSOxpekWaZ8mRet4v9oo";

    public static void main(String[] args) throws Exception {
        if (!SMS_IN.equals(HexFormat.of().formatHex(E2ESMS.subkey(KEY, "sms-in")))) {
            throw new AssertionError("sms-in subkey mismatch");
        }
        if (!KID.equals(E2ESMS.kid(KEY))) {
            throw new AssertionError("kid mismatch");
        }
        JSONObject envelope = new JSONObject()
                .put("v", 1).put("kid", KID).put("n", NONCE).put("ct", CIPHERTEXT);
        E2ESMS.Plaintext sms = E2ESMS.open(envelope, KEY, "iphone-air", "android-A",
                DELIVERY_ID);
        equal("95588", sms.sender);
        equal("【银行】验证码 123456", sms.content);
        equal("2024-10-27T03:33:20Z", sms.timestamp);
        equal("", sms.simSlot);
        if (sms.truncated) throw new AssertionError("vector must not be truncated");

        expectFailure(() -> E2ESMS.open(envelope, range(0x01, 32), "iphone-air", "android-A",
                DELIVERY_ID));
        expectFailure(() -> E2ESMS.open(envelope, KEY, "iphone-air", "android-B", DELIVERY_ID));
        expectFailure(() -> E2ESMS.open(envelope, KEY, "iphone-air", "android-A", "other-id"));
        expectFailure(() -> E2ESMS.open(new JSONObject(envelope.toString()).put("ct",
                CIPHERTEXT.substring(0, CIPHERTEXT.length() - 1) + "A"), KEY,
                "iphone-air", "android-A", DELIVERY_ID));
        if (E2ESMS.newKey().length != E2ESMS.KEY_BYTES) {
            throw new AssertionError("new key length");
        }
        System.out.println("AirSIM remote E2E SMS tests passed");
    }

    private static void expectFailure(Throwing action) {
        try {
            action.run();
        } catch (Exception expected) {
            return;
        }
        throw new AssertionError("invalid E2E SMS was accepted");
    }

    private static void equal(String expected, String actual) {
        if (!expected.equals(actual)) {
            throw new AssertionError("expected " + expected + " but got " + actual);
        }
    }

    private static byte[] range(int start, int count) {
        byte[] value = new byte[count];
        for (int index = 0; index < count; index++) value[index] = (byte) (start + index);
        return value;
    }

    private interface Throwing {
        void run() throws Exception;
    }
}
