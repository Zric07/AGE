package com.example.engine.online;

import java.math.BigInteger;
import java.security.GeneralSecurityException;
import java.security.KeyFactory;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.MessageDigest;
import java.security.PrivateKey;
import java.security.PublicKey;
import java.security.SecureRandom;
import java.security.Signature;
import java.security.interfaces.EdECPrivateKey;
import java.security.interfaces.EdECPublicKey;
import java.security.interfaces.XECPrivateKey;
import java.security.spec.EdECPoint;
import java.security.spec.EdECPrivateKeySpec;
import java.security.spec.EdECPublicKeySpec;
import java.security.spec.NamedParameterSpec;
import java.security.spec.XECPrivateKeySpec;
import java.security.spec.XECPublicKeySpec;
import java.util.Arrays;

import javax.crypto.Cipher;
import javax.crypto.KeyAgreement;
import javax.crypto.Mac;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;

public final class Crypto {
    public static final int KEY = 32;
    public static final int TAG = 16;

    private static final SecureRandom DICE = new SecureRandom();
    private static final byte[] BASE = new byte[KEY];
    private static final char[] HEX = "0123456789abcdef".toCharArray();

    static {
        BASE[0] = 9;
    }

    private Crypto() {
    }

    public static byte[] random(int count) {
        byte[] bytes = new byte[count];
        DICE.nextBytes(bytes);
        return bytes;
    }

    public static long randomLong() {
        return DICE.nextLong();
    }

    public static int randomInt() {
        return DICE.nextInt();
    }

    public static byte[] sha256(byte[]... parts) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");

