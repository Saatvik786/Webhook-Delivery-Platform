package com.webhook.platform.delivery.http;

import java.net.Inet6Address;
import java.net.InetAddress;
import java.net.URI;
import java.net.UnknownHostException;
import java.util.Arrays;
import java.util.Locale;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import com.webhook.platform.delivery.config.DeliveryProperties;

@Component
public class SsrfUrlValidator {

    private static final InetAddress AWS_METADATA_V6 = parseLiteral("fd00:ec2::254");

    private final boolean enforce;

    @Autowired
    public SsrfUrlValidator(DeliveryProperties properties) {
        this.enforce = properties.getSsrf().isEnforce();
    }

    SsrfUrlValidator(boolean enforce) {
        this.enforce = enforce;
    }

    public InetAddress[] validate(URI uri) {
        if (uri == null || uri.getScheme() == null || !"https".equalsIgnoreCase(uri.getScheme())) {
            throw new SsrfBlockedException("HTTPS only");
        }
        if (uri.getUserInfo() != null && !uri.getUserInfo().isBlank()) {
            throw new SsrfBlockedException("userinfo is not allowed");
        }
        String host = uri.getHost();
        if (host == null || host.isBlank()) {
            throw new SsrfBlockedException("missing host");
        }
        String normalized = host.toLowerCase(Locale.ROOT);
        if ("localhost".equals(normalized) || normalized.endsWith(".localhost") || normalized.endsWith(".local")) {
            throw new SsrfBlockedException("blocked host");
        }
        if (!enforce) {
            return new InetAddress[0];
        }
        InetAddress literal = parseIpLiteral(host);
        if (literal != null) {
            if (isBlocked(literal)) {
                throw new SsrfBlockedException("blocked address");
            }
            return new InetAddress[] {literal};
        }
        InetAddress[] resolved;
        try {
            resolved = InetAddress.getAllByName(host);
        } catch (UnknownHostException ex) {
            throw new SsrfBlockedException("unresolvable host");
        }
        if (resolved.length == 0) {
            throw new SsrfBlockedException("unresolvable host");
        }
        for (InetAddress address : resolved) {
            if (isBlocked(address)) {
                throw new SsrfBlockedException("blocked address");
            }
        }
        return resolved;
    }

    public boolean isBlocked(InetAddress address) {
        InetAddress unwrapped = unwrapMapped(address);
        if (unwrapped.isAnyLocalAddress()
                || unwrapped.isLoopbackAddress()
                || unwrapped.isLinkLocalAddress()
                || unwrapped.isMulticastAddress()
                || unwrapped.isSiteLocalAddress()) {
            return true;
        }
        if (unwrapped instanceof Inet6Address inet6) {
            byte[] bytes = inet6.getAddress();
            if ((bytes[0] & 0xFE) == 0xFC) {
                return true;
            }
            if (AWS_METADATA_V6 != null && Arrays.equals(bytes, AWS_METADATA_V6.getAddress())) {
                return true;
            }
            return false;
        }
        byte[] v4 = unwrapped.getAddress();
        if (v4.length != 4) {
            return true;
        }
        int b0 = v4[0] & 0xFF;
        int b1 = v4[1] & 0xFF;
        if (b0 == 0) {
            return true;
        }
        if (b0 == 100 && b1 >= 64 && b1 <= 127) {
            return true;
        }
        return b0 == 169 && b1 == 254;
    }

    private static InetAddress unwrapMapped(InetAddress address) {
        if (address instanceof Inet6Address inet6 && inet6.isIPv4CompatibleAddress()) {
            byte[] bytes = inet6.getAddress();
            byte[] v4 = Arrays.copyOfRange(bytes, 12, 16);
            try {
                return InetAddress.getByAddress(v4);
            } catch (UnknownHostException ex) {
                return address;
            }
        }
        if (address instanceof Inet6Address inet6) {
            byte[] bytes = inet6.getAddress();
            boolean mapped = true;
            for (int i = 0; i < 10; i++) {
                if (bytes[i] != 0) {
                    mapped = false;
                    break;
                }
            }
            if (mapped && bytes[10] == (byte) 0xFF && bytes[11] == (byte) 0xFF) {
                try {
                    return InetAddress.getByAddress(Arrays.copyOfRange(bytes, 12, 16));
                } catch (UnknownHostException ex) {
                    return address;
                }
            }
        }
        return address;
    }

    private static InetAddress parseIpLiteral(String host) {
        if (host.indexOf(':') >= 0 || host.chars().allMatch(c -> c == '.' || Character.isDigit(c))) {
            try {
                return InetAddress.getByName(host);
            } catch (UnknownHostException ex) {
                return null;
            }
        }
        return null;
    }

    private static InetAddress parseLiteral(String host) {
        try {
            return InetAddress.getByName(host);
        } catch (UnknownHostException ex) {
            return null;
        }
    }
}
