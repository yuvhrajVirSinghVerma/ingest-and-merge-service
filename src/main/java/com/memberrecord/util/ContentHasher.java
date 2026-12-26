package com.memberrecord.util;

import com.fasterxml.jackson.databind.JsonNode;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.Iterator;
import java.util.TreeSet;

public final class ContentHasher {

    private ContentHasher() {
    }

    public static String sha256(String text) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(digest.digest(text.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 is required by every Java runtime", e);
        }
    }

    /** Hash of the content only: field order and whitespace make no difference. */
    public static String ofJson(JsonNode node) {
        StringBuilder out = new StringBuilder();
        write(node, out);
        return sha256(out.toString());
    }

    private static void write(JsonNode node, StringBuilder out) {
        if (node.isObject()) {
            TreeSet<String> names = new TreeSet<>();
            for (Iterator<String> it = node.fieldNames(); it.hasNext(); ) {
                names.add(it.next());
            }
            out.append('{');
            for (String name : names) {
                out.append(name.length()).append(':').append(name).append('=');
                write(node.get(name), out);
                out.append(',');
            }
            out.append('}');
        } else if (node.isArray()) {
            out.append('[');
            for (JsonNode item : node) {
                write(item, out);
                out.append(',');
            }
            out.append(']');
        } else {
            out.append(node);
        }
    }
}