            for (byte[] part : parts) {
                digest.update(part);
            }
            return digest.digest();
        } catch (GeneralSecurityException failure) {
            throw new IllegalStateException(failure);
        }
    }

    public static byte[] hmac(byte[] key, byte[]... parts) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(key, "HmacSHA256"));

            for (byte[] part : parts) {
                mac.update(part);
            }
            return mac.doFinal();
        } catch (GeneralSecurityException failure) {
            throw new IllegalStateException(failure);
        }
    }

    public static byte[][] hkdf(byte[] chain, byte[] input) {
        byte[] secret = hmac(chain, input);
        byte[] first = hmac(secret, new byte[] { 1 });
        byte[] second = hmac(secret, first, new byte[] { 2 });
        return new byte[][] { first, second };
    }

    public static byte[] x25519Private() {
        byte[] scalar = random(KEY);
        scalar[0] &= (byte) 248;
        scalar[31] &= 127;
        scalar[31] |= 64;
        return scalar;
    }

    public static byte[] x25519Public(byte[] privateKey) {
        return x25519(privateKey, BASE);
    }

    public static byte[] x25519(byte[] privateKey, byte[] publicKey) {
        try {
            KeyFactory factory = KeyFactory.getInstance("XDH");
            PrivateKey mine = factory.generatePrivate(new XECPrivateKeySpec(NamedParameterSpec.X25519, privateKey));
            PublicKey theirs = factory.generatePublic(new XECPublicKeySpec(NamedParameterSpec.X25519, littleEndian(publicKey)));
            KeyAgreement agreement = KeyAgreement.getInstance("XDH");

            agreement.init(mine);
            agreement.doPhase(theirs, true);
            byte[] shared = agreement.generateSecret();

            if (Arrays.equals(shared, new byte[KEY])) {
                throw new IllegalArgumentException("unsicherer Schluessel");
            }
            return shared;
        } catch (GeneralSecurityException failure) {
            throw new IllegalArgumentException("Schluesseltausch fehlgeschlagen", failure);
        }
    }

    public static byte[][] ed25519Pair() {
        try {
            KeyPair pair = KeyPairGenerator.getInstance("Ed25519").generateKeyPair();
            byte[] seed = ((EdECPrivateKey) pair.getPrivate()).getBytes().orElseThrow();
            return new byte[][] { seed, encode(((EdECPublicKey) pair.getPublic()).getPoint()) };
        } catch (GeneralSecurityException failure) {
            throw new IllegalStateException(failure);
        }
    }

    public static byte[] sign(byte[] seed, byte[] message) {
        try {
            KeyFactory factory = KeyFactory.getInstance("Ed25519");
            PrivateKey key = factory.generatePrivate(new EdECPrivateKeySpec(NamedParameterSpec.ED25519, seed));
            Signature signer = Signature.getInstance("Ed25519");
            signer.initSign(key);
            signer.update(message);
            return signer.sign();
        } catch (GeneralSecurityException failure) {
            throw new IllegalStateException(failure);
        }
    }

    public static boolean verify(byte[] publicKey, byte[] message, byte[] signature) {
        if (publicKey == null || publicKey.length != KEY || signature == null || signature.length != 64) {
            return false;
        }

        try {
            byte[] y = publicKey.clone();
            boolean odd = (y[31] & 0x80) != 0;
            y[31] &= 0x7F;
            KeyFactory factory = KeyFactory.getInstance("Ed25519");
            PublicKey key = factory.generatePublic(new EdECPublicKeySpec(NamedParameterSpec.ED25519,
                    new EdECPoint(odd, littleEndian(y))));
            Signature checker = Signature.getInstance("Ed25519");
            checker.initVerify(key);
            checker.update(message);
            return checker.verify(signature);
        } catch (GeneralSecurityException | RuntimeException failure) {
            return false;
        }
    }

    public static String hex(byte[] bytes) {
        char[] out = new char[bytes.length * 2];

        for (int i = 0; i < bytes.length; i++) {
            out[i * 2] = HEX[(bytes[i] >> 4) & 15];
            out[i * 2 + 1] = HEX[bytes[i] & 15];
        }
        return new String(out);
    }

    public static byte[] unhex(String text) {
        if (text == null || text.length() % 2 != 0) {
            return null;
        }

        byte[] out = new byte[text.length() / 2];

        for (int i = 0; i < out.length; i++) {
            int high = Character.digit(text.charAt(i * 2), 16);
            int low = Character.digit(text.charAt(i * 2 + 1), 16);

            if (high < 0 || low < 0) {
                return null;
            }
            out[i] = (byte) (high << 4 | low);
        }
        return out;
    }

    public static boolean same(byte[] a, byte[] b) {
        return a != null && b != null && MessageDigest.isEqual(a, b);
    }

    static byte[] seal(byte[] key, byte[] associated, byte[] plain) {
        return new Aead(key).seal(0, associated, plain);
    }

    static byte[] open(byte[] key, byte[] associated, byte[] sealed) {
        return new Aead(key).open(0, associated, sealed);
    }

    private static BigInteger littleEndian(byte[] bytes) {
        byte[] big = new byte[bytes.length + 1];

        for (int i = 0; i < bytes.length; i++) {
            big[bytes.length - i] = bytes[i];
        }
        return new BigInteger(big);
    }

    private static byte[] encode(EdECPoint point) {
        byte[] big = point.getY().toByteArray();
        byte[] out = new byte[KEY];

        for (int i = 0; i < big.length && i < KEY; i++) {
            out[i] = big[big.length - 1 - i];
        }
        if (point.isXOdd()) {
            out[31] |= (byte) 0x80;
        }
        return out;
    }

    static final class Aead {
        private final SecretKeySpec key;
        private final Cipher cipher;
        private final byte[] nonce = new byte[12];

        Aead(byte[] raw) {
            try {
                key = new SecretKeySpec(raw, "AES");
                cipher = Cipher.getInstance("AES/GCM/NoPadding");
            } catch (GeneralSecurityException failure) {
                throw new IllegalStateException(failure);
            }
        }

        int seal(long counter, byte[] associated, int associatedLength, byte[] plain, int offset, int length,
                 byte[] target, int targetOffset) {
            try {
                cipher.init(Cipher.ENCRYPT_MODE, key, spec(counter));
                cipher.updateAAD(associated, 0, associatedLength);
                return cipher.doFinal(plain, offset, length, target, targetOffset);
            } catch (GeneralSecurityException failure) {
                return -1;
            }
        }

        int open(long counter, byte[] associated, int associatedLength, byte[] sealed, int offset, int length,
                 byte[] target, int targetOffset) {
            if (length < TAG) {
                return -1;
            }

            try {
                cipher.init(Cipher.DECRYPT_MODE, key, spec(counter));
                cipher.updateAAD(associated, 0, associatedLength);
                return cipher.doFinal(sealed, offset, length, target, targetOffset);
            } catch (GeneralSecurityException | RuntimeException failure) {
                return -1;
            }
        }

        byte[] seal(long counter, byte[] associated, byte[] plain) {
            byte[] out = new byte[plain.length + TAG];
            return seal(counter, associated, associated.length, plain, 0, plain.length, out, 0) < 0 ? null : out;
        }

        byte[] open(long counter, byte[] associated, byte[] sealed) {
            if (sealed.length < TAG) {
                return null;
            }

            byte[] out = new byte[sealed.length - TAG];
            return open(counter, associated, associated.length, sealed, 0, sealed.length, out, 0) < 0 ? null : out;
        }

        private GCMParameterSpec spec(long counter) {
            for (int i = 0; i < 8; i++) {
                nonce[4 + i] = (byte) (counter >>> (56 - i * 8));
            }
            return new GCMParameterSpec(128, nonce);
        }
    }
}
