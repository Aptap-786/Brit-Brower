package io.orbit.browser;

import java.net.URI;
import java.net.URISyntaxException;
import java.net.URLEncoder;
import java.io.UnsupportedEncodingException;
import java.util.regex.Pattern;

final class Address {
    private static final Pattern WEB_SCHEME = Pattern.compile("^https?://", Pattern.CASE_INSENSITIVE);
    private static final Pattern OTHER_SCHEME = Pattern.compile("^[a-zA-Z][a-zA-Z0-9+.-]*://");

    private Address() {}

    static String resolve(String input) {
        String value = input.trim();
        if (value.isEmpty()) return null;

        boolean explicitWeb = WEB_SCHEME.matcher(value).find();
        if (explicitWeb || !OTHER_SCHEME.matcher(value).find()) {
            String candidate = explicitWeb ? value : "https://" + value;
            try {
                URI uri = new URI(candidate);
                String host = uri.getHost();
                if (host != null && uri.getRawUserInfo() == null
                        && (explicitWeb || host.contains(".") || host.contains(":")
                        || host.equalsIgnoreCase("localhost"))) {
                    return uri.toASCIIString();
                }
            } catch (URISyntaxException ignored) {
                // Free-form input goes to search.
            }
        }
        try {
            return "https://duckduckgo.com/?q=" + URLEncoder.encode(value, "UTF-8");
        } catch (UnsupportedEncodingException impossible) {
            throw new IllegalStateException("UTF-8 is required by Android", impossible);
        }
    }
}
