package com.lurt.mobile;

import android.content.Context;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Ad and tracker blocking, decided before the request leaves the app.
 *
 * The list is a set of host names in assets/block.txt; a request is blocked when its host is
 * one of them or sits under one (ads.example.com under example.com). Nothing is fetched, so
 * there is no list update, no filter compiler and no memory spent on rules: a few thousand
 * names cost a few hundred kilobytes.
 */
final class Blocker {
    private final Set<String> hosts = new HashSet<>();
    private final boolean ready;

    Blocker(Context c) {
        boolean ok = false;
        try (BufferedReader r = new BufferedReader(new InputStreamReader(c.getAssets().open("block.txt"), "UTF-8"))) {
            String line;
            while ((line = r.readLine()) != null) {
                line = line.trim();
                if (line.isEmpty() || line.startsWith("#") || line.startsWith("!")) continue;
                // Both "hosts file" lines and plain names are accepted.
                int sp = line.indexOf(' ');
                if (sp > 0) line = line.substring(sp + 1).trim();
                if (line.isEmpty()) continue;
                hosts.add(line.toLowerCase());
            }
            ok = true;
        } catch (Exception ignored) {
        }
        ready = ok;
    }

    boolean ready() {
        return ready;
    }

    /** The host of an address, without a user part or a port. */
    static String host(String url) {
        if (url == null) return "";
        try {
            String u = url;
            int s = u.indexOf("://");
            if (s >= 0) u = u.substring(s + 3);
            int e = u.length();
            for (int i = 0; i < u.length(); i++) {
                char ch = u.charAt(i);
                if (ch == '/' || ch == '?' || ch == '#') {
                    e = i;
                    break;
                }
            }
            u = u.substring(0, e);
            int at = u.lastIndexOf('@');
            if (at >= 0) u = u.substring(at + 1);
            int colon = u.indexOf(':');
            if (colon >= 0) u = u.substring(0, colon);
            return u.toLowerCase();
        } catch (Exception e) {
            return "";
        }
    }

    /** True when this address should not be fetched. */
    boolean hit(String url) {
        if (hosts.isEmpty()) return false;
        String h = host(url);
        if (h.isEmpty()) return false;
        String probe = h;
        while (true) {
            if (hosts.contains(probe)) return true;
            int dot = probe.indexOf('.');
            if (dot < 0 || dot == probe.length() - 1) return false;
            probe = probe.substring(dot + 1);
            // Keep the last two labels out of the search: "com" or "co.uk" alone is too broad.
            if (probe.indexOf('.') < 0) return false;
        }
    }

    /** The first party of an address, for the shield's heading. */
    static String site(String url) {
        String h = host(url);
        return h.startsWith("www.") ? h.substring(4) : h;
    }

    List<String> sample() {
        List<String> out = new ArrayList<>();
        int i = 0;
        for (String h : hosts) {
            if (i++ > 4) break;
            out.add(h);
        }
        return out;
    }
}
